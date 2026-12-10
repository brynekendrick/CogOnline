import { clearSession, navigate } from "../../lib/api";

const MESSAGES = {
  DUPLICATE_ACTIVE_REQUEST: "You already have an open request for this certificate. Wait until it is finished before requesting it again.",
  DOCUMENT_TYPE_NOT_FOUND: "That certificate type no longer exists. Refresh the page and try again.",
  REQUEST_NOT_FOUND: "We couldn't find that request.",
  INVALID_STATUS_TRANSITION: "This request can't move to that status. Refresh the page to see its current status.",
  REMARKS_REQUIRED: "Enter remarks explaining why the request is rejected.",
  PAYMENT_REQUIRED: "The fee must be paid before this request can be approved.",
  INVALID_PAYMENT_METHOD: "Choose one of the listed payment methods.",
  PAYMENT_NOT_REQUIRED: "This certificate is free, so no payment is needed.",
  PAYMENT_ALREADY_SUBMITTED: "A payment is already recorded (or waiting) for this request.",
  PAYMENT_REFERENCE_REQUIRED: "Enter the reference number from your payment receipt.",
  PAYMONGO_UNAVAILABLE: "The PayMongo e-wallet service is temporarily unavailable. Please try again in a moment.",
  PAYMONGO_NOT_CONFIGURED: "E-wallet payment isn't available right now. Please pay at the barangay hall instead.",
  PAYMONGO_NO_CHECKOUT: "Start an e-wallet checkout first, then come back and verify your payment.",
  PAYMONGO_NOT_PAID: "We haven't seen your e-wallet payment yet. Finish paying in GCash/Maya, then tap Verify again.",
  FORBIDDEN: "Your account doesn't have access to this action.",
  ACCOUNT_PENDING: "Your account is waiting for confirmation from the Barangay.",
  VALIDATION_ERROR: "Check the highlighted fields and try again.",
};

/** Turns a backend error code into a sentence the resident can act on. */
export function requestErrorMessage(err) {
  const code = err?.response?.data?.message;
  return MESSAGES[code] || "Something went wrong. Check your connection and try again.";
}

export function fieldErrorsOf(err) {
  return err?.response?.data?.errors || {};
}

/** Returns true (and sends the user to the login page) when the session has expired. */
export function handleExpiredSession(err) {
  if (err?.response?.status === 401) {
    clearSession();
    navigate("/login");
    return true;
  }
  return false;
}

export function formatFee(fee) {
  const n = Number(fee);
  return n === 0 ? "Free" : `₱${n.toFixed(2)}`;
}

const PAYMENT_STATUS_LABELS = {
  NOT_REQUIRED: "Not required",
  UNPAID: "Unpaid",
  PAID: "Paid",
};

const PAYMENT_METHOD_LABELS = {
  GCASH: "GCash",
  MAYA: "Maya",
  BANK_TRANSFER: "Bank transfer",
  CASH: "Cash at barangay hall",
  PAYMONGO: "PayMongo (GCash / Maya)",
};

export function formatPayment(status) {
  return PAYMENT_STATUS_LABELS[status] || status || "—";
}

export function formatPaymentMethod(code) {
  return PAYMENT_METHOD_LABELS[code] || code || "—";
}

export function formatDateTime(value) {
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? "—" : d.toLocaleString();
}

export function formatDate(value) {
  const d = new Date(value);
  return Number.isNaN(d.getTime()) ? "—" : d.toLocaleDateString();
}
