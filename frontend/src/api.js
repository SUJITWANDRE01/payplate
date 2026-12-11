import axios from "axios";
import store from "./store/store";
import { logout } from "./store/userSlice";

export const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || "http://localhost:8080";

const api = axios.create({
  baseURL: API_BASE_URL
});

api.interceptors.request.use((config) => {
  const token = store.getState().user?.token || localStorage.getItem("token");
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const url = error.config?.url || "";
    const isAuthAttempt =
      url.includes("/api/user/login") ||
      url.includes("/api/user/register") ||
      url.includes("/api/user/verify") ||
      url.includes("/api/user/update");

    if (status === 401 && !isAuthAttempt) {
      store.dispatch(logout());
      const publicPaths = ["/", "/login", "/register", "/forgetpassword"];
      if (!publicPaths.includes(window.location.pathname)) {
        window.location.assign("/login");
      }
    }
    return Promise.reject(error);
  }
);

export default api;
