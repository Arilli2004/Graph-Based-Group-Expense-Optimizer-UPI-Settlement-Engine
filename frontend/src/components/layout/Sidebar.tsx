import { NavLink } from "react-router-dom";
import {
  LayoutDashboard,
  Users,
  Network,
  ArrowLeftRight,
  BarChart3,
  ScanLine,
  Bot,
  FlaskConical,
  ShieldAlert,
  UserCircle,
  Settings,
} from "lucide-react";

export const NAV_ITEMS = [
  { to: "/app", label: "Dashboard", icon: LayoutDashboard, end: true },
  { to: "/app/groups", label: "Groups & Expenses", icon: Users, end: false },
  { to: "/app/graph", label: "Graph Intelligence", icon: Network, end: false },
  { to: "/app/settlements", label: "Settlements & UPI", icon: ArrowLeftRight, end: false },
  { to: "/app/analytics", label: "Analytics", icon: BarChart3, end: false },
  { to: "/app/simulator", label: "What-If Simulator", icon: FlaskConical, end: false },
  { to: "/app/ai/scanner", label: "AI Receipt OCR", icon: ScanLine, end: false },
  { to: "/app/ai/assistant", label: "AI Assistant", icon: Bot, end: false },
  { to: "/app/governance", label: "Fraud & Audit", icon: ShieldAlert, end: false },
  { to: "/app/profile", label: "Profile", icon: UserCircle, end: false },
  { to: "/app/settings", label: "Settings", icon: Settings, end: false },
];

export function Sidebar() {
  return (
    <aside className="hidden lg:flex lg:flex-col lg:w-64 bg-surface border-r border-line shrink-0">
      <div className="px-5 py-5 border-b border-line flex items-center gap-3">
        <div className="w-9 h-9 rounded-xl bg-indigo-600 text-white flex items-center justify-center font-bold shadow-sm">
          SG
        </div>
        <div>
          <span className="font-bold text-base tracking-tight text-ink block">SplitGraph V2</span>
          <span className="text-[11px] text-muted">UPI &amp; Graph Engine</span>
        </div>
      </div>

      <nav className="flex-1 p-3 space-y-1 overflow-y-auto" aria-label="Primary Sidebar Navigation">
        {NAV_ITEMS.map((item) => {
          const Icon = item.icon;
          return (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                `flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors ${
                  isActive
                    ? "bg-indigo-600 text-white shadow-sm"
                    : "text-muted hover:text-ink hover:bg-card"
                }`
              }
            >
              <Icon className="w-4 h-4 shrink-0" />
              <span>{item.label}</span>
            </NavLink>
          );
        })}
      </nav>
    </aside>
  );
}
