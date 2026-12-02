import type { AuthResponse } from "../types/api";

const STORAGE_KEY = "splitgraph_v2_auth";

export interface StoredSession {
  accessToken: string;
  refreshToken: string;
}

export class ApiError extends Error {
  public readonly status: number;
  public readonly code: string;
  public readonly details: string[];

  constructor(status: number, code: string, message: string, details: string[] = []) {
    super(message);
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

let inMemorySession: StoredSession | null = null;
let refreshPromise: Promise<StoredSession | null> | null = null;

export function getStoredSession(): StoredSession | null {
  if (inMemorySession) {
    return inMemorySession;
  }
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    inMemorySession = JSON.parse(raw) as StoredSession;
    return inMemorySession;
  } catch {
    return null;
  }
}

export function setStoredSession(session: StoredSession | null): void {
  inMemorySession = session;
  try {
    if (session) {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    } else {
      sessionStorage.removeItem(STORAGE_KEY);
    }
  } catch {
    // ignore storage errors in restricted environments
  }
}

async function refreshSession(): Promise<StoredSession | null> {
  const current = getStoredSession();
  if (!current?.refreshToken) {
    return null;
  }
  if (refreshPromise) {
    return refreshPromise;
  }

  refreshPromise = (async () => {
    try {
      const res = await fetch("/api/v2/auth/refresh", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      });
      if (!res.ok) {
        setStoredSession(null);
        return null;
      }
      const data = (await res.json()) as AuthResponse;
      const next: StoredSession = {
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
      };
      setStoredSession(next);
      return next;
    } catch {
      setStoredSession(null);
      return null;
    } finally {
      refreshPromise = null;
    }
  })();

  return refreshPromise;
}

export async function apiRequest<T>(
  url: string,
  options: RequestInit = {},
  retryOn401 = true
): Promise<T> {
  const session = getStoredSession();
  const headers = new Headers(options.headers);
  if (!(options.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (session?.accessToken) {
    headers.set("Authorization", `Bearer ${session.accessToken}`);
  }

  const response = await fetch(url, { ...options, headers });

  if (response.status === 401 && retryOn401 && session?.refreshToken) {
    const refreshed = await refreshSession();
    if (refreshed) {
      return apiRequest<T>(url, options, false);
    }
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const contentType = response.headers.get("content-type") || "";
  if (contentType.includes("application/json")) {
    const payload = await response.json();
    if (!response.ok) {
      throw new ApiError(
        response.status,
        payload.code || "API_ERROR",
        payload.message || `Request failed (${response.status})`,
        Array.isArray(payload.details) ? payload.details : []
      );
    }
    return payload as T;
  }

  if (!response.ok) {
    throw new ApiError(response.status, "HTTP_ERROR", `Request failed (${response.status})`);
  }
  return (await response.text()) as unknown as T;
}

export async function downloadAuthorizedBlob(url: string, filename: string): Promise<void> {
  const session = getStoredSession();
  const headers = new Headers();
  if (session?.accessToken) {
    headers.set("Authorization", `Bearer ${session.accessToken}`);
  }
  const response = await fetch(url, { headers });
  if (!response.ok) {
    throw new ApiError(response.status, "DOWNLOAD_FAILED", "Failed to download file");
  }
  const blob = await response.blob();
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = objectUrl;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(objectUrl);
}
