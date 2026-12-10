import WorkspaceShell from "../../shared/WorkspaceShell";

/** Wraps certificate-request pages in the shared green sidebar workspace shell. */
export default function RequestsShell({ title, backTo, backLabel, children }) {
  return (
    <WorkspaceShell title={title} backTo={backTo} backLabel={backLabel}>
      {children}
    </WorkspaceShell>
  );
}
