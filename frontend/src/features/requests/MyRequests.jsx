import { useEffect, useState } from "react";
import { requestsAPI, navigate } from "../../lib/api";
import RequestsShell from "./RequestsShell";
import StatusBadge from "./StatusBadge";
import { formatDate, formatFee, handleExpiredSession, requestErrorMessage } from "./requestHelpers";

export default function MyRequests() {
  const [rows, setRows] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    requestsAPI
      .mine()
      .then(({ data }) => setRows(data))
      .catch((err) => {
        if (!handleExpiredSession(err)) setError(requestErrorMessage(err));
      });
  }, []);

  return (
    <RequestsShell title="My requests">
      <div className="req-toolbar">
        <button type="button" className="req-btn" onClick={() => navigate("/requests/new")}>
          Request a certificate
        </button>
      </div>

      {error && <p className="req-error" role="alert">{error}</p>}
      {!rows && !error && <p>Loading your requests…</p>}
      {rows && rows.length === 0 && (
        <div className="dash-card"><p>You have no requests yet. Choose “Request a certificate” to start.</p></div>
      )}
      {rows && rows.length > 0 && (
        <div className="dash-card req-table-wrap">
          <table className="req-table">
            <thead>
              <tr><th>Reference</th><th>Certificate</th><th>Fee</th><th>Status</th><th>Submitted</th></tr>
            </thead>
            <tbody>
              {rows.map((r) => (
                <tr key={r.id}>
                  <td>
                    <button type="button" className="req-link" onClick={() => navigate(`/requests/${r.id}`)}>
                      {r.referenceNo}
                    </button>
                  </td>
                  <td>{r.type}</td>
                  <td>{formatFee(r.fee)}</td>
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
