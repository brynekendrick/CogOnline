package com.barangay.repository;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TokenRevocationRepository {

    private final JdbcTemplate jdbc;

    public TokenRevocationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void revoke(String jti, long userId, Instant expiresAt) {
        jdbc.update("""
                insert into revoked_tokens (jti, user_id, expires_at)
                values (?, ?, ?)
                on conflict (jti) do nothing
                """, jti, userId, Timestamp.from(expiresAt));
    }

    public boolean isRevoked(String jti) {
        Integer n = jdbc.queryForObject(
                "select count(*) from revoked_tokens where jti = ?", Integer.class, jti);
        return n != null && n > 0;
    }

    public void deleteExpired() {
        jdbc.update("delete from revoked_tokens where expires_at < now()");
    }
}
