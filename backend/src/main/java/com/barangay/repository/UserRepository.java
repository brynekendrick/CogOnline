package com.barangay.repository;

import com.barangay.dto.RegisterRequest;
import com.barangay.dto.UpdateProfileRequest;
import com.barangay.model.User;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final String COLS = """
            id, first_name, middle_name, last_name, username, email, phone, dob,
            civil_status, street, purok, barangay, city, province, postal_code,
            password_hash, role, active, photo_path, photo_mime, photo_updated_at,
            token_valid_after, created_at, updated_at
            """;

    private static final RowMapper<User> MAPPER = (rs, i) -> {
        Date dobDate = rs.getDate("dob");
        Timestamp photoTs = rs.getTimestamp("photo_updated_at");
        Timestamp validTs = rs.getTimestamp("token_valid_after");
        Timestamp createdTs = rs.getTimestamp("created_at");
        Timestamp updatedTs = rs.getTimestamp("updated_at");
        return new User(
                rs.getLong("id"),
                rs.getString("first_name"),
                rs.getString("middle_name"),
                rs.getString("last_name"),
                rs.getString("username"),
                rs.getString("email"),
                rs.getString("phone"),
                dobDate != null ? dobDate.toLocalDate() : null,
                rs.getString("civil_status"),
                rs.getString("street"),
                rs.getString("purok"),
                rs.getString("barangay"),
                rs.getString("city"),
                rs.getString("province"),
                rs.getString("postal_code"),
                rs.getString("password_hash"),
                rs.getString("role"),
                rs.getBoolean("active"),
                rs.getString("photo_path"),
                rs.getString("photo_mime"),
                photoTs != null ? photoTs.toInstant() : null,
                validTs != null ? validTs.toInstant() : Instant.EPOCH,
                createdTs != null ? createdTs.toInstant() : Instant.now(),
                updatedTs != null ? updatedTs.toInstant() : Instant.now());
    };

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<User> findByUsername(String username) {
        return jdbc.query("select " + COLS + " from users where lower(username) = lower(?)", MAPPER, username)
                .stream().findFirst();
    }

    public Optional<User> findById(long id) {
        return jdbc.query("select " + COLS + " from users where id = ?", MAPPER, id)
                .stream().findFirst();
    }

    public Optional<User> findByIdentity(String username, String email, String phone, LocalDate dob) {
        return jdbc.query("""
                select %s from users
                 where lower(username) = lower(?)
                   and lower(email) = lower(?)
                   and phone = ?
                   and dob = ?
                """.formatted(COLS), MAPPER, username, email, phone, Date.valueOf(dob))
                .stream().findFirst();
    }

    public boolean existsByEmail(String email) {
        return count("select count(*) from users where lower(email) = lower(?)", email);
    }

    public boolean existsByPhone(String phone) {
        return count("select count(*) from users where phone = ?", phone);
    }

    public boolean existsByUsername(String username) {
        return count("select count(*) from users where lower(username) = lower(?)", username);
    }

    public boolean existsByEmailExcludingUser(String email, long userId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from users where lower(email) = lower(?) and id <> ?",
                Integer.class, email, userId);
        return n != null && n > 0;
    }

    public boolean existsByPhoneExcludingUser(String phone, long userId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from users where phone = ? and id <> ?",
                Integer.class, phone, userId);
        return n != null && n > 0;
    }

    public boolean existsByUsernameExcludingUser(String username, long userId) {
        Integer n = jdbc.queryForObject(
                "select count(*) from users where lower(username) = lower(?) and id <> ?",
                Integer.class, username, userId);
        return n != null && n > 0;
    }

    private boolean count(String sql, String value) {
        Integer n = jdbc.queryForObject(sql, Integer.class, value);
        return n != null && n > 0;
    }

    /** New accounts are always RESIDENT + inactive (pending barangay verification). */
    public void insert(RegisterRequest r, String phone, String passwordHash) {
        jdbc.update("""
                insert into users (first_name, middle_name, last_name, username, email, phone, dob,
                                   civil_status, street, purok, barangay, city, province, postal_code,
                                   password_hash, role, active)
                values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,'RESIDENT',false)
                """,
                r.firstName().trim(), normalizeNullable(r.middleName()),
                r.lastName().trim(), r.username().trim(), r.email().trim().toLowerCase(), phone,
                Date.valueOf(r.dob()),
                r.civilStatus() == null ? "Single" : r.civilStatus().trim(),
                r.street().trim(), r.purok().trim(), r.barangay().trim(), r.city().trim(),
                r.province().trim(), r.postalCode().trim(), passwordHash);
    }

    public void updateProfile(long userId, UpdateProfileRequest r, String normalizedPhone) {
        jdbc.update("""
                update users
                   set first_name = ?,
                       middle_name = ?,
                       last_name = ?,
                       username = ?,
                       email = ?,
                       phone = ?,
                       dob = ?,
                       civil_status = ?,
                       street = ?,
                       purok = ?,
                       barangay = ?,
                       city = ?,
                       province = ?,
                       postal_code = ?,
                       updated_at = now()
                 where id = ?
                """,
                r.firstName().trim(),
                normalizeNullable(r.middleName()),
                r.lastName().trim(),
                r.username().trim(),
                r.email().trim().toLowerCase(),
                normalizedPhone,
                Date.valueOf(r.dob()),
                r.civilStatus().trim(),
                r.street().trim(),
                r.purok().trim(),
                r.barangay().trim(),
                r.city().trim(),
                r.province().trim(),
                r.postalCode().trim(),
                userId);
    }

    public void updatePasswordHash(long userId, String passwordHash) {
        jdbc.update("""
                update users
                   set password_hash = ?,
                       token_valid_after = now(),
                       updated_at = now()
                 where id = ?
                """, passwordHash, userId);
    }

    /** Invalidate every JWT issued before now (used by logout-all / password change). */
    public void invalidateTokensBefore(long userId, Instant cutoff) {
        jdbc.update("update users set token_valid_after = ? where id = ?",
                Timestamp.from(cutoff), userId);
    }

    public void updateActive(long userId, boolean active) {
        jdbc.update("update users set active = ?, updated_at = now() where id = ?", active, userId);
    }

    public void updatePhoto(long userId, String path, String mime) {
        jdbc.update("""
                update users
                   set photo_path = ?, photo_mime = ?, photo_updated_at = now(), updated_at = now()
                 where id = ?
                """, path, mime, userId);
    }

    public void clearPhoto(long userId) {
        jdbc.update("""
                update users
                   set photo_path = null, photo_mime = null, photo_updated_at = null, updated_at = now()
                 where id = ?
                """, userId);
    }

    // ------------------------------------------------------------------
    // Admin resident management (search + filter + pagination)
    // ------------------------------------------------------------------

    public List<User> searchResidents(String query, Boolean activeFilter, int page, int size) {
        Query q = residentsQuery(query, activeFilter);
        String sql = "select " + COLS + " from users" + q.where
                + " order by created_at desc limit ? offset ?";
        List<Object> args = new ArrayList<>(q.args);
        args.add(size);
        args.add((page - 1) * size);
        return jdbc.query(sql, MAPPER, args.toArray());
    }

    public long countResidents(String query, Boolean activeFilter) {
        Query q = residentsQuery(query, activeFilter);
        Long total = jdbc.queryForObject("select count(*) from users" + q.where, Long.class, q.args.toArray());
        return total == null ? 0 : total;
    }

    private record Query(String where, List<Object> args) {
    }

    private Query residentsQuery(String rawQuery, Boolean activeFilter) {
        StringBuilder where = new StringBuilder(" where role = 'RESIDENT'");
        List<Object> args = new ArrayList<>();
        if (rawQuery != null && !rawQuery.isBlank()) {
            String like = "%" + rawQuery.trim().toLowerCase() + "%";
            where.append("""
                     and (lower(concat_ws(' ', first_name, middle_name, last_name)) like ?
                          or lower(username) like ?
                          or lower(email) like ?)
                    """);
            args.add(like);
            args.add(like);
            args.add(like);
        }
        if (activeFilter != null) {
            where.append(" and active = ?");
            args.add(activeFilter);
        }
        return new Query(where.toString(), args);
    }

    public long countByRole(String role) {
        Long n = jdbc.queryForObject("select count(*) from users where role = ?", Long.class, role);
        return n == null ? 0 : n;
    }

    public long countActive() {
        Long n = jdbc.queryForObject("select count(*) from users where active = true", Long.class);
        return n == null ? 0 : n;
    }

    private static String normalizeNullable(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
