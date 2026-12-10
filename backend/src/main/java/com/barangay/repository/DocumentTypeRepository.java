package com.barangay.repository;

import com.barangay.model.DocumentType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentTypeRepository {

    private static final String COLS =
            "id, code, name, description, requirements, fee, active";

    private static final RowMapper<DocumentType> MAPPER = (rs, i) -> new DocumentType(
            rs.getLong("id"),
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getString("requirements"),
            rs.getBigDecimal("fee"),
            rs.getBoolean("active"));

    private final JdbcTemplate jdbc;

    public DocumentTypeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<DocumentType> findAllActive() {
        return jdbc.query("select " + COLS + " from document_types where active = true order by name", MAPPER);
    }

    public Optional<DocumentType> findById(long id) {
        return jdbc.query("select " + COLS + " from document_types where id = ?", MAPPER, id)
                .stream().findFirst();
    }

    public void updateFee(long id, BigDecimal fee) {
        jdbc.update("update document_types set fee = ?, updated_at = now() where id = ?", fee, id);
    }
}
