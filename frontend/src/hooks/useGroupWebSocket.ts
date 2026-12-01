import { useEffect, useRef } from "react";
import { Client } from "@stomp/stompjs";
import { useQueryClient } from "@tanstack/react-query";
import { getStoredSession } from "../api/client";
import { useToast } from "../context/ToastContext";

export function useGroupWebSocket(groupId: number | null) {
  const queryClient = useQueryClient();
  const { pushToast } = useToast();
  const clientRef = useRef<Client | null>(null);

  useEffect(() => {
    const session = getStoredSession();
    if (!groupId || !session?.accessToken) {
      return;
    }

    const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    const wsUrl = `${protocol}//${window.location.host}/ws`;

    const client = new Client({
      brokerURL: wsUrl,
      connectHeaders: {
        Authorization: `Bearer ${session.accessToken}`,
      },
      reconnectDelay: 5000,
      onConnect: () => {
        client.subscribe(`/topic/groups/${groupId}`, (frame) => {
          try {
            const payload = JSON.parse(frame.body) as { title?: string; message?: string };
            if (payload.message) {
              pushToast(payload.message, "info");
            }
          } catch {
            // ignore non-JSON frame
          }
          void queryClient.invalidateQueries({ queryKey: ["group", groupId] });
          void queryClient.invalidateQueries({ queryKey: ["expenses", groupId] });
          void queryClient.invalidateQueries({ queryKey: ["optimization", groupId] });
          void queryClient.invalidateQueries({ queryKey: ["settlements"] });
          void queryClient.invalidateQueries({ queryKey: ["notifications"] });
        });
      },
    });

    client.activate();
    clientRef.current = client;

    return () => {
      void client.deactivate();
      clientRef.current = null;
    };
  }, [groupId, pushToast, queryClient]);
}
