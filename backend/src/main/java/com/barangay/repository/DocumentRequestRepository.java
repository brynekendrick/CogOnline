package com.barangay.repository;

import com.barangay.model.HistoryRow;
import com.barangay.model.RequestRow;
import com.barangay.model.RequestStatus;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentRequestRepository {

    private static final String SELECT = """
            select r.id, r.user_id, r.type_id, r.reference_no, t.name as type_name, t.fee,
                   r.purpose, r.status, r.remarks, r.payment_status,
                   r.payment_method, r.payment_reference_no, r.paid_at, r.created_at,
                   u.first_name || ' ' || u.last_name as resident_name
              from document_requests r
              join document_types t on t.id = r.type_id
              join users u on u.id = r.user_id
            """;

    private static final RowMapper<RequestRow> ROW_MAPPER = (rs, i) -> {
        Timestamp created = rs.getTimestamp("created_at");
        Timestamp paid = rs.getTimestamp("paid_at");
        return new RequestRow(
                rs.getLong("id"),
                rs.getLong("user_id"),
                rs.getLong("type_id"),
                rs.getString("reference_no"),
                rs.getString("type_name"),
                rs.getBigDecimal("fee"),
                rs.getString("purpose"),
                RequestStatus.valueOf(rs.getString("status")),
                rs.getString("remarks"),
                rs.getString("payment_status"),
                rs.getString("payment_method"),
                rs.getString("payment_reference_no"),
                paid != null ? paid.toInstant() : null,
                rs.getString("resident_name"),
                created != null ? created.toInstant() : Instant.now());
    };

    private static final RowMapper<HistoryRow> HISTORY_MAPPER = (rs, i) -> {
        String old = rs.getString("old_status");
        Timestamp changed = rs.getTimestamp("changed_at");
        return new HistoryRow(
                old == null ? null : RequestStatus.valueOf(old),
                RequestStatus.valueOf(rs.getString("new_status")),
                rs.getString("remarks"),
                rs.getString("changed_by_name"),
                changed != null ? changed.toInstant() : Instant.now());
    };

    private final JdbcTemplate jdbc;

    public DocumentRequestRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Reserve the next id so the reference number can be built before the insert. */
    public long nextId() {
        Long id = jdbc.queryForObject(
                "select nextval(pg_get_serial_sequence('document_requests','id'))", Long.class);
        return id == null ? 0L : id;
    }

    public void insert(long id, long userId, long typeId, String referenceNo,
                       String purpose, String paymentStatus) {
        jdbc.update("""
                insert into document_requests (id, user_id, type_id, reference_no, purpose, status, payment_status)
                values (?,?,?,?,?,'SUBMITTED',?)
                """, id, userId, typeId, referenceNo, purpose, paymentStatus);
    }

    public Optional<RequestRow> findById(long id) {
        return jdbc.query(SELECT + " where r.id = ?", ROW_MAPPER, id).stream().findFirst();
    }

    public List<RequestRow> findByUser(long userId) {
        return jdbc.query(SELECT + " where r.user_id = ? order by r.created_at desc", ROW_MAPPER, userId);
    }

    public List<RequestRow> findAll(RequestStatus statusOrNull) {
        if (statusOrNull == null) {
            return jdbc.query(SELECT + " order by r.created_at desc", ROW_MAPPER);
        }
        return jdbc.query(SELECT + " where r.status = ? order by r.created_at asc",
                ROW_MAPPER, statusOrNull.name());
    }

    public boolean existsActive(long userId, long typeId) {
        Integer n = jdbc.queryForObject("""
                select count(*) from document_requests
                 where user_id = ? and type_id = ?
                   and status in ('SUBMITTED','UNDER_REVIEW','APPROVED')
                """, Integer.class, userId, typeId);
        return n != null && n > 0;
    }

    /** Only updates if the request is still in the status the caller saw (guards against two staff clicking at once). */
    public boolean updateStatus(long id, RequestStatus expected, RequestStatus next, String remarks) {
        return jdbc.update("""
                update document_requests
                   set status = ?, remarks = ?, updated_at = now()
                 where id = ? and status = ?
                """, next.name(), remarks, id, expected.name()) == 1;
    }

    /** Records the resident's chosen payment method + reference number and marks the fee as paid. */
    public void submitPayment(long id, String method, String referenceNo) {
        jdbc.update("""
                update document_requests
                   set payment_method = ?, payment_reference_no = ?, payment_status = 'PAID',
                       paid_at = now(), updated_at = now()
                 where id = ?
                """, method, referenceNo, id);
    }

    public void addHistory(long requestId, RequestStatus oldStatus, RequestStatus newStatus,
                           String remarks, long changedBy) {
        jdbc.update("""
                insert into request_status_history (request_id, old_status, new_status, remarks, changed_by)
                values (?,?,?,?,?)
                """, requestId, oldStatus == null ? null : oldStatus.name(), newStatus.name(), remarks, changedBy);
    }

    public List<HistoryRow> history(long requestId) {
        return jdbc.query("""
                select h.old_status, h.new_status, h.remarks, h.changed_at,
                       u.first_name || ' ' || u.last_name as changed_by_name
                  from request_status_history h
                  join users u on u.id = h.changed_by
                 where h.request_id = ?
                 order by h.changed_at asc, h.id asc
                """, HISTORY_MAPPER, requestId);
    }
}
