import { Navigate } from "react-router-dom";
import { useSelector } from "react-redux";

const ROLE_HOME = {
  Admin: "/admin",
  User: "/user",
  Waiter: "/waiter",
  Cook: "/cook"
};

function ProtectedRoute({ children, role, allowedRoles }) {
  const { user, token } = useSelector((state) => state.user);

  if (!user || !token) {
    return <Navigate to="/login" replace />;
  }

  const userRole = user.role?.rolename;
  const requiredRoles = allowedRoles || (role ? [role] : null);

  if (requiredRoles && !requiredRoles.includes(userRole)) {
    return <Navigate to={ROLE_HOME[userRole] || "/login"} replace />;
  }

  return children;
}

export default ProtectedRoute;
