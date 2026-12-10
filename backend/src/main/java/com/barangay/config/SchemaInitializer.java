package com.barangay.config;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.stereotype.Component;

/**
 * Applies {@code classpath:schema.sql} at startup and self-heals databases that still
 * contain tables from an earlier, incompatible schema (for example the previous
 * "ServiLine" design). The script itself is fully idempotent; this class only adds
 * recovery logic so a leftover table can never stop the application from starting.
 *
 * <p>Recovery is layered and never destructive:
 * <ol>
 *   <li>run the schema as-is (the normal case);</li>
 *   <li>if it fails, ensure the managed tables have an auto-generated {@code id};</li>
 *   <li>if it still fails, move the incompatible tables aside by renaming them to
 *       {@code <name>_legacy_<timestamp>} (rows are preserved, nothing is dropped),
 *       then run the schema again so correct tables are created.</li>
 * </ol>
 *
 * <p>Every attempt records the exact failing statement and database error, both in the
 * log and in the exception thrown when all recovery steps are exhausted.
 */
@Component
public class SchemaInitializer implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

    /**
     * Tables owned by the CogOnline schema. If a legacy table with the same name is
     * incompatible, it is moved aside so a correct one can be created.
     */
    private static final List<String> MANAGED_TABLES = List.of(
            "users", "password_reset_tokens", "document_types", "requests",
            "request_status_history", "revoked_tokens");

    /**
     * Old tables that may be moved aside as a last resort. {@code users} and
     * {@code password_reset_tokens} are deliberately excluded: they hold resident
     * accounts, they are only ever adapted in place (never renamed), and the schema
     * only ever seeds the certificate catalog.
     */
    private static final List<String> QUARANTINE_TABLES = List.of(
            "document_types", "requests", "request_status_history", "revoked_tokens");

    private final ObjectProvider<DataSource> dataSourceProvider;
    private final List<String> failures = new ArrayList<>();

    public SchemaInitializer(ObjectProvider<DataSource> dataSourceProvider) {
        this.dataSourceProvider = dataSourceProvider;
    }

    @Override
    public void afterPropertiesSet() {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            log.info("No DataSource configured - skipping database schema initialization.");
            return;
        }

        if (tryApply(dataSource, "initial run")) {
            log.info("Database schema is up to date.");
            return;
        }

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        log.warn("Retrying schema with auto-generated id defaults on legacy tables...");
        ensureSerialIds(jdbc);
        if (tryApply(dataSource, "after ensuring id defaults")) {
            log.info("Database schema is up to date (after ensuring id defaults).");
            return;
        }

        log.warn("Legacy tables are still incompatible. Moving them aside "
                + "(rows are preserved under *_legacy_<timestamp>).");
        quarantineLegacyTables(jdbc);
        if (tryApply(dataSource, "after moving legacy tables aside")) {
            log.info("Database schema is up to date (legacy tables moved aside).");
            return;
        }

        throw new IllegalStateException("Unable to initialize the database schema:\n  - "
                + String.join("\n  - ", failures));
    }

    /** Runs the schema script; returns true when it completes without error. */
    private boolean tryApply(DataSource dataSource, String phase) {
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema.sql"));
            return true;
        } catch (Exception ex) {
            String detail = describe(ex);
            log.error("Schema script failed ({}): {}", phase, detail);
            failures.add(phase + ": " + detail);
            return false;
        }
    }

    /**
     * Builds a readable description of a script failure. Spring wraps the offending
     * statement in a {@code ScriptStatementFailedException} whose message contains the
     * statement number and SQL; the underlying JDBC error is the root cause.
     */
    private String describe(Throwable ex) {
        String top = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        Throwable root = ex;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String rootMessage = root.getMessage();
        if (root != ex && rootMessage != null && !top.contains(rootMessage)) {
            return top + "  ==>  " + rootMessage;
        }
        return top;
    }

    /** Gives every managed table a working auto-increment id, so the catalog seed can insert. */
    private void ensureSerialIds(JdbcTemplate jdbc) {
        for (String table : MANAGED_TABLES) {
            if (!tableExists(jdbc, table) || !columnExists(jdbc, table, "id")) {
                continue;
            }
            try {
                String sequence = table + "_id_seq";
                jdbc.execute("create sequence if not exists public." + sequence);
                jdbc.execute("alter table public." + table
                        + " alter column id set default nextval('public." + sequence + "')");
                jdbc.execute("alter sequence public." + sequence
                        + " owned by public." + table + ".id");
                log.info("Ensured an auto-generated id default on public.{}", table);
            } catch (Exception ex) {
                log.warn("Could not set an id default on public.{}: {}", table, ex.getMessage());
            }
        }
    }

    /**
     * Moves the incompatible tables out of the way; no table or row is dropped.
     *
     * <p>The table is renamed (so its name is unique inside the {@code legacy} schema)
     * and then relocated to a separate {@code legacy} schema. Moving the table also
     * moves its indexes and sequences out of {@code public}, which is essential:
     * {@code alter table ... rename} alone leaves index names such as
     * {@code document_types_code_uq} behind in {@code public}, so the retry's
     * {@code create ... index if not exists} would silently skip and the catalog seed
     * would fail with "no unique constraint matching the ON CONFLICT".</p>
     */
    private void quarantineLegacyTables(JdbcTemplate jdbc) {
        long stamp = System.currentTimeMillis();
        try {
            jdbc.execute("create schema if not exists legacy");
        } catch (Exception ex) {
            log.warn("Could not create the 'legacy' schema: {}", ex.getMessage());
        }
        for (String table : QUARANTINE_TABLES) {
            if (!tableExists(jdbc, table)) {
                continue;
            }
            String backup = table + "_legacy_" + stamp;
            try {
                jdbc.execute("alter table public." + table + " rename to " + backup);
                jdbc.execute("alter table public." + backup + " set schema legacy");
                log.warn("Moved incompatible table public.{} to legacy.{} (data preserved).",
                        table, backup);
            } catch (Exception ex) {
                log.warn("Could not move public.{} aside: {}", table, ex.getMessage());
            }
        }
    }

    private boolean tableExists(JdbcTemplate jdbc, String table) {
        Boolean present = jdbc.queryForObject(
                "select to_regclass(?::text) is not null", Boolean.class, "public." + table);
        return Boolean.TRUE.equals(present);
    }

    private boolean columnExists(JdbcTemplate jdbc, String table, String column) {
        Integer count = jdbc.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_schema = 'public' and table_name = ? and column_name = ?",
                Integer.class, table, column);
        return count != null && count > 0;
    }
}
