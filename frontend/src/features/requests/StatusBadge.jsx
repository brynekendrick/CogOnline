import "./Requests.css";

export default function StatusBadge({ code, label }) {
  return <span className={`req-badge req-badge-${code}`}>{label}</span>;
}
