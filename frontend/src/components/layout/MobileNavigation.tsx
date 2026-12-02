import { useEffect, useRef } from "react";
import { NavLink } from "react-router-dom";
import { X } from "lucide-react";
import { NAV_ITEMS } from "./Sidebar";
import { useAuth } from "../../context/AuthContext";

export function MobileNavigation({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { logout } = useAuth();
  const closeRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    if (!open) return;
    closeRef.current?.focus();
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-50 lg:hidden flex" role="dialog" aria-modal="true" aria-label="Mobile navigation">
      <div className="fixed inset-0 bg-black/60" onClick={onClose} aria-hidden="true" />
      <div className="relative w-72 max-w-[85vw] bg-surface border-r border-line h-full flex flex-col z-10">
        <div className="px-5 py-4 border-b border-line flex items-center justify-between">
          <span className="font-bold text-base text-ink">SplitGraph V2</span>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-muted hover:text-ink focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
            aria-label="Close menu"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <nav className="flex-1 p-3 space-y-1 overflow-y-auto" aria-label="Mobile drawer links">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={onClose}
                className={({ isActive }) =>
                  `flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium ${
                    isActive ? "bg-indigo-600 text-white" : "text-muted hover:text-ink hover:bg-card"
                  }`
                }
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="p-4 border-t border-line">
          <button
            type="button"
            onClick={() => {
              onClose();
              void logout();
            }}
            className="w-full py-2 px-3 rounded-lg text-sm font-semibold border border-red-500/40 text-red-400 hover:bg-red-500/10"
          >
            Sign Out
          </button>
        </div>
      </div>
    </div>
  );
}
