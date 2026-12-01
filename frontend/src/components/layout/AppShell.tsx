import { useEffect, useState } from "react";
import { Outlet } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { governanceApi, groupsApi } from "../../api/endpoints";
import { Sidebar } from "./Sidebar";
import { Topbar } from "./Topbar";
import { MobileNavigation } from "./MobileNavigation";
import { useGroupWebSocket } from "../../hooks/useGroupWebSocket";

export interface AppOutletContext {
  groups: ReturnType<typeof groupsApi.list> extends Promise<infer R> ? R : never;
  activeGroupId: number | null;
  setActiveGroupId: (id: number) => void;
}

export function AppShell() {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [activeGroupId, setActiveGroupId] = useState<number | null>(() => {
    const saved = localStorage.getItem("splitgraph_active_group");
    return saved ? Number(saved) : null;
  });

  const { data: groups = [] } = useQuery({
    queryKey: ["groups"],
    queryFn: groupsApi.list,
  });

  const { data: notifications = [] } = useQuery({
    queryKey: ["notifications"],
    queryFn: governanceApi.notifications,
    refetchInterval: 30_000,
  });

  useEffect(() => {
    if (groups.length > 0 && (!activeGroupId || !groups.some((g) => g.id === activeGroupId))) {
      setActiveGroupId(groups[0].id);
    }
  }, [groups, activeGroupId]);

  useEffect(() => {
    if (activeGroupId) {
      localStorage.setItem("splitgraph_active_group", String(activeGroupId));
    }
  }, [activeGroupId]);

  useGroupWebSocket(activeGroupId);

  return (
    <div className="min-h-screen flex bg-canvas text-ink">
      <Sidebar />
      <MobileNavigation open={mobileMenuOpen} onClose={() => setMobileMenuOpen(false)} />

      <div className="flex-1 flex flex-col min-w-0">
        <Topbar
          groups={groups}
          activeGroupId={activeGroupId}
          onSelectGroup={setActiveGroupId}
          notifications={notifications}
          onOpenMobileMenu={() => setMobileMenuOpen(true)}
        />
        <main className="flex-1 p-4 sm:p-6 max-w-7xl w-full mx-auto">
          <Outlet context={{ groups, activeGroupId, setActiveGroupId }} />
        </main>
      </div>
    </div>
  );
}
