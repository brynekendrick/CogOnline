import { useEffect, useState } from "react";
import { requestsAPI, navigate } from "../../lib/api";
import RequestsShell from "./RequestsShell";
import { fieldErrorsOf, formatFee, handleExpiredSession, requestErrorMessage } from "./requestHelpers";

export default function RequestForm() {
  const [types, setTypes] = useState([]);
  const [typeId, setTypeId] = useState("");
  const [purpose, setPurpose] = useState("");
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    requestsAPI
      .types()
      .then(({ data }) => setTypes(data))
      .catch((err) => {
        if (!handleExpiredSession(err)) setError(requestErrorMessage(err));
      });
  }, []);

  const selected = types.find((t) => String(t.id) === String(typeId));

  async function submit(e) {
    e.preventDefault();
    setError("");
    const errs = {};
    if (!typeId) errs.typeId = "Choose a certificate type";
    if (purpose.trim().length < 5) errs.purpose = "Purpose must be at least 5 characters";
    setFieldErrors(errs);
    if (Object.keys(errs).length) return;

    setBusy(true);
    try {
      const { data } = await requestsAPI.create({ typeId: Number(typeId), purpose });
      navigate(`/requests/${data.id}`);
    } catch (err) {
      if (handleExpiredSession(err)) return;
      setError(requestErrorMessage(err));
      setFieldErrors(fieldErrorsOf(err));
    } finally {
      setBusy(false);
    }
  }

  return (
    <RequestsShell title="Request a certificate" backTo="/requests" backLabel="Back to my requests">
      <form className="dash-card req-form" onSubmit={submit} noValidate>
        <label>
          Certificate type
          <select value={typeId} onChange={(e) => setTypeId(e.target.value)}>
            <option value="">Select a certificate</option>
            {types.map((t) => (
              <option key={t.id} value={t.id}>{t.name}</option>
            ))}
          </select>
          {fieldErrors.typeId && <span className="req-field-error">{fieldErrors.typeId}</span>}
        </label>

        {selected && (
          <div className="req-info">
            <p><strong>Fee:</strong> {formatFee(selected.fee)}</p>
            {selected.requirements && <p><strong>Bring to the barangay hall:</strong> {selected.requirements}</p>}
          </div>
        )}

        <label>
          Purpose
          <textarea
            rows={3}
            maxLength={255}
            value={purpose}
            onChange={(e) => setPurpose(e.target.value)}
            placeholder="For example: job application, scholarship, school enrollment"
          />
          {fieldErrors.purpose && <span className="req-field-error">{fieldErrors.purpose}</span>}
        </label>

        {error && <p className="req-error" role="alert">{error}</p>}
        <button type="submit" className="req-btn" disabled={busy}>
          {busy ? "Submitting…" : "Submit request"}
        </button>
      </form>
    </RequestsShell>
  );
}
