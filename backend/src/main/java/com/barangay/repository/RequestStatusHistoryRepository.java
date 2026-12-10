package com.barangay.repository;

import com.barangay.model.RequestStatusHistory;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class RequestStatusHistoryRepository {

    private static final RowMapper<RequestStatusHistory> MAPPER = (rs, i) -> {
        Timestamp ts = rs.getTimestamp("changed_at");
        return new RequestStatusHistory(
                rs.getLong("id"),
                rs.getLong("request_id"),
                rs.getString("from_status"),
                rs.getString("to_status"),
                rs.getString("remarks"),
                rs.getObject("changed_by", Long.class),
                rs.getString("changed_by_name"),
                ts == null ? null : ts.toInstant());
    };

    private final JdbcTemplate jdbc;

    public RequestStatusHistoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void record(long requestId, String fromStatus, String toStatus, String remarks, Long changedBy) {
        jdbc.update("""
                insert into request_status_history (request_id, from_status, to_status, remarks, changed_by)
                values (?, ?, ?, ?, ?)
                """, requestId, fromStatus, toStatus, remarks, changedBy);
    }

    public List<RequestStatusHistory> findByRequest(long requestId) {
        return jdbc.query("""
                select h.id, h.request_id, h.from_status, h.to_status, h.remarks, h.changed_by,
                       h.changed_at,
                       nullif(trim(concat_ws(' ', u.first_name, u.last_name)), '') as changed_by_name
                  from request_status_history h
                  left join users u on u.id = h.changed_by
                 where h.request_id = ?
                 order by h.changed_at asc, h.id asc
                """, MAPPER, requestId);
    }
}
