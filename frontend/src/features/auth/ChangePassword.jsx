import { useState } from "react";
import Icon from "../../components/UI/Icons";
import PasswordChecklist from "../../components/UI/PasswordChecklist";
import WorkspaceShell from "../../shared/WorkspaceShell";
import { authAPI, isStrongPassword } from "../../lib/api";
import "./ChangePassword.css";

const SERVER_ERRORS = {
  INVALID_CURRENT_PASSWORD: "Your current password is incorrect.",
  SAME_PASSWORD: "Your new password must be different from your current password.",
  WEAK_PASSWORD:
    "Password must be 8–72 characters with uppercase, lowercase, number, and special character.",
  PASSWORD_MISMATCH: "New password and confirmation do not match.",
  UNAUTHORIZED: "Your session has expired. Please sign in again.",
};

export default function ChangePassword() {
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const [confirm, setConfirm] = useState("");
  const [show, setShow] = useState({ current: false, next: false, confirm: false });
  const [touched, setTouched] = useState({});
  const [errors, setErrors] = useState({});
  const [banner, setBanner] = useState({ type: "", text: "" });
  const [saving, setSaving] = useState(false);

  function validate(values) {
    const errs = {};
    if (!values.current) errs.current = "Current password is required.";
    if (!values.next) errs.next = "New password is required.";
    else if (!isStrongPassword(values.next)) {
      errs.next =
        "Password must be 8–72 chars with uppercase, lowercase, number, and special character.";
    } else if (values.next === values.current) {
      errs.next = "Choose a password different from your current one.";
    }
    if (!values.confirm) errs.confirm = "Please confirm your new password.";
    else if (values.next !== values.confirm) errs.confirm = "Passwords do not match.";
    return errs;
  }

  function change(field, value) {
    const values = { current, next, confirm, [field]: value };
    if (field === "current") setCurrent(value);
    else if (field === "next") setNext(value);
    else setConfirm(value);
    setBanner((b) => (b.type === "error" ? { type: "", text: "" } : b));
    if (touched[field]) {
      const errs = validate(values);
      setErrors((prev) => ({ ...prev, [field]: errs[field] }));
    }
  }

  function blur(field) {
    setTouched((prev) => ({ ...prev, [field]: true }));
    const errs = validate({ current, next, confirm });
    setErrors((prev) => ({ ...prev, [field]: errs[field] }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    const errs = validate({ current, next, confirm });
    setTouched({ current: true, next: true, confirm: true });
    setErrors(errs);
    if (Object.keys(errs).length > 0) {
      setBanner({ type: "error", text: "Please fix the highlighted fields before saving." });
      return;
    }

    setSaving(true);
    setBanner({ type: "", text: "" });
    try {
      await authAPI.changePassword({
        currentPassword: current,
        newPassword: next,
        confirmPassword: confirm,
      });
      setCurrent("");
      setNext("");
      setConfirm("");
      setTouched({});
      setErrors({});
      setBanner({
        type: "success",
        text: "Password changed successfully. Your other active sessions were signed out.",
      });
    } catch (err) {
      const code = err.response?.data?.message;
      setBanner({
        type: "error",
        text: SERVER_ERRORS[code] || "We couldn't change your password. Please try again.",
      });
    } finally {
      setSaving(false);
    }
  }

  const eye = (field) => (
    <button
      type="button"
      className="cp-eye"
      onClick={() => setShow((s) => ({ ...s, [field]: !s[field] }))}
      aria-label={show[field] ? "Hide password" : "Show password"}
    >
      <Icon name={show[field] ? "eye-off" : "eye"} size={16} />
    </button>
  );

  return (
    <WorkspaceShell
      title="Change Password"
      subtitle="Keep your account secure by choosing a strong, unique password."
    >
      {banner.text && (
        <div className={banner.type === "success" ? "alert-success" : "alert-error"}>
          <Icon
            name={banner.type === "success" ? "success" : "warning"}
            size={16}
            className="alert-icon"
          />
          <span>{banner.text}</span>
        </div>
      )}

      <form className="cp-card" onSubmit={handleSubmit} noValidate>
        <div className="cp-field">
          <label>
            Current Password <span className="req">*</span>
          </label>
          <div className="cp-input">
            <input
              type={show.current ? "text" : "password"}
              value={current}
              onChange={(e) => change("current", e.target.value)}
              onBlur={() => blur("current")}
              placeholder="Enter your current password"
              autoComplete="current-password"
              className={errors.current && touched.current ? "error" : ""}
            />
            {eye("current")}
          </div>
          {errors.current && touched.current && <span className="err-msg">{errors.current}</span>}
        </div>

        <div className="cp-field">
          <label>
            New Password <span className="req">*</span>
          </label>
          <div className="cp-input">
            <input
              type={show.next ? "text" : "password"}
              value={next}
              onChange={(e) => change("next", e.target.value)}
              onBlur={() => blur("next")}
              placeholder="Create a strong password"
              autoComplete="new-password"
              className={errors.next && touched.next ? "error" : ""}
            />
            {eye("next")}
          </div>
          {errors.next && touched.next && <span className="err-msg">{errors.next}</span>}
        </div>

        <div className="cp-field">
          <label>
            Confirm New Password <span className="req">*</span>
          </label>
          <div className="cp-input">
            <input
              type={show.confirm ? "text" : "password"}
              value={confirm}
              onChange={(e) => change("confirm", e.target.value)}
              onBlur={() => blur("confirm")}
              placeholder="Re-enter your new password"
              autoComplete="new-password"
              className={errors.confirm && touched.confirm ? "error" : ""}
            />
            {eye("confirm")}
          </div>
          {errors.confirm && touched.confirm && <span className="err-msg">{errors.confirm}</span>}
        </div>

        <PasswordChecklist password={next} confirmPassword={confirm} />

        <button type="submit" className="btn-primary cp-submit" disabled={saving}>
          {saving ? (
            <span className="btn-content-loading">
              <span className="btn-loading-spinner" />
              Updating Password…
            </span>
          ) : (
            "Update Password"
          )}
        </button>
      </form>
    </WorkspaceShell>
  );
}
