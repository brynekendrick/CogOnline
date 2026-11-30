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

    private static final RowMapper<DocumentType> MAPPER = (rs, i) -> new DocumentType(
            rs.getLong("id"),
            rs.getString("name"),
            rs.getBigDecimal("fee"),
            rs.getString("requirements"));

    private final JdbcTemplate jdbc;

    public DocumentTypeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<DocumentType> findAll() {
        return jdbc.query("select id, name, fee, requirements from document_types order by id", MAPPER);
    }

    public Optional<DocumentType> findById(long id) {
        return jdbc.query("select id, name, fee, requirements from document_types where id = ?", MAPPER, id)
                .stream().findFirst();
    }

    public void updateFee(long id, BigDecimal fee) {
        jdbc.update("update document_types set fee = ? where id = ?", fee, id);
    }
}
