import { useNavigate } from "react-router-dom";
import { useDispatch, useSelector } from "react-redux";
import { logout as logoutAction } from "../../../store/userSlice";

function Header() {
  const navigate = useNavigate();
  const dispatch = useDispatch();
  const user = useSelector((state) => state.user.user);

  const logout = () => {
    dispatch(logoutAction());
    navigate("/login");
  };

  return (
    <nav className="navbar navbar-dark bg-dark px-4 d-flex align-items-center">
      {/* LEFT SIDE (Brand) */}
      <span className="navbar-brand fw-bold">
        🍽️ PayPlate
        {user && (
          <span className="ms-2 text-warning"> | Hi, {user.username}</span>
        )}
      </span>

      {/* RIGHT SIDE (Buttons) */}
      <div className="ms-auto d-flex gap-2">
        <button
          onClick={() => navigate("/user/viewmenu")}
          className="btn btn-sm btn-outline-light"
        >
          View Menu
        </button>

        <button
          onClick={() => navigate("/user/vieworder")}
          className="btn btn-sm btn-outline-light"
        >
          View Orders
        </button>

        <button
          onClick={logout}
          className="btn btn-sm btn-outline-light"
        >
          Logout
        </button>
      </div>
    </nav>
  );
}

export default Header;
