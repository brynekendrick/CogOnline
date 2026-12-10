package com.barangay.repository;

import com.barangay.model.ServiceRequest;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class ServiceRequestRepository {

    private static final String COLS = """
            r.id, r.reference_no, r.user_id, r.document_type_id, r.purpose, r.status,
            r.payment_status, r.payment_method, r.payment_reference_no, r.payment_submitted_at,
            r.fee_amount, r.admin_remarks, r.processed_by, r.payment_confirmed_at,
            r.created_at, r.updated_at,
            u.username as u_username, u.first_name as u_first, u.middle_name as u_middle,
            u.last_name as u_last, u.email as u_email, u.phone as u_phone, u.photo_path as u_photo,
            dt.name as dt_name, dt.code as dt_code, dt.requirements as dt_req,
            p.first_name as p_first, p.last_name as p_last
            """;

    private static final String FROM = """
             from requests r
             join users u on u.id = r.user_id
             join document_types dt on dt.id = r.document_type_id
             left join users p on p.id = r.processed_by
            """;

    private static final RowMapper<ServiceRequest> MAPPER = (rs, i) -> new ServiceRequest(
            rs.getLong("id"),
            rs.getString("reference_no"),
            rs.getLong("user_id"),
            joinName(rs.getString("u_first"), rs.getString("u_middle"), rs.getString("u_last")),
            rs.getString("u_username"),
            rs.getString("u_email"),
            rs.getString("u_phone"),
            rs.getString("u_photo"),
            rs.getLong("document_type_id"),
            rs.getString("dt_name"),
            rs.getString("dt_code"),
            rs.getString("dt_req"),
            rs.getString("purpose"),
            rs.getString("status"),
            rs.getString("payment_status"),
            rs.getString("payment_method"),
            rs.getString("payment_reference_no"),
            toInstant(rs.getTimestamp("payment_submitted_at")),
            rs.getBigDecimal("fee_amount"),
            rs.getString("admin_remarks"),
            rs.getObject("processed_by", Long.class),
            joinName(rs.getString("p_first"), rs.getString("p_last")),
            toInstant(rs.getTimestamp("payment_confirmed_at")),
            toInstant(rs.getTimestamp("created_at")),
            toInstant(rs.getTimestamp("updated_at")));

    private final JdbcTemplate jdbc;

    public ServiceRequestRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public long insert(long userId, long documentTypeId, String purpose, BigDecimal fee, String paymentStatus) {
        Long id = jdbc.queryForObject("""
                insert into requests (user_id, document_type_id, purpose, fee_amount, payment_status)
                values (?, ?, ?, ?, ?)
                returning id
                """, Long.class, userId, documentTypeId, purpose, fee, paymentStatus);
        return id == null ? 0 : id;
    }

    public Optional<ServiceRequest> findById(long id) {
        return jdbc.query("select " + COLS + FROM + " where r.id = ?", MAPPER, id).stream().findFirst();
    }

    public List<ServiceRequest> findByUser(long userId) {
        return jdbc.query("select " + COLS + FROM + " where r.user_id = ? order by r.created_at desc",
                MAPPER, userId);
    }

    public List<ServiceRequest> findQueue(String status) {
        if (status == null || status.isBlank()) {
            return jdbc.query("select " + COLS + FROM + " order by r.created_at desc", MAPPER);
        }
        return jdbc.query("select " + COLS + FROM + " where r.status = ? order by r.created_at desc",
                MAPPER, status);
    }

    public boolean existsOpenRequest(long userId, long documentTypeId) {
        Integer n = jdbc.queryForObject("""
                select count(*) from requests
                 where user_id = ?
                   and document_type_id = ?
                   and status in ('SUBMITTED','UNDER_REVIEW','APPROVED')
                """, Integer.class, userId, documentTypeId);
        return n != null && n > 0;
    }

    public int updateStatus(long id, String status, String remarks, Long processedBy) {
        return jdbc.update("""
                update requests
                   set status = ?, admin_remarks = ?, processed_by = ?, updated_at = now()
                 where id = ?
                """, status, remarks, processedBy, id);
    }

    public int submitPayment(long id, String method, String referenceNo) {
        return jdbc.update("""
                update requests
                   set payment_method = ?, payment_reference_no = ?, payment_submitted_at = now(),
                       updated_at = now()
                 where id = ? and payment_status = 'UNPAID'
                """, method, referenceNo, id);
    }

    public int confirmPayment(long id, long confirmedBy) {
        return jdbc.update("""
                update requests
                   set payment_status = 'PAID', payment_confirmed_by = ?, payment_confirmed_at = now(),
                       updated_at = now()
                 where id = ? and payment_status = 'UNPAID'
                """, confirmedBy, id);
    }

    public int savePayMongoCheckout(long id, String checkoutId, String status) {
        return jdbc.update("""
                update requests
                   set paymongo_checkout_id = ?, paymongo_status = ?, updated_at = now()
                 where id = ?
                """, checkoutId, status, id);
    }

    public String findPayMongoCheckoutId(long id) {
        List<String> ids = jdbc.query(
                "select paymongo_checkout_id from requests where id = ?",
                (rs, i) -> rs.getString(1), id);
        return ids.isEmpty() ? null : ids.get(0);
    }

    public long countAll() {
        Long n = jdbc.queryForObject("select count(*) from requests", Long.class);
        return n == null ? 0 : n;
    }

    public long countByStatus(String status) {
        Long n = jdbc.queryForObject("select count(*) from requests where status = ?", Long.class, status);
        return n == null ? 0 : n;
    }

    public long countByPaymentStatus(String paymentStatus) {
        Long n = jdbc.queryForObject(
                "select count(*) from requests where payment_status = ?", Long.class, paymentStatus);
        return n == null ? 0 : n;
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private static String joinName(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isBlank()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(p.trim());
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
