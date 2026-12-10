import { useEffect, useState } from "react";
import Icon from "../../components/UI/Icons";
import WorkspaceShell from "../../shared/WorkspaceShell";
import { adminAPI, photoAPI } from "../../lib/api";
import { formatDate, formatFee, handleExpiredSession, requestErrorMessage } from "../requests/requestHelpers";
import "./ResidentManagement.css";

const STATUS_FILTERS = [
  ["", "All"],
  ["active", "Active"],
  ["inactive", "Inactive"],
];

const CIVIL_STATUSES = ["Single", "Married", "Widowed", "Separated"];
const PAGE_SIZE = 10;

const SERVER_ERRORS = {
  EMAIL_EXISTS: "That email address is already used by another account.",
  PHONE_EXISTS: "That phone number is already used by another account.",
  USERNAME_EXISTS: "That username is already taken.",
  INVALID_PHONE: "Phone number must follow the +63XXXXXXXXXX format.",
  INVALID_DOB: "Enter a valid date of birth (not in the future, not before 1900).",
  INVALID_CIVIL_STATUS: "Please choose a valid civil status.",
  RESIDENT_NOT_FOUND: "This resident could not be found.",
  CANNOT_MODIFY_OWN_ACCOUNT: "You cannot deactivate your own administrator account.",
};

function initialsOf(name = "?") {
  return name
    .split(" ")
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p.charAt(0))
    .join("")
    .toUpperCase();
}

function validate(form) {
  const errs = {};
  if (!form.firstName.trim()) errs.firstName = "First name is required.";
  if (!form.lastName.trim()) errs.lastName = "Last name is required.";
  if (!form.username.trim()) errs.username = "Username is required.";
  else if (form.username.trim().length < 3) errs.username = "At least 3 characters.";
  if (!form.email.trim()) errs.email = "Email is required.";
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) errs.email = "Enter a valid email.";
  const phone = (form.phone || "").replace(/\s/g, "");
  if (!phone || phone === "+63") errs.phone = "Phone number is required.";
  else if (!/^\+63[0-9]{10}$/.test(phone)) errs.phone = "Use +63XXXXXXXXXX.";
  if (!form.dob) errs.dob = "Date of birth is required.";
  else if (new Date(form.dob) > new Date()) errs.dob = "Cannot be in the future.";
  if (!form.civilStatus.trim()) errs.civilStatus = "Civil status is required.";
  if (!form.street.trim()) errs.street = "Street is required.";
  if (!form.purok.trim()) errs.purok = "Purok is required.";
  if (!form.barangay.trim()) errs.barangay = "Barangay is required.";
  if (!form.city.trim()) errs.city = "City is required.";
  if (!form.province.trim()) errs.province = "Province is required.";
  if (!form.postalCode.trim()) errs.postalCode = "Postal code is required.";
  return errs;
}

export default function ResidentManagement() {
  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [page, setPage] = useState(1);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [reloadKey, setReloadKey] = useState(0);

  // Detail panel
  const [selected, setSelected] = useState(null);
  const [photoUrl, setPhotoUrl] = useState("");
  const [detailLoading, setDetailLoading] = useState(false);

  // Inline edit
  const [editing, setEditing] = useState(false);
  const [form, setForm] = useState(null);
  const [editErrors, setEditErrors] = useState({});
  const [editBanner, setEditBanner] = useState({ type: "", text: "" });
  const [saving, setSaving] = useState(false);
  const [actionBusy, setActionBusy] = useState(false);

  // Debounced list fetch
  useEffect(() => {
    const handle = setTimeout(() => {
      let active = true;
      setLoading(true);
      setError("");
      adminAPI
        .residents({ q: query.trim() || undefined, status: statusFilter || undefined, page, size: PAGE_SIZE })
        .then(({ data: res }) => {
          if (active) setData(res);
        })
        .catch((err) => {
          if (active && !handleExpiredSession(err)) setError(requestErrorMessage(err));
        })
        .finally(() => {
          if (active) setLoading(false);
        });
      return () => {
        active = false;
      };
    }, 280);
    return () => clearTimeout(handle);
  }, [query, statusFilter, page, reloadKey]);

  function refresh() {
    setReloadKey((k) => k + 1);
  }

  function openResident(row) {
    setSelected(row);
    setEditing(false);
    setForm(null);
    setEditBanner({ type: "", text: "" });
    setEditErrors({});
    setPhotoUrl("");
    setDetailLoading(true);
    adminAPI
      .resident(row.id)
      .then(({ data: detail }) => {
        setSelected(detail);
        if (detail.photoPath) {
          photoAPI
            .url(detail.id)
            .then(({ data: p }) => setPhotoUrl(p.url))
            .catch(() => {});
        }
      })
      .catch((err) => {
        if (!handleExpiredSession(err)) setEditBanner({ type: "error", text: requestErrorMessage(err) });
      })
      .finally(() => setDetailLoading(false));
  }

  function closePanel() {
    setSelected(null);
    setEditing(false);
    setForm(null);
  }

  function startEditing() {
    setForm({
      firstName: selected.firstName || "",
      middleName: selected.middleName || "",
      lastName: selected.lastName || "",
      username: selected.username || "",
      email: selected.email || "",
      phone: selected.phone || "+63",
      dob: selected.dob || "",
      civilStatus: selected.civilStatus || "Single",
      street: selected.street || "",
      purok: selected.purok || "",
      barangay: selected.barangay || "",
      city: selected.city || "",
      province: selected.province || "",
      postalCode: selected.postalCode || "",
    });
    setEditErrors({});
    setEditBanner({ type: "", text: "" });
    setEditing(true);
  }

  async function saveEdit(e) {
    e.preventDefault();
    const errs = validate(form);
    setEditErrors(errs);
    if (Object.keys(errs).length) {
      setEditBanner({ type: "error", text: "Please fix the highlighted fields before saving." });
      return;
    }
    setSaving(true);
    setEditBanner({ type: "", text: "" });
    try {
      const payload = { ...form, middleName: form.middleName.trim(), phone: form.phone.replace(/\s/g, "") };
      await adminAPI.updateResident(selected.id, payload);
      setEditBanner({ type: "success", text: "Resident details updated." });
      setEditing(false);
      refresh();
      openResident({ id: selected.id });
    } catch (err) {
      if (handleExpiredSession(err)) return;
      const code = err.response?.data?.message;
      setEditBanner({
        type: "error",
        text: SERVER_ERRORS[code] || "Unable to update this resident. Please try again.",
      });
    } finally {
      setSaving(false);
    }
  }

  async function toggleActive() {
    const next = !selected.active;
    const verb = next ? "activate" : "deactivate";
    if (!window.confirm(`Are you sure you want to ${verb} ${selected.fullName}?`)) return;
    setActionBusy(true);
    setEditBanner({ type: "", text: "" });
    try {
      await adminAPI.setActive(selected.id, next);
      setSelected((s) => ({ ...s, active: next }));
      setEditBanner({ type: "success", text: `Account ${next ? "activated" : "deactivated"}.` });
      refresh();
    } catch (err) {
      if (handleExpiredSession(err)) return;
      const code = err.response?.data?.message;
      setEditBanner({
        type: "error",
        text: SERVER_ERRORS[code] || "Unable to change this account's status.",
      });
    } finally {
      setActionBusy(false);
    }
  }

  const editField = (name) => ({
    name,
    value: form[name],
    onChange: (e) => setForm({ ...form, [name]: e.target.value }),
    className: editErrors[name] ? "error" : "",
  });

  return (
    <WorkspaceShell title="Resident Management" subtitle="Search, review, and manage resident accounts.">
      <div className="rm-toolbar">
        <div className="rm-search">
          <Icon name="search" size={17} />
          <input
            type="search"
            placeholder="Search by name, username, or email"
            value={query}
            onChange={(e) => {
              setQuery(e.target.value);
              setPage(1);
            }}
          />
        </div>
        <div className="rm-filters">
          {STATUS_FILTERS.map(([code, label]) => (
            <button
              key={label}
              type="button"
              className={`req-btn${statusFilter === code ? "" : " req-btn-quiet"}`}
              onClick={() => {
                setStatusFilter(code);
                setPage(1);
              }}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {error && <p className="req-error" role="alert">{error}</p>}

      {loading && !data ? (
        <div className="dash-loading">
          <span className="dash-spinner" />
          <span>Loading residents…</span>
        </div>
      ) : data && data.items.length === 0 ? (
        <div className="dash-card"><p>No residents match your search.</p></div>
      ) : (
        data && (
          <>
            <div className="dash-card req-table-wrap">
              <table className="req-table rm-table">
                <thead>
                  <tr>
                    <th>Resident</th>
                    <th>Username</th>
                    <th>Email</th>
                    <th>Phone</th>
                    <th>Status</th>
                    <th>Registered</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  {data.items.map((r) => (
                    <tr key={r.id}>
                      <td>
                        <div className="rm-name-cell">
                          <span className="rm-avatar-sm">{initialsOf(r.fullName)}</span>
                          <span>{r.fullName}</span>
                        </div>
                      </td>
                      <td>{r.username}</td>
                      <td>{r.email}</td>
                      <td>{r.phone}</td>
                      <td>
                        <span className={`rm-badge ${r.active ? "rm-badge-active" : "rm-badge-inactive"}`}>
                          {r.active ? "Active" : "Inactive"}
                        </span>
                      </td>
                      <td>{formatDate(r.createdAt)}</td>
                      <td>
                        <button type="button" className="req-link" onClick={() => openResident(r)}>
                          View
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            <div className="rm-pagination">
              <button
                type="button"
                className="req-btn req-btn-quiet"
                disabled={data.page <= 1}
                onClick={() => setPage((p) => Math.max(1, p - 1))}
              >
                ‹ Previous
              </button>
              <span className="rm-page-info">
                Page {data.page} of {Math.max(data.totalPages, 1)} · {data.total} resident
                {data.total === 1 ? "" : "s"}
              </span>
              <button
                type="button"
                className="req-btn req-btn-quiet"
                disabled={data.page >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Next ›
              </button>
            </div>
          </>
        )
      )}

      {selected && (
        <div className="rm-overlay" onClick={closePanel}>
          <div className="rm-panel" onClick={(e) => e.stopPropagation()}>
            <div className="rm-panel-head">
              <h2>Resident Details</h2>
              <button type="button" className="rm-close" onClick={closePanel} aria-label="Close">
                <Icon name="close" size={20} />
              </button>
            </div>

            {editBanner.text && (
              <div className={editBanner.type === "success" ? "alert-success" : "alert-error"}>
                <Icon
                  name={editBanner.type === "success" ? "success" : "warning"}
                  size={16}
                  className="alert-icon"
                />
                <span>{editBanner.text}</span>
              </div>
            )}

            {detailLoading && !selected.username ? (
              <div className="dash-loading"><span className="dash-spinner" /><span>Loading…</span></div>
            ) : (
              <>
                <div className="rm-profile">
                  <div className="rm-profile-photo">
                    {photoUrl ? (
                      <img src={photoUrl} alt="" />
                    ) : (
                      initialsOf(selected.fullName || `${selected.firstName} ${selected.lastName}`)
                    )}
                  </div>
                  <div>
                    <strong className="rm-profile-name">
                      {selected.fullName || `${selected.firstName} ${selected.lastName}`}
                    </strong>
                    <span className={`rm-badge ${selected.active ? "rm-badge-active" : "rm-badge-inactive"}`}>
                      {selected.active ? "Active" : "Inactive"}
                    </span>
                    <p className="rm-profile-sub">@{selected.username}</p>
                  </div>
                </div>

                {!editing ? (
                  <>
                    <dl className="req-details rm-details">
                      <dt>Email</dt><dd>{selected.email}</dd>
                      <dt>Phone</dt><dd>{selected.phone}</dd>
                      <dt>Date of birth</dt><dd>{selected.dob || "—"}</dd>
                      <dt>Civil status</dt><dd>{selected.civilStatus || "—"}</dd>
                      <dt>Address</dt>
                      <dd>
                        {[selected.street, selected.purok, selected.barangay, selected.city, selected.province, selected.postalCode]
                          .filter(Boolean)
                          .join(", ") || "—"}
                      </dd>
                      <dt>Registered</dt><dd>{formatDate(selected.createdAt)}</dd>
                    </dl>

                    <h3 className="rm-section-title">Document Request History</h3>
                    {selected.requests && selected.requests.length > 0 ? (
                      <div className="req-table-wrap">
                        <table className="req-table">
                          <thead>
                            <tr><th>Reference</th><th>Certificate</th><th>Fee</th><th>Status</th><th>Submitted</th></tr>
                          </thead>
                          <tbody>
                            {selected.requests.map((r) => (
                              <tr key={r.id}>
                                <td>{r.referenceNo}</td>
                                <td>{r.type}</td>
                                <td>{formatFee(r.fee)}</td>
                                <td>{r.status}</td>
                                <td>{formatDate(r.createdAt)}</td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      </div>
                    ) : (
                      <p className="rm-empty">This resident has no document requests yet.</p>
                    )}

                    <div className="rm-panel-actions">
                      <button type="button" className="btn-ghost" onClick={startEditing}>
                        <Icon name="edit" size={15} />
                        <span>Edit Details</span>
                      </button>
                      <button
                        type="button"
                        className={selected.active ? "btn-ghost btn-ghost-danger" : "btn-primary"}
                        onClick={toggleActive}
                        disabled={actionBusy}
                      >
                        <Icon name={selected.active ? "close" : "user-check"} size={15} />
                        <span>{selected.active ? "Deactivate Account" : "Activate Account"}</span>
                      </button>
                    </div>
                  </>
                ) : (
                  <form className="rm-edit-form" onSubmit={saveEdit} noValidate>
                    <div className="rm-field-grid">
                      <label className="rm-field">
                        First Name
                        <input type="text" {...editField("firstName")} />
                        {editErrors.firstName && <span className="err-msg">{editErrors.firstName}</span>}
                      </label>
                      <label className="rm-field">
                        Middle Name
                        <input type="text" {...editField("middleName")} />
                      </label>
                      <label className="rm-field">
                        Last Name
                        <input type="text" {...editField("lastName")} />
                        {editErrors.lastName && <span className="err-msg">{editErrors.lastName}</span>}
                      </label>
                      <label className="rm-field">
                        Username
                        <input type="text" {...editField("username")} />
                        {editErrors.username && <span className="err-msg">{editErrors.username}</span>}
                      </label>
                      <label className="rm-field">
                        Email
                        <input type="email" {...editField("email")} />
                        {editErrors.email && <span className="err-msg">{editErrors.email}</span>}
                      </label>
                      <label className="rm-field">
                        Phone
                        <input type="tel" {...editField("phone")} />
                        {editErrors.phone && <span className="err-msg">{editErrors.phone}</span>}
                      </label>
                      <label className="rm-field">
                        Date of Birth
                        <input type="date" {...editField("dob")} />
                        {editErrors.dob && <span className="err-msg">{editErrors.dob}</span>}
                      </label>
                      <label className="rm-field">
                        Civil Status
                        <select {...editField("civilStatus")}>
                          {CIVIL_STATUSES.map((s) => (
                            <option key={s} value={s}>{s}</option>
                          ))}
                        </select>
                      </label>
                      <label className="rm-field rm-span-2">
                        Street / House No.
                        <input type="text" {...editField("street")} />
                        {editErrors.street && <span className="err-msg">{editErrors.street}</span>}
                      </label>
                      <label className="rm-field">
                        Purok
                        <input type="text" {...editField("purok")} />
                        {editErrors.purok && <span className="err-msg">{editErrors.purok}</span>}
                      </label>
                      <label className="rm-field">
                        Barangay
                        <input type="text" {...editField("barangay")} />
                        {editErrors.barangay && <span className="err-msg">{editErrors.barangay}</span>}
                      </label>
                      <label className="rm-field">
                        City / Municipality
                        <input type="text" {...editField("city")} />
                        {editErrors.city && <span className="err-msg">{editErrors.city}</span>}
                      </label>
                      <label className="rm-field">
                        Province
                        <input type="text" {...editField("province")} />
                        {editErrors.province && <span className="err-msg">{editErrors.province}</span>}
                      </label>
                      <label className="rm-field">
                        Postal Code
                        <input type="text" {...editField("postalCode")} />
                        {editErrors.postalCode && <span className="err-msg">{editErrors.postalCode}</span>}
                      </label>
                    </div>

                    <div className="rm-panel-actions">
                      <button type="button" className="btn-ghost" onClick={() => setEditing(false)} disabled={saving}>
                        Cancel
                      </button>
                      <button type="submit" className="btn-primary" disabled={saving}>
                        {saving ? (
                          <span className="btn-content-loading">
                            <span className="btn-loading-spinner" />
                            Saving…
                          </span>
                        ) : (
                          "Save Changes"
                        )}
                      </button>
                    </div>
                  </form>
                )}
              </>
            )}
          </div>
        </div>
      )}
    </WorkspaceShell>
  );
}
