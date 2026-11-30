import DashboardTopbar from "../../dashboard/DashboardTopbar";
import { getSession, navigate } from "../../lib/api";
import "../../dashboard/ResidentDashboard.css";
import "./Requests.css";

/** Same top bar and page shell as the dashboards, so the new pages feel like part of the app. */
export default function RequestsShell({ title, backTo, backLabel, children }) {
  const session = getSession() || {};
  const role = (session.role || "RESIDENT").toUpperCase();
  const home = role === "ADMIN" ? "/admin" : "/dashboard";
  const name = `${session.firstName || ""} ${session.lastName || ""}`.trim() || (role === "ADMIN" ? "Administrator" : "Resident");
  const initials = `${(session.firstName || "?").charAt(0)}${(session.lastName || "").charAt(0)}`.toUpperCase();

  return (
    <div className="dash-page">
      <DashboardTopbar
        name={name}
        role={role}
        initials={initials}
        onHome={() => navigate(home)}
        onLogout={() => {
          sessionStorage.setItem("pre_logout_path", home);
          navigate("/logout");
        }}
      />
      <main className="dash-main req-main">
        <button type="button" className="req-link" onClick={() => navigate(backTo || home)}>
          ‹ {backLabel || "Back to dashboard"}
        </button>
        <h1 className="req-title">{title}</h1>
        {children}
      </main>
    </div>
  );
}
