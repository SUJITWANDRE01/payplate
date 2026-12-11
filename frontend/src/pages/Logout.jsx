import { useNavigate } from "react-router-dom";
import { useDispatch } from "react-redux";
import api from "../api";
import { logout as logoutAction } from "../store/userSlice";
import toastr from "../Services/toastrService";

function useLogout() {
  const navigate = useNavigate();
  const dispatch = useDispatch();

  const logout = async () => {
    try {
      const res = await api.post("/api/user/logout");
      const message =
        typeof res.data === "string"
          ? res.data
          : res.data?.message || "Logged out successfully";
      toastr.success(message);
    } catch (err) {
      console.error(err);
    } finally {
      dispatch(logoutAction());
      sessionStorage.clear();
      navigate("/login");
    }
  };

  return logout;
}

export default useLogout;
