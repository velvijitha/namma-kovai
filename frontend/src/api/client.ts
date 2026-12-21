import axios, { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from "axios";
import type { AuthResponse } from "./types";

/**
 * The access token lives only in this variable, never in localStorage: a script injected
 * into the page could read localStorage, but not this. After a reload it is gone, and the
 * HttpOnly refresh cookie quietly gets a new one (see refreshSession).
 */
let accessToken: string | null = null;
let sessionEnded: () => void = () => {};

export const api = axios.create({ baseURL: "/api/v1" });

export function setAccessToken(token: string | null) {
  accessToken = token;
}

/** Called when the backend no longer accepts us, e.g. after a password change on another device. */
export function onSessionEnded(callback: () => void) {
  sessionEnded = callback;
}

api.interceptors.request.use((config) => {
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`;
  }
  return config;
});

let refreshing: Promise<AuthResponse | null> | null = null;

/**
 * Swaps the refresh cookie for a new access token. When several requests fail at the same
 * moment, they all wait for ONE refresh. The server would answer a quick repeat with the
 * same cookie, but one request is enough, and it keeps the server rule a safety net only.
 */
export function refreshSession(): Promise<AuthResponse | null> {
  refreshing ??= axios
    .post<AuthResponse>("/api/v1/auth/refresh")
    .then((response) => {
      setAccessToken(response.data.accessToken);
      return response.data;
    })
    .catch(() => {
      setAccessToken(null);
      return null;
    })
    .finally(() => {
      refreshing = null;
    });
  return refreshing;
}

interface RetriedConfig extends InternalAxiosRequestConfig {
  retried?: boolean;
}

/** An access token lasts 15 minutes. When one expires, get a new one and try once more. */
api.interceptors.response.use(undefined, async (error: AxiosError) => {
  const config = error.config as RetriedConfig | undefined;
  const expired = error.response?.status === 401 && accessToken !== null;
  if (!config || !expired || config.retried || config.url?.startsWith("/auth/")) {
    throw error;
  }
  config.retried = true;
  const session = await refreshSession();
  if (!session) {
    sessionEnded();
    throw error;
  }
  return api(config) as Promise<AxiosResponse>;
});

export interface FieldProblem {
  field: string;
  message: string;
}

/** The error format of our backend (RFC 9457 Problem Details), made easy to show. */
export interface Problem {
  status: number;
  message: string;
  fields: Record<string, string>;
}

/** Java's built-in validation messages, in the words people use. */
function plainWords(message: string): string {
  if (message === "must not be null" || message === "must not be blank") {
    return "is needed";
  }
  const size = /^size must be between (\d+) and (\d+)$/.exec(message);
  return size ? `must be ${size[1]} to ${size[2]} characters long` : message;
}

export function toProblem(error: unknown): Problem {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status ?? 0;
    const body = error.response?.data as { detail?: string; errors?: FieldProblem[] } | undefined;
    const fields: Record<string, string> = {};
    for (const problem of body?.errors ?? []) {
      fields[problem.field] ??= plainWords(problem.message);
    }
    if (status === 0) {
      return { status, fields, message: "Cannot reach namma kovai. Check your internet connection." };
    }
    if (status === 413) {
      return { status, fields, message: "This file is too large." };
    }
    return { status, fields, message: body?.detail ?? "Something went wrong. Please try again." };
  }
  return { status: 0, fields: {}, message: "Something went wrong. Please try again." };
}
