import { useEffect, useState } from "react";
import { requestsAPI, getSession } from "../../lib/api";
import RequestsShell from "./RequestsShell";
import StatusBadge from "./StatusBadge";
import {
  formatDateTime,
  formatFee,
  formatPayment,
  formatPaymentMethod,
  handleExpiredSession,
  requestErrorMessage,
} from "./requestHelpers";

// Mirrors RequestStatus.canTransitionTo on the server.
const NEXT = {
  SUBMITTED: [["UNDER_REVIEW", "Start review"], ["REJECTED", "Reject"]],
  UNDER_REVIEW: [["APPROVED", "Approve"], ["REJECTED", "Reject"]],
  APPROVED: [["READY_FOR_PICKUP", "Mark ready for pickup"]],
  REJECTED: [],
  READY_FOR_PICKUP: [],
};

export default function RequestDetail() {
  const id = window.location.pathname.split("/").pop();
  const role = (getSession()?.role || "").toUpperCase();
  const isStaff = role === "ADMIN" || role === "STAFF";

  const [req, setReq] = useState(null);
  const [remarks, setRemarks] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  // Payment form (residents paying a fee-based request)
  const [methods, setMethods] = useState([]);
  const [method, setMethod] = useState("");
  const [reference, setReference] = useState("");
  const [payError, setPayError] = useState("");
  const [payBusy, setPayBusy] = useState(false);

  useEffect(() => {
    requestsAPI
      .get(id)
      .then(({ data }) => setReq(data))
      .catch((err) => {
        if (!handleExpiredSession(err)) setError(requestErrorMessage(err));
      });
  }, [id]);

  const canPay = !isStaff && req?.paymentStatus === "UNPAID";

  useEffect(() => {
    if (!canPay) return;
    requestsAPI
      .paymentMethods()
      .then(({ data }) => setMethods(data))
      .catch((err) => {
        if (!handleExpiredSession(err)) setPayError(requestErrorMessage(err));
      });
  }, [canPay]);

  const selectedMethod = methods.find((m) => m.code === method);

  async function change(status) {
    setError("");
    if (status === "REJECTED" && !remarks.trim()) {
      setError("Enter remarks explaining why the request is rejected.");
      return;
    }
    setBusy(true);
    try {
      const { data } = await requestsAPI.updateStatus(id, status, remarks);
      setReq(data);
      setRemarks("");
    } catch (err) {
      if (!handleExpiredSession(err)) setError(requestErrorMessage(err));
    } finally {
      setBusy(false);
    }
  }

  async function pay(e) {
    e.preventDefault();
    setPayError("");
    if (!selectedMethod) {
      setPayError("Choose a payment method.");
      return;
    }
    if (selectedMethod.requiresReference && !reference.trim()) {
      setPayError("Enter the reference number from your receipt.");
      return;
    }
    setPayBusy(true);
    try {
      const { data } = await requestsAPI.submitPayment(id, method, reference.trim());
      setReq(data);
      setMethod("");
      setReference("");
    } catch (err) {
      if (!handleExpiredSession(err)) setPayError(requestErrorMessage(err));
    } finally {
      setPayBusy(false);
    }
  }

  const backTo = isStaff ? "/admin/requests" : "/requests";
  const backLabel = isStaff ? "Back to all requests" : "Back to my requests";

  return (
    <RequestsShell title={req ? req.referenceNo : "Request"} backTo={backTo} backLabel={backLabel}>
      {!req && !error && <p>Loading request…</p>}
      {error && <p className="req-error" role="alert">{error}</p>}

      {req && (
        <>
          <section className="dash-card">
            <dl className="req-details">
              <dt>Certificate</dt><dd>{req.type}</dd>
              <dt>Resident</dt><dd>{req.residentName}</dd>
              <dt>Purpose</dt><dd>{req.purpose}</dd>
              <dt>Fee</dt><dd>{formatFee(req.fee)}</dd>
              <dt>Status</dt><dd><StatusBadge code={req.statusCode} label={req.status} /></dd>
              <dt>Payment</dt>
              <dd>
                {formatPayment(req.paymentStatus)}
                {req.paymentStatus === "PAID" && req.paymentMethod ? ` · ${formatPaymentMethod(req.paymentMethod)}` : ""}
                {req.paymentReferenceNo ? ` · Ref. ${req.paymentReferenceNo}` : ""}
              </dd>
              {req.remarks && (<><dt>Remarks</dt><dd>{req.remarks}</dd></>)}
            </dl>
          </section>

          {canPay && (
            <section className="dash-card req-payment">
              <h2 className="req-subtitle">Pay {formatFee(req.fee)}</h2>
              <p className="req-payment-lead">
                Choose how you paid, then enter the reference number from your receipt so the barangay can verify it.
              </p>
              <form className="req-pay-form" onSubmit={pay}>
                <div className="req-pay-methods" role="radiogroup" aria-label="Payment method">
                  {methods.map((m) => (
                    <label
                      key={m.code}
                      className={`req-pay-option${method === m.code ? " req-pay-option-on" : ""}`}
                    >
                      <input
                        type="radio"
                        name="payment-method"
                        value={m.code}
                        checked={method === m.code}
                        onChange={() => setMethod(m.code)}
                      />
                      <span>{m.name}</span>
                    </label>
                  ))}
                </div>

                {selectedMethod && (
                  <div className="req-info">
                    {selectedMethod.accountNumber && (
                      <p><strong>{selectedMethod.accountName}</strong> · {selectedMethod.accountNumber}</p>
                    )}
                    <p>{selectedMethod.instructions}</p>
                  </div>
                )}

                {selectedMethod?.requiresReference && (
                  <label className="req-pay-ref">
                    Reference number
                    <input
                      type="text"
                      maxLength={60}
                      value={reference}
                      onChange={(e) => setReference(e.target.value)}
                      placeholder="e.g. 1234 5678 9012"
                    />
                  </label>
                )}

                {payError && <p className="req-error" role="alert">{payError}</p>}
                <button type="submit" className="req-btn" disabled={payBusy || !method}>
                  {payBusy ? "Submitting…" : "Submit payment"}
                </button>
              </form>
            </section>
          )}

          {isStaff && NEXT[req.statusCode]?.length > 0 && (
            <section className="dash-card req-actions">
              <label>
                Remarks (required when rejecting)
                <textarea rows={2} maxLength={500} value={remarks} onChange={(e) => setRemarks(e.target.value)} />
              </label>
              <div className="req-btn-row">
                {NEXT[req.statusCode].map(([code, label]) => (
                  <button
                    key={code}
                    type="button"
                    disabled={busy}
                    className={code === "REJECTED" ? "req-btn req-btn-danger" : "req-btn"}
                    onClick={() => change(code)}
                  >
                    {label}
                  </button>
                ))}
              </div>
            </section>
          )}

          <section className="dash-card">
            <h2 className="req-subtitle">Status history</h2>
            <ol className="req-timeline">
              {req.history.map((h, i) => (
                <li key={i}>
                  <strong>{h.to}</strong>
                  <span> · {formatDateTime(h.changedAt)}</span>
                  {isStaff && <span> · by {h.changedBy}</span>}
                  {h.remarks && <p>{h.remarks}</p>}
                </li>
              ))}
            </ol>
          </section>
        </>
      )}
    </RequestsShell>
  );
}
