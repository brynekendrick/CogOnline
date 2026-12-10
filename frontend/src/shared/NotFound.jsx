import Icon from "../components/UI/Icons";
import Layout from "./Layout";
import { getSession, navigate } from "../lib/api";
import "./NotFound.css";

export default function NotFound() {
  const session = getSession();
  const role = session?.role ? session.role.toUpperCase() : null;
  const home = role === "ADMIN" ? "/admin" : role ? "/dashboard" : "/login";
  const homeLabel = role ? "Back to dashboard" : "Back to sign in";

  return (
    <Layout>
      <div className="nf-page">
        <div className="nf-card">
          <span className="nf-badge">
            <Icon name="warning" size={22} />
          </span>
          <p className="nf-code">404</p>
          <h1 className="nf-title">Page not found</h1>
          <p className="nf-text">
            The page you're looking for doesn't exist or may have been moved. Check the address or
            head back to a known page.
          </p>
          <button type="button" className="btn-primary nf-btn" onClick={() => navigate(home)}>
            {homeLabel}
          </button>
        </div>
      </div>
    </Layout>
  );
}
