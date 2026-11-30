import { useEffect, useState } from "react";
import { requestsAPI, navigate } from "../../lib/api";
import RequestsShell from "./RequestsShell";
import StatusBadge from "./StatusBadge";
import { formatDate, handleExpiredSession, requestErrorMessage } from "./requestHelpers";

const FILTERS = [
  ["SUBMITTED", "Submitted"],
  ["UNDER_REVIEW", "Under Review"],
  ["APPROVED", "Approved"],
  ["READY_FOR_PICKUP", "Ready for Pickup"],
  ["REJECTED", "Rejected"],
  ["", "All"],
];

export default function StaffQueue() {
  const [status, setStatus] = useState("SUBMITTED");
  const [rows, setRows] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let current = true;
    setRows(null);
    setError("");
    requestsAPI
      .queue(status)
      .then(({ data }) => current && setRows(data))
      .catch((err) => {
        if (current && !handleExpiredSession(err)) setError(requestErrorMessage(err));
      });
    return () => {
      current = false;
    };
  }, [status]);

  return (
    <RequestsShell title="Certificate requests">
      <div className="req-btn-row">
        {FILTERS.map(([code, label]) => (
          <button
            key={label}
            type="button"
            className={status === code ? "req-btn" : "req-btn req-btn-quiet"}
            onClick={() => setStatus(code)}
          >
            {label}
          </button>
        ))}
      </div>

      {error && <p className="req-error" role="alert">{error}</p>}
      {!rows && !error && <p>Loading requests…</p>}
      {rows && rows.length === 0 && (
        <div className="dash-card"><p>No requests with this status.</p></div>
      )}
      {rows && rows.length > 0 && (
        <div className="dash-card req-table-wrap">
          <table className="req-table">
            <thead>
              <tr><th>Reference</th><th>Resident</th><th>Certificate</th><th>Status</th><th>Submitted</th></tr>
            </thead>
            <tbody>
              {rows.map((r) => (
                <tr key={r.id}>
                  <td>
                    <button type="button" className="req-link" onClick={() => navigate(`/requests/${r.id}`)}>
                      {r.referenceNo}
                    </button>
                  </td>
                  <td>{r.residentName}</td>
                  <td>{r.type}</td>
                  <td><StatusBadge code={r.statusCode} label={r.status} /></td>
                  <td>{formatDate(r.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </RequestsShell>
  );
}
