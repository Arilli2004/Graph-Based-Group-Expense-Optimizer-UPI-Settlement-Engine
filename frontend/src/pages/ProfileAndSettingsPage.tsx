import { useState } from "react";
import { authApi } from "../api/endpoints";
import { useAuth } from "../context/AuthContext";
import { useTheme } from "../context/ThemeContext";
import { useToast } from "../context/ToastContext";

export function ProfilePage() {
  const { user, refreshUser } = useAuth();
  const { pushToast } = useToast();

  const [name, setName] = useState(user?.name ?? "");
  const [upiId, setUpiId] = useState(user?.upiId ?? "");
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [saving, setSaving] = useState(false);

  const handleProfileSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await authApi.updateProfile({ name, upiId });
      await refreshUser();
      pushToast("Profile updated.");
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Failed to update profile", "error");
    } finally {
      setSaving(false);
    }
  };

  const handlePasswordChange = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    try {
      await authApi.changePassword({ currentPassword, newPassword });
      setCurrentPassword("");
      setNewPassword("");
      pushToast("Password updated.");
    } catch (err) {
      pushToast(err instanceof Error ? err.message : "Password update failed", "error");
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="max-w-2xl space-y-6">
      <div>
        <h1 className="text-xl font-bold text-ink">User Profile</h1>
        <p className="text-xs text-muted">Manage your display name, UPI payment handle, and password.</p>
      </div>

      <form onSubmit={handleProfileSave} className="bg-card border border-line rounded-xl p-5 space-y-4">
        <h2 className="text-sm font-semibold text-ink">Account Details</h2>
        <div>
          <label htmlFor="prof-email" className="block text-xs text-muted mb-1">
            Email (immutable)
          </label>
          <input
            id="prof-email"
            type="text"
            disabled
            value={user?.email ?? ""}
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-muted"
          />
        </div>
        <div>
          <label htmlFor="prof-name" className="block text-xs text-muted mb-1">
            Display Name
          </label>
          <input
            id="prof-name"
            type="text"
            required
            value={name}
            onChange={(e) => setName(e.target.value)}
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
          />
        </div>
        <div>
          <label htmlFor="prof-upi" className="block text-xs text-muted mb-1">
            UPI ID
          </label>
          <input
            id="prof-upi"
            type="text"
            required
            value={upiId}
            onChange={(e) => setUpiId(e.target.value)}
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm font-mono text-ink"
          />
        </div>
        <button
          type="submit"
          disabled={saving}
          className="px-4 py-2 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
        >
          Save Profile
        </button>
      </form>

      <form onSubmit={handlePasswordChange} className="bg-card border border-line rounded-xl p-5 space-y-4">
        <h2 className="text-sm font-semibold text-ink">Change Password</h2>
        <input
          type="password"
          required
          value={currentPassword}
          onChange={(e) => setCurrentPassword(e.target.value)}
          placeholder="Current password"
          className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
        />
        <input
          type="password"
          required
          minLength={8}
          value={newPassword}
          onChange={(e) => setNewPassword(e.target.value)}
          placeholder="New password (min 8 chars)"
          className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
        />
        <button
          type="submit"
          disabled={saving}
          className="px-4 py-2 rounded-lg text-sm font-semibold border border-line text-ink hover:bg-surface"
        >
          Update Password
        </button>
      </form>
    </div>
  );
}

export function SettingsPage() {
  const { theme, toggleTheme } = useTheme();
  const { user } = useAuth();

  return (
    <div className="max-w-2xl space-y-6">
      <div>
        <h1 className="text-xl font-bold text-ink">Workspace Settings</h1>
        <p className="text-xs text-muted">Configure appearance, security posture, and API documentation links.</p>
      </div>

      <div className="bg-card border border-line rounded-xl p-5 flex items-center justify-between">
        <div>
          <h2 className="text-sm font-semibold text-ink">Appearance Theme</h2>
          <p className="text-xs text-muted">Currently using {theme} mode</p>
        </div>
        <button
          type="button"
          onClick={toggleTheme}
          className="px-4 py-2 rounded-lg text-xs font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
        >
          Switch to {theme === "dark" ? "Light" : "Dark"} Mode
        </button>
      </div>

      <div className="bg-card border border-line rounded-xl p-5 space-y-2 text-xs">
        <h2 className="text-sm font-semibold text-ink">Platform Diagnostics</h2>
        <p className="text-muted">
          Role: <span className="font-mono text-indigo-400">{user?.platformRole}</span>
        </p>
        <p className="text-muted">
          OpenAPI / Swagger UI:{" "}
          <a href="/swagger-ui.html" target="_blank" rel="noreferrer" className="text-indigo-400 hover:underline">
            /swagger-ui.html
          </a>
        </p>
      </div>
    </div>
  );
}
