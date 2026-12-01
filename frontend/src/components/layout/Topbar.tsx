import { Bell, LogOut, Menu, Moon, Sun } from "lucide-react";
import { useAuth } from "../../context/AuthContext";
import { useTheme } from "../../context/ThemeContext";
import type { GroupDetail, NotificationItem } from "../../types/api";
import { useEffect, useRef, useState } from "react";
import { governanceApi } from "../../api/endpoints";
import { useQueryClient } from "@tanstack/react-query";

interface TopbarProps {
  groups: GroupDetail[];
  activeGroupId: number | null;
  onSelectGroup: (id: number) => void;
  notifications: NotificationItem[];
  onOpenMobileMenu: () => void;
}

export function Topbar({
  groups,
  activeGroupId,
  onSelectGroup,
  notifications,
  onOpenMobileMenu,
}: TopbarProps) {
  const { user, logout } = useAuth();
  const { theme, toggleTheme } = useTheme();
  const queryClient = useQueryClient();
  const [notifOpen, setNotifOpen] = useState(false);
  const notifContainerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!notifOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setNotifOpen(false);
    };
    const onMouseDown = (e: MouseEvent) => {
      if (notifContainerRef.current && !notifContainerRef.current.contains(e.target as Node)) {
        setNotifOpen(false);
      }
    };
    window.addEventListener("keydown", onKeyDown);
    window.addEventListener("mousedown", onMouseDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      window.removeEventListener("mousedown", onMouseDown);
    };
  }, [notifOpen]);

  const unreadCount = notifications.filter((n) => !n.read).length;

  const handleMarkRead = async (id: number) => {
    await governanceApi.markRead(id);
    void queryClient.invalidateQueries({ queryKey: ["notifications"] });
  };

  return (
    <header className="h-16 bg-surface border-b border-line px-4 sm:px-6 flex items-center justify-between gap-3 sticky top-0 z-20">
      <div className="flex items-center gap-3 min-w-0">
        <button
          type="button"
          onClick={onOpenMobileMenu}
          className="lg:hidden p-2 rounded-lg border border-line text-muted hover:text-ink"
          aria-label="Open navigation menu"
        >
          <Menu className="w-5 h-5" />
        </button>

        <div className="flex items-center gap-2 min-w-0">
          <label htmlFor="active-group-select" className="text-xs font-medium text-muted hidden sm:inline">
            Group:
          </label>
          <select
            id="active-group-select"
            value={activeGroupId ?? ""}
            onChange={(e) => onSelectGroup(Number(e.target.value))}
            className="bg-card border border-line text-ink text-sm font-medium rounded-lg px-3 py-1.5 focus:outline-none focus:ring-2 focus:ring-indigo-500 max-w-[220px]"
          >
            {groups.length === 0 ? (
              <option value="">No groups yet</option>
            ) : (
              groups.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.groupName} ({g.members.length})
                </option>
              ))
            )}
          </select>
        </div>
      </div>

      <div className="flex items-center gap-2.5">
        <button
          type="button"
          onClick={toggleTheme}
          className="p-2 rounded-lg border border-line text-muted hover:text-ink hover:bg-card transition-colors"
          aria-label={`Switch to ${theme === "dark" ? "light" : "dark"} mode`}
        >
          {theme === "dark" ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
        </button>

        <div className="relative" ref={notifContainerRef}>
          <button
            type="button"
            onClick={() => setNotifOpen((prev) => !prev)}
            className="p-2 rounded-lg border border-line text-muted hover:text-ink hover:bg-card relative"
            aria-label="Notifications"
          >
            <Bell className="w-4 h-4" />
            {unreadCount > 0 && (
              <span className="absolute -top-1 -right-1 w-4 h-4 rounded-full bg-indigo-600 text-white text-[10px] font-bold flex items-center justify-center">
                {unreadCount > 9 ? "9+" : unreadCount}
              </span>
            )}
          </button>

          {notifOpen && (
            <div className="absolute right-0 mt-2 w-80 bg-card border border-line rounded-xl shadow-xl z-40 overflow-hidden">
              <div className="px-4 py-2.5 border-b border-line flex items-center justify-between">
                <span className="text-xs font-semibold text-ink uppercase tracking-wider">Notifications</span>
                <span className="text-xs text-muted">{unreadCount} unread</span>
              </div>
              <div className="max-h-72 overflow-y-auto divide-y divide-line">
                {notifications.length === 0 ? (
                  <p className="p-4 text-xs text-muted text-center">No notifications yet.</p>
                ) : (
                  notifications.slice(0, 10).map((n) => (
                    <button
                      key={n.id}
                      type="button"
                      onClick={() => void handleMarkRead(n.id)}
                      className={`w-full text-left px-4 py-3 hover:bg-surface/60 transition-colors ${
                        n.read ? "opacity-65" : ""
                      }`}
                    >
                      <p className="text-xs font-semibold text-ink">{n.title}</p>
                      <p className="text-xs text-muted mt-0.5">{n.message}</p>
                    </button>
                  ))
                )}
              </div>
            </div>
          )}
        </div>

        <div className="hidden sm:flex items-center gap-2 pl-2 border-l border-line">
          <div className="text-right">
            <p className="text-xs font-semibold text-ink leading-none">{user?.name}</p>
            <p className="text-[11px] font-mono text-muted mt-0.5">{user?.upiId}</p>
          </div>
          <button
            type="button"
            onClick={() => void logout()}
            className="p-2 rounded-lg border border-line text-muted hover:text-red-400 hover:border-red-500/40"
            title="Sign out"
            aria-label="Sign out"
          >
            <LogOut className="w-4 h-4" />
          </button>
        </div>
      </div>
    </header>
  );
}
