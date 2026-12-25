import { useQueryClient } from "@tanstack/react-query";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { onSessionEnded, refreshSession, setAccessToken } from "../api/client";
import * as endpoints from "../api/endpoints";
import type { AuthResponse, User } from "../api/types";

interface Auth {
  /** null = not logged in. */
  user: User | null;
  /** True until we know whether the refresh cookie still logs us in. */
  checking: boolean;
  login(email: string, password: string): Promise<void>;
  register(email: string, password: string, displayName: string): Promise<void>;
  /** Fails when the backend cannot be reached: then the login cookie is still there, and we must not pretend otherwise. */
  logout(): Promise<void>;
  /** After the backend sends a new token, e.g. when the password changed. */
  accept(response: AuthResponse): void;
  replaceUser(user: User): void;
}

const AuthContext = createContext<Auth | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(true);
  const queryClient = useQueryClient();

  const accept = useCallback((response: AuthResponse) => {
    setAccessToken(response.accessToken);
    setUser(response.user);
  }, []);

  const forget = useCallback(() => {
    setAccessToken(null);
    setUser(null);
    // Nothing of the old account may stay on screen.
    queryClient.removeQueries({ queryKey: ["me"] });
  }, [queryClient]);

  // On every page load: are we still logged in from last time?
  useEffect(() => {
    onSessionEnded(forget);
    let active = true;
    void refreshSession().then((session) => {
      if (active) {
        if (session) {
          setUser(session.user);
        }
        setChecking(false);
      }
    });
    return () => {
      active = false;
    };
  }, [forget]);

  const value = useMemo<Auth>(
    () => ({
      user,
      checking,
      accept,
      replaceUser: setUser,
      async login(email, password) {
        accept(await endpoints.login(email, password));
      },
      async register(email, password, displayName) {
        accept(await endpoints.register(email, password, displayName));
      },
      async logout() {
        await endpoints.logout();
        forget();
      },
    }),
    [user, checking, accept, forget],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (!auth) {
    throw new Error("useAuth must be used inside <AuthProvider>");
  }
  return auth;
}
