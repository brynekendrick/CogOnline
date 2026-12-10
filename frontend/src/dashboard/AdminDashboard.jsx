import { useEffect, useState } from "react";
import Icon from "../components/UI/Icons";
import WorkspaceShell from "../shared/WorkspaceShell";
import { adminAPI, getSession, clearSession, updateSessionUser, profileAPI, navigate } from "../lib/api";
import "./ResidentDashboard.css";
import "./AdminDashboard.css";

const STAT_CARDS = [
  { key: "totalResidents", label: "Total Residents", icon: "users", tone: "green" },
  { key: "totalRequests", label: "Total Requests", icon: "file-text", tone: "blue" },
  { key: "pendingRequests", label: "Pending", icon: "inbox", tone: "amber" },
  { key: "underReviewRequests", label: "Under Review", icon: "search", tone: "violet" },
  { key: "approvedRequests", label: "Approved", icon: "check", tone: "green" },
  { key: "readyForPickupRequests", label: "Ready for Pickup", icon: "user-check", tone: "teal" },
  { key: "rejectedRequests", label: "Rejected", icon: "close", tone: "red" },
  { key: "unpaidRequests", label: "Unpaid", icon: "wallet", tone: "amber" },
];

export default function AdminDashboard() {
  const session = getSession() || {};
  const [profile, setProfile] = useState(null);
  const [stats, setStats] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const [profileRes, statsRes] = await Promise.all([
          profileAPI.getProfile(),
          adminAPI.stats(),
        ]);
        if (!active) return;
        setProfile(profileRes.data);
        updateSessionUser(profileRes.data);
        setStats(statsRes.data);
      } catch (err) {
        if (!active) return;
        if (err.response?.status === 401) {
          clearSession();
          navigate("/login");
          return;
        }
        setError("We couldn't load the dashboard statistics right now. Please refresh the page.");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const firstName = profile?.firstName || session.firstName || "";

  return (
    <WorkspaceShell>
      {loading ? (
        <div className="dash-loading">
          <span className="dash-spinner" />
          <span>Loading dashboard…</span>
        </div>
      ) : (
        <>
          <section className="dash-hero">
            <div className="dash-hero-main">
              <div className="dash-hero-copy">
                <p className="dash-eyebrow">Administrator Dashboard</p>
                <h1>Welcome, {firstName || "Admin"}</h1>
                <p>
                  Live barangay figures from the database. Review resident accounts and process document
                  requests from the sidebar.
                </p>
              </div>
            </div>

            <div className="dash-hero-side">
              {stats && (
                <div className="dash-hero-highlight">
                  <span className="dash-hero-highlight-value">
                    {stats.pendingRequests ?? 0}
                  </span>
                  <span className="dash-hero-highlight-label">Awaiting review</span>
                </div>
              )}
              <button
                type="button"
                className="dash-hero-cta"
                onClick={() => navigate("/admin/requests")}
              >
                Review requests
                <Icon name="arrow-right" size={16} />
              </button>
            </div>
          </section>

          {error && (
            <div className="alert-error">
              <Icon name="warning" size={16} className="alert-icon" />
              <span>{error}</span>
            </div>
          )}

          {stats && (
            <>
              <div className="admin-stat-grid">
                {STAT_CARDS.map((card) => (
                  <div key={card.key} className={`admin-stat admin-stat-${card.tone}`}>
                    <span className="admin-stat-icon">
                      <Icon name={card.icon} size={20} />
                    </span>
                    <span className="admin-stat-value">{stats[card.key] ?? 0}</span>
                    <span className="admin-stat-label">{card.label}</span>
                  </div>
                ))}
              </div>

              <div className="dash-grid">
                <section className="dash-card">
                  <div className="dash-card-head">
                    <span className="dash-card-icon">
                      <Icon name="file-text" size={18} />
                    </span>
                    <h2>Document Requests</h2>
                  </div>
                  <p className="admin-card-text">
                    {stats.pendingRequests} awaiting review · {stats.underReviewRequests} under review
                    · {stats.readyForPickupRequests} ready for pickup.
                  </p>
                  <button
                    type="button"
                    className="btn-primary admin-card-btn"
                    onClick={() => navigate("/admin/requests")}
                  >
                    Open Request Queue
                  </button>
                </section>

                <section className="dash-card">
                  <div className="dash-card-head">
                    <span className="dash-card-icon">
                      <Icon name="users" size={18} />
                    </span>
                    <h2>Resident Accounts</h2>
                  </div>
                  <p className="admin-card-text">
                    {stats.totalResidents} residents registered · {stats.activeResidents} active
                    accounts.
                  </p>
                  <button
                    type="button"
                    className="btn-primary admin-card-btn"
                    onClick={() => navigate("/admin/residents")}
                  >
                    Manage Residents
                  </button>
                </section>
              </div>
            </>
          )}
        </>
      )}
    </WorkspaceShell>
  );
}
