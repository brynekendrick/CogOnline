import { useEffect, useState } from "react";
import Icon from "../components/UI/Icons";
import { getSession, navigate } from "../lib/api";
import ChatWidget from "./ChatWidget";
import "./WorkspaceShell.css";

const RESIDENT_NAV = [
  { path: "/dashboard", label: "Dashboard", icon: "grid" },
  { path: "/requests/new", label: "Request a Document", icon: "file-text" },
  { path: "/requests", label: "My Requests", icon: "inbox" },
  { path: "/edit-profile", label: "My Profile", icon: "user" },
  { path: "/change-password", label: "Change Password", icon: "lock" },
];

const ADMIN_NAV = [
  { path: "/admin", label: "Dashboard", icon: "grid" },
  { path: "/admin/requests", label: "Document Requests", icon: "file-text" },
  { path: "/admin/residents", label: "Resident Management", icon: "users" },
  { path: "/admin/fees", label: "Certificate Fees", icon: "wallet" },
  { path: "/edit-profile", label: "My Profile", icon: "user" },
  { path: "/change-password", label: "Change Password", icon: "lock" },
];

function initialsOf(first = "?", last = "") {
  return `${first.charAt(0)}${last.charAt(0)}`.toUpperCase();
}

/**
 * Green sidebar workspace used by every authenticated page so the app keeps one
 * consistent shell. Collapses into an off-canvas drawer below 900px.
 */
export default function WorkspaceShell({ title, subtitle, backTo, backLabel, children }) {
  const session = getSession() || {};
  const role = (session.role || "RESIDENT").toUpperCase();
  const isAdmin = role === "ADMIN";
  const items = isAdmin ? ADMIN_NAV : RESIDENT_NAV;
  const home = isAdmin ? "/admin" : "/dashboard";
  const [open, setOpen] = useState(false);
  const [path, setPath] = useState(window.location.pathname);

  useEffect(() => {
    const update = () => {
      setPath(window.location.pathname);
      setOpen(false);
    };
    window.addEventListener("pushstate", update);
    window.addEventListener("popstate", update);
    return () => {
      window.removeEventListener("pushstate", update);
      window.removeEventListener("popstate", update);
    };
  }, []);

  const name =
    `${session.firstName || ""} ${session.lastName || ""}`.trim() ||
    (isAdmin ? "Administrator" : "Resident");

  const go = (target) => {
    setOpen(false);
    navigate(target);
  };

  const signOut = () => {
    sessionStorage.setItem("pre_logout_path", home);
    navigate("/logout");
  };

  const isActive = (item) => {
    if (item.path === "/requests") return path === "/requests" || /^\/requests\/\d+$/.test(path);
    if (item.path === "/admin/requests") {
      return path === "/admin/requests" || /^\/requests\/\d+$/.test(path);
    }
    return path === item.path;
  };

  return (
    <div className="ws">
      {open && <div className="ws-scrim" onClick={() => setOpen(false)} />}

      <aside className={`ws-sidebar${open ? " ws-sidebar-open" : ""}`}>
        <div className="ws-brand" onClick={() => go(home)} role="button" tabIndex={0}>
          <span className="ws-brand-logo">
            <Icon name="home" size={18} />
          </span>
          <span className="ws-brand-text">
            Cog<strong>Online</strong>
          </span>
          <button
            type="button"
            className="ws-close"
            aria-label="Close menu"
            onClick={(e) => {
              e.stopPropagation();
              setOpen(false);
            }}
          >
            <Icon name="close" size={18} />
          </button>
        </div>

        <nav className="ws-nav">
          {items.map((item) => (
            <button
              key={item.path}
              type="button"
              className={`ws-nav-item${isActive(item) ? " ws-nav-active" : ""}`}
              onClick={() => go(item.path)}
            >
              <Icon name={item.icon} size={18} />
              <span>{item.label}</span>
            </button>
          ))}
        </nav>

        <div className="ws-user">
          <div className="ws-avatar">{initialsOf(session.firstName, session.lastName)}</div>
          <div className="ws-user-meta">
            <strong>{name}</strong>
            <span>{isAdmin ? "Administrator" : "Resident"}</span>
          </div>
          <button type="button" className="ws-signout" onClick={signOut} aria-label="Sign out">
            <Icon name="logout" size={16} />
          </button>
        </div>
      </aside>

      <div className="ws-main">
        <header className="ws-topbar">
          <button
            type="button"
            className="ws-menu-btn"
            aria-label="Open menu"
            onClick={() => setOpen(true)}
          >
            <Icon name="menu" size={20} />
          </button>
          <div className="ws-topbar-text">
            <span className="ws-topbar-title">{title || (isAdmin ? "Administrator" : "Resident")}</span>
            <span className="ws-topbar-user">{name}</span>
          </div>
        </header>

        <main className="ws-content">
          {backTo && (
            <button type="button" className="ws-back" onClick={() => go(backTo)}>
              ‹ {backLabel || "Back"}
            </button>
          )}
          {title && <h1 className="ws-page-title">{title}</h1>}
          {subtitle && <p className="ws-page-subtitle">{subtitle}</p>}
          {children}
        </main>
      </div>

      <ChatWidget />
    </div>
  );
}
