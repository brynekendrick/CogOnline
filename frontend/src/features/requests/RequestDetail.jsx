import { useEffect, useState } from "react";
import { requestsAPI, photoAPI, getSession } from "../../lib/api";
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
  const [photoUrl, setPhotoUrl] = useState("");

  // Payment form (residents paying a fee-based request)
  const [methods, setMethods] = useState([]);
  const [method, setMethod] = useState("");
  const [reference, setReference] = useState("");
  const [payError, setPayError] = useState("");
  const [payBusy, setPayBusy] = useState(false);

  // PayMongo e-wallet (GCash/Maya) hosted checkout
  const [paymongoError, setPaymongoError] = useState("");
  const [paymongoNote, setPaymongoNote] = useState("");
  const [paymongoBusy, setPaymongoBusy] = useState(false);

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
    if (!isStaff || !req?.residentPhotoPath) return;
    let active = true;
    photoAPI
      .url(req.userId)
      .then(({ data }) => {
        if (active) setPhotoUrl(data.url);
      })
      .catch(() => {
        /* fall back to initials */
      });
    return () => {
      active = false;
    };
  }, [isStaff, req?.userId, req?.residentPhotoPath]);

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

  async function confirmPay() {
    setError("");
    setBusy(true);
    try {
      const { data } = await requestsAPI.confirmPayment(id);
      setReq(data);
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

  async function startPayMongo() {
    setPaymongoError("");
    setPaymongoNote("");
    setPaymongoBusy(true);
    try {
      const { data } = await requestsAPI.payMongoCheckout(id);
      window.open(data.checkoutUrl, "_blank", "noopener,noreferrer");
      setPaymongoNote(
        "PayMongo opened in a new tab. Finish paying with GCash or Maya, then come back here and tap “I've paid — verify”."
      );
    } catch (err) {
      if (!handleExpiredSession(err)) setPaymongoError(requestErrorMessage(err));
    } finally {
      setPaymongoBusy(false);
    }
  }

  async function verifyPayMongo() {
    setPaymongoError("");
    setPaymongoNote("");
    setPaymongoBusy(true);
    try {
      const { data } = await requestsAPI.payMongoVerify(id);
      setReq(data);
    } catch (err) {
      if (!handleExpiredSession(err)) setPaymongoError(requestErrorMessage(err));
    } finally {
      setPaymongoBusy(false);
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
            {isStaff && (
              <div className="req-resident-head">
                <div className="req-resident-avatar">
                  {photoUrl ? (
                    <img src={photoUrl} alt="" />
                  ) : (
                    (req.residentName || "?").charAt(0).toUpperCase()
                  )}
                </div>
                <div>
                  <span className="req-resident-label">Requesting resident</span>
                  <strong className="req-resident-name">{req.residentName}</strong>
                </div>
              </div>
            )}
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

          {isStaff && req.paymentStatus === "UNPAID" && (
            <section className="dash-card req-actions">
              <h2 className="req-subtitle">Payment confirmation</h2>
              <p className="req-payment-lead">
                {req.paymentReferenceNo
                  ? `Resident submitted a ${formatPaymentMethod(req.paymentMethod)} payment with reference ${req.paymentReferenceNo}. Confirm once verified.`
                  : "No online reference submitted. Confirm once the cash payment is received at the barangay hall counter."}
              </p>
              <div className="req-btn-row">
                <button type="button" className="req-btn" onClick={confirmPay} disabled={busy}>
                  {busy ? "Confirming…" : "Confirm payment received"}
                </button>
              </div>
            </section>
          )}

          {canPay && (
            <section className="dash-card req-payment req-paymongo">
              <h2 className="req-subtitle">Pay instantly with GCash or Maya</h2>
              <p className="req-payment-lead">
                Pay {formatFee(req.fee)} through PayMongo, our e-wallet partner. A secure
                checkout opens in a new tab; return here afterwards to record your payment.
              </p>
              <div className="req-btn-row">
                <button
                  type="button"
                  className="req-btn"
                  onClick={startPayMongo}
                  disabled={paymongoBusy}
                >
                  {paymongoBusy ? "Opening checkout…" : "Pay with GCash / Maya"}
                </button>
                <button
                  type="button"
                  className="req-btn req-btn-quiet"
                  onClick={verifyPayMongo}
                  disabled={paymongoBusy}
                >
                  I've paid — verify
                </button>
              </div>
              {paymongoNote && <p className="req-ok" role="status">{paymongoNote}</p>}
              {paymongoError && <p className="req-error" role="alert">{paymongoError}</p>}
            </section>
          )}

          {canPay && (
            <section className="dash-card req-payment">
              <h2 className="req-subtitle">Or pay {formatFee(req.fee)} manually</h2>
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
