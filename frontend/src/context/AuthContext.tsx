import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import { authApi } from "../api/endpoints";
import { getStoredSession, setStoredSession } from "../api/client";
import type { AuthResponse, UserProfile } from "../types/api";

interface AuthContextValue {
  user: UserProfile | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (name: string, email: string, upiId: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshUser = useCallback(async () => {
    const session = getStoredSession();
    if (!session?.accessToken) {
      setUser(null);
      setLoading(false);
      return;
    }
    try {
      const profile = await authApi.me();
      setUser(profile);
    } catch {
      setStoredSession(null);
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void refreshUser();
  }, [refreshUser]);

  const persistAuth = (res: AuthResponse) => {
    setStoredSession({ accessToken: res.accessToken, refreshToken: res.refreshToken });
    setUser(res.user);
  };

  const login = async (email: string, password: string) => {
    const res = await authApi.login({ email, password });
    persistAuth(res);
  };

  const register = async (name: string, email: string, upiId: string, password: string) => {
    const res = await authApi.register({ name, email, upiId, password });
    persistAuth(res);
  };

  const logout = async () => {
    const session = getStoredSession();
    try {
      if (session?.accessToken) {
        await authApi.logout(session.refreshToken);
      }
    } catch {
      // ignore network error during logout
    } finally {
      setStoredSession(null);
      setUser(null);
    }
  };

  return (
    <AuthContext.Provider value={{ user, loading, login, register, logout, refreshUser }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
}
