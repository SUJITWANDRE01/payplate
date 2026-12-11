import { createSlice } from "@reduxjs/toolkit";

function loadStoredAuth() {
  try {
    const rawUser = localStorage.getItem("user");
    const token = localStorage.getItem("token");
    return {
      user: rawUser ? JSON.parse(rawUser) : null,
      token: token || null
    };
  } catch {
    return { user: null, token: null };
  }
}

const initialState = loadStoredAuth();

const userSlice = createSlice({
  name: "user",
  initialState,
  reducers: {
    setCredentials: (state, action) => {
      const { user, token } = action.payload || {};
      state.user = user || null;
      state.token = token || null;
      if (user) {
        localStorage.setItem("user", JSON.stringify(user));
      } else {
        localStorage.removeItem("user");
      }
      if (token) {
        localStorage.setItem("token", token);
      } else {
        localStorage.removeItem("token");
      }
    },
    setUser: (state, action) => {
      const payload = action.payload;
      if (payload && payload.user && payload.token) {
        state.user = payload.user;
        state.token = payload.token;
        localStorage.setItem("user", JSON.stringify(payload.user));
        localStorage.setItem("token", payload.token);
      } else {
        state.user = payload || null;
        if (payload) {
          localStorage.setItem("user", JSON.stringify(payload));
        } else {
          localStorage.removeItem("user");
        }
      }
    },
    logout: (state) => {
      state.user = null;
      state.token = null;
      localStorage.removeItem("user");
      localStorage.removeItem("token");
    }
  }
});

export const { setCredentials, setUser, logout } = userSlice.actions;
export default userSlice.reducer;
