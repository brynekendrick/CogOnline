import { useEffect, useState } from "react";
import { requestsAPI } from "../../lib/api";
import RequestsShell from "./RequestsShell";
import { fieldErrorsOf, handleExpiredSession, requestErrorMessage } from "./requestHelpers";

export default function FeeSettings() {
  const [types, setTypes] = useState([]);
  const [fees, setFees] = useState({});
  const [savedId, setSavedId] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    requestsAPI
      .types()
      .then(({ data }) => {
        setTypes(data);
        setFees(Object.fromEntries(data.map((t) => [t.id, String(t.fee)])));
      })
      .catch((err) => {
        if (!handleExpiredSession(err)) setError(requestErrorMessage(err));
      });
  }, []);

  async function save(id) {
    setSavedId(null);
    setError("");
    const value = Number(fees[id]);
    if (fees[id] === "" || Number.isNaN(value) || value < 0) {
      setError("Enter a fee of 0 or more.");
      return;
    }
    try {
      await requestsAPI.updateFee(id, value);
      setSavedId(id);
    } catch (err) {
      if (handleExpiredSession(err)) return;
      setError(fieldErrorsOf(err).fee || requestErrorMessage(err));
    }
  }

  return (
    <RequestsShell title="Certificate fees">
      <p>Set a fee of 0 for free certificates.</p>
      {error && <p className="req-error" role="alert">{error}</p>}
      <div className="dash-card req-table-wrap">
        <table className="req-table">
          <thead><tr><th>Certificate</th><th>Fee (₱)</th><th></th></tr></thead>
          <tbody>
            {types.map((t) => (
              <tr key={t.id}>
                <td>{t.name}</td>
                <td>
                  <input
                    type="number"
                    min="0"
                    step="0.01"
                    aria-label={`Fee for ${t.name}`}
                    value={fees[t.id] ?? ""}
                    onChange={(e) => setFees({ ...fees, [t.id]: e.target.value })}
                  />
                </td>
                <td>
                  <button type="button" className="req-btn" onClick={() => save(t.id)}>Save fee</button>
                  {savedId === t.id && <span className="req-ok" role="status"> Fee saved</span>}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </RequestsShell>
  );
}
