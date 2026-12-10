import { useState, useEffect } from "react";
import Register from "./features/auth/Register";
import RegisterSuccess from "./features/auth/RegisterSuccess";
import Login from "./features/auth/Login";
import Logout from "./features/auth/Logout";
import ForgotPassword from "./features/auth/ForgotPassword";
import ResetPassword from "./features/auth/ResetPassword";
import ChangePassword from "./features/auth/ChangePassword";
import NotFound from "./shared/NotFound";
import ResidentDashboard from "./dashboard/ResidentDashboard";
import EditProfile from "./dashboard/EditProfile";
import AdminDashboard from "./dashboard/AdminDashboard";
import MyRequests from "./features/requests/MyRequests";
import RequestForm from "./features/requests/RequestForm";
import RequestDetail from "./features/requests/RequestDetail";
import StaffQueue from "./features/requests/StaffQueue";
import FeeSettings from "./features/requests/FeeSettings";
import ResidentManagement from "./features/admin/ResidentManagement";

function getSession() {
  try {
    return JSON.parse(sessionStorage.getItem("serviline_session"));
  } catch {
    return null;
  }
}

function resolve(path, role) {
  const home = role === "ADMIN" ? "/admin" : "/dashboard";

  if (path === "/register") return role ? { redirect: home } : { element: <Register /> };
  if (path === "/register-success") return role ? { redirect: home } : { element: <RegisterSuccess /> };
  if (path === "/login") return role ? { redirect: home } : { element: <Login /> };
  if (path === "/forgot-password") return role ? { redirect: home } : { element: <ForgotPassword /> };
  if (path === "/reset-password") return role ? { redirect: home } : { element: <ResetPassword /> };

  if (path === "/dashboard") {
    if (!role) return { redirect: "/login" };
    if (role === "ADMIN") return { redirect: "/admin" };
    return { element: <ResidentDashboard /> };
  }

  if (path === "/admin") {
    if (!role) return { redirect: "/login" };
    if (role !== "ADMIN") return { redirect: "/dashboard" };
    return { element: <AdminDashboard /> };
  }

  if (path === "/edit-profile") {
    if (!role) return { redirect: "/login" };
    return { element: <EditProfile /> };
  }

  if (path === "/change-password") {
    if (!role) return { redirect: "/login" };
    return { element: <ChangePassword /> };
  }

  // Certificate requests (Increment 3)
  if (path === "/requests") {
    if (!role) return { redirect: "/login" };
    if (role === "ADMIN") return { redirect: "/admin/requests" };
    return { element: <MyRequests /> };
  }

  if (path === "/requests/new") {
    if (!role) return { redirect: "/login" };
    if (role === "ADMIN") return { redirect: "/admin/requests" };
    return { element: <RequestForm /> };
  }

  if (/^\/requests\/\d+$/.test(path)) {
    if (!role) return { redirect: "/login" };
    return { element: <RequestDetail key={path} /> };
  }

  if (path === "/admin/requests") {
    if (!role) return { redirect: "/login" };
    if (role !== "ADMIN") return { redirect: "/dashboard" };
    return { element: <StaffQueue /> };
  }

  if (path === "/admin/residents") {
    if (!role) return { redirect: "/login" };
    if (role !== "ADMIN") return { redirect: "/dashboard" };
    return { element: <ResidentManagement /> };
  }

  if (path === "/admin/fees") {
    if (!role) return { redirect: "/login" };
    if (role !== "ADMIN") return { redirect: "/dashboard" };
    return { element: <FeeSettings /> };
  }

  if (path === "/logout") return role ? { element: <Logout /> } : { redirect: "/login" };

  return { element: <NotFound /> };
}

export default function App() {
  const [path, setPath] = useState(window.location.pathname);

  useEffect(() => {
    const update = () => setPath(window.location.pathname);
    window.addEventListener("popstate", update);
    window.addEventListener("pushstate", update);
    return () => {
      window.removeEventListener("popstate", update);
      window.removeEventListener("pushstate", update);
    };
  }, []);

  const session = getSession();
  const role = session?.role ? session.role.toUpperCase() : null;
  const target = resolve(path, role);

  useEffect(() => {
    if (target.redirect) {
      window.history.replaceState(null, "", target.redirect);
      setPath(target.redirect);
    }
  }, [path, target.redirect]);

  if (target.redirect) return null;
  return target.element;
}
