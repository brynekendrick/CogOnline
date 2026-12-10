import axios from "axios";

const API_URL = import.meta.env.VITE_API_URL || "http://localhost:8080";
export const SESSION_KEY = "serviline_session";

export function getSession() {
  try {
    return JSON.parse(sessionStorage.getItem(SESSION_KEY));
  } catch {
    return null;
  }
}

export function setSession(sessionData) {
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(sessionData));
}

export function updateSessionUser(user) {
  const existing = getSession();
  if (!existing || !user) return;
  setSession({
    ...existing,
    userId: user.id ?? existing.userId,
    firstName: user.firstName ?? existing.firstName,
    lastName: user.lastName ?? existing.lastName,
    email: user.email ?? existing.email,
    role: user.role ?? existing.role,
  });
}

export function clearSession() {
  sessionStorage.removeItem(SESSION_KEY);
}

export function navigate(path) {
  window.history.pushState(null, "", path);
  window.dispatchEvent(new Event("pushstate"));
}

const apiClient = axios.create({
  baseURL: API_URL,
  headers: {
    "Content-Type": "application/json",
  },
});

apiClient.interceptors.request.use((config) => {
  const session = getSession();
  if (session?.token) {
    config.headers.Authorization = `Bearer ${session.token}`;
  }
  return config;
});

export const authAPI = {
  register: (data) => apiClient.post("/api/auth/register", data),
  login: (data) => apiClient.post("/api/auth/login", data),
  me: () => apiClient.get("/api/auth/me"),
  logout: () => apiClient.post("/api/auth/logout"),
  changePassword: (data) => apiClient.post("/api/auth/change-password", data),
  forgotPassword: (data) => apiClient.post("/api/auth/forgot-password", data),
  validateResetToken: (token) =>
    apiClient.get("/api/auth/reset-password/validate", { params: { token } }),
  resetPassword: (data) => apiClient.post("/api/auth/reset-password", data),
};

export const profileAPI = {
  getProfile: () => apiClient.get("/api/profile"),
  updateProfile: (data) => apiClient.put("/api/profile", data),
  getProfileById: (id) => apiClient.get(`/api/profile/${id}`),
  updateProfileById: (id, data) => apiClient.put(`/api/profile/${id}`, data),
};

export const requestsAPI = {
  types: () => apiClient.get("/api/document-types"),
  updateFee: (id, fee) => apiClient.put(`/api/document-types/${id}/fee`, { fee }),
  paymentMethods: () => apiClient.get("/api/payment-methods"),
  create: (data) => apiClient.post("/api/requests", data),
  mine: () => apiClient.get("/api/requests/me"),
  queue: (status) => apiClient.get("/api/requests", { params: status ? { status } : {} }),
  get: (id) => apiClient.get(`/api/requests/${id}`),
  updateStatus: (id, status, remarks) =>
    apiClient.patch(`/api/requests/${id}/status`, { status, remarks }),
  submitPayment: (id, method, referenceNo) =>
    apiClient.post(`/api/requests/${id}/payment`, { method, referenceNo }),
  confirmPayment: (id) => apiClient.patch(`/api/requests/${id}/payment/confirm`),
  /** Starts a PayMongo (GCash/Maya) hosted checkout for this request's fee. */
  payMongoCheckout: (id) => apiClient.post(`/api/requests/${id}/paymongo/checkout`),
  /** Re-checks the PayMongo session and records the payment once it is paid. */
  payMongoVerify: (id) => apiClient.post(`/api/requests/${id}/paymongo/verify`),
};

export const chatAPI = {
  /** Sends a question to the Cog assistant (server-side Google Gemini call). */
  ask: (message) => apiClient.post("/api/chat", { message }),
};

export const photoAPI = {
  /** Uploads/replaces the signed-in user's profile photo (multipart, with progress). */
  upload: (file, onProgress) => {
    const form = new FormData();
    form.append("file", file);
    return apiClient.post("/api/profile/photo", form, {
      headers: { "Content-Type": "multipart/form-data" },
      onUploadProgress: onProgress,
    });
  },
  remove: () => apiClient.delete("/api/profile/photo"),
  /** Short-lived signed URL for a user's private photo. */
  url: (userId) => apiClient.get(`/api/photos/${userId}`),
};

export const adminAPI = {
  stats: () => apiClient.get("/api/admin/stats"),
  residents: (params) => apiClient.get("/api/admin/residents", { params }),
  resident: (id) => apiClient.get(`/api/admin/residents/${id}`),
  updateResident: (id, data) => apiClient.put(`/api/admin/residents/${id}`, data),
  setActive: (id, active) => apiClient.patch(`/api/admin/residents/${id}/active`, { active }),
};

export const addressAPI = {
  provinces: () => apiClient.get("/api/address/provinces"),
  cities: () => apiClient.get("/api/address/cities"),
};

export function evaluatePasswordRules(password = "") {
  return {
    minLength: password.length >= 8 && password.length <= 72,
    uppercase: /[A-Z]/.test(password),
    lowercase: /[a-z]/.test(password),
    number: /[0-9]/.test(password),
    special: /[^A-Za-z0-9]/.test(password),
  };
}

export function isStrongPassword(password = "") {
  const checks = evaluatePasswordRules(password);
  return Object.values(checks).every(Boolean);
}

export async function prefetchUserData() {}