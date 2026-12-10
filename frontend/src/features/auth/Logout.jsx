import { useCallback, useEffect, useState } from "react";
import Icon from "../../components/UI/Icons";
import { authAPI, clearSession, navigate } from "../../lib/api";
import "./Logout.css";

export default function Logout() {
  const [busy, setBusy] = useState(false);

  const redirectToLogin = useCallback(async () => {
    if (busy) return;
    setBusy(true);
    try {
      // Revoke the JWT server-side so a copied token can no longer be used (ISS-04).
      await authAPI.logout();
    } catch {
      // Even if revocation fails (e.g. expired token) we still clear the local session.
    } finally {
      clearSession();
      sessionStorage.removeItem("pre_logout_path");
      navigate("/login");
    }
  }, [busy]);

  const redirectToDashboard = useCallback(() => {
    if (busy) return;
    const preLogoutPath = sessionStorage.getItem("pre_logout_path") || "/dashboard";
    navigate(preLogoutPath);
  }, [busy]);

  useEffect(() => {
    const handleKeyPress = (e) => {
      if (e.key === "Escape") redirectToDashboard();
    };
    window.addEventListener("keydown", handleKeyPress);
    return () => window.removeEventListener("keydown", handleKeyPress);
  }, [redirectToDashboard]);

  return (
    <div className="logout-container">
      <div className="logout-overlay" onClick={redirectToDashboard}></div>
      <div className="logout-modal">
        <div className="logout-icon" style={{ display: 'inline-flex', alignItems: 'center', justifyContent: 'center', marginBottom: '24px' }}>
          <Icon name="logout" size={24} />
        </div>
        <h2>Are you sure you want to logout?</h2>
        <p>You will be signed out of your CogOnline account. Your data is safe and secure.</p>

        <div className="logout-actions">
          <button className="btn-cancel" onClick={redirectToDashboard} disabled={busy}>
            Cancel
          </button>
          <button className="btn-confirm-logout" onClick={redirectToLogin} disabled={busy}>
            {busy ? "Signing out…" : "Yes, Logout"}
          </button>
        </div>

        <p className="logout-hint">Press <kbd>ESC</kbd> to cancel</p>
      </div>
    </div>
  );
}
