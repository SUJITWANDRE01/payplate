import { useEffect, useState } from "react";
import { useSelector } from "react-redux";
import { useNavigate } from "react-router-dom";
import api from "../api";

function UserProfile() {
  const userId = useSelector((state) => state.user.user?.userid);

  const [user, setUser] = useState(null);
  const [error, setError] = useState("");
  const navigate = useNavigate();

  useEffect(() => {
    if (!userId) {
      setError("Please login to view your profile.");
      return;
    }

    let cancelled = false;
    const getUserProfile = async () => {
      try {
        const res = await api.get(`/api/user/currentuserprofile/${userId}`);
        if (!cancelled) {
          setUser(res.data);
        }
      } catch (err) {
        console.error(err);
        if (!cancelled) {
          setError("Failed to load profile.");
        }
      }
    };

    getUserProfile();
    return () => {
      cancelled = true;
    };
  }, [userId]);

  if (error) {
    return (
      <div className="container mt-4">
        <div className="alert alert-warning text-center">{error}</div>
      </div>
    );
  }

  if (!user) {
    return <p className="text-center mt-4">Loading profile...</p>;
  }

  return (
    <div className="container mt-4">
      <div
        className="card p-4 shadow-sm"
        style={{ maxWidth: "400px", margin: "auto", borderRadius: "14px" }}
      >
        <div className="text-center mb-3">
          <img
            src="https://cdn-icons-png.flaticon.com/512/149/149071.png"
            alt="profile"
            width="80"
            height="80"
            className="rounded-circle"
          />
          <h5 className="mt-2 fw-bold">{user.username}</h5>
          <small className="text-muted">{user.role?.rolename}</small>
        </div>

        <div className="mb-2">
          <strong>Mobile:</strong> {user.mobileno}
        </div>
        <div className="mb-2">
          <strong>Address:</strong> {user.address}
        </div>
        <div className="mb-2">
          <strong>Security Question:</strong> {user.question?.question}
        </div>
        <div className="text-center mt-3">
          <button
            className="btn btn-outline-dark w-100"
            onClick={() => navigate("/forgetpassword")}
          >
            🔒 Change Password
          </button>
        </div>
      </div>
    </div>
  );
}

export default UserProfile;
