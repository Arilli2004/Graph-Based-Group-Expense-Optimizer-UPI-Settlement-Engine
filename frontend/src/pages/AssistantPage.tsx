import { useState } from "react";
import { useOutletContext } from "react-router-dom";
import { useMutation } from "@tanstack/react-query";
import type { AppOutletContext } from "../components/layout/AppShell";
import { aiApi } from "../api/endpoints";
import { useToast } from "../context/ToastContext";
import type { AssistantChatResponse } from "../types/api";
import { ChatInterface } from "../components/ai/ChatInterface";
import { EmptyState } from "../components/common/StateViews";

export function AssistantPage() {
  const { activeGroupId } = useOutletContext<AppOutletContext>();
  const { pushToast } = useToast();
  const [conversationId, setConversationId] = useState<number | undefined>(undefined);
  const [lastReply, setLastReply] = useState<AssistantChatResponse | null>(null);

  const chatMutation = useMutation({
    mutationFn: (question: string) =>
      aiApi.chat({ groupId: activeGroupId!, conversationId, question }),
    onSuccess: (res) => {
      setConversationId(res.conversationId);
      setLastReply(res);
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  if (!activeGroupId) {
    return <EmptyState title="Select a Group" description="Select a group to query its financial assistant." />;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-ink">AI Financial Assistant</h1>
        <p className="text-xs text-muted">
          Scoped to your authorized group. All numbers are fetched from deterministic Java ledger services.
        </p>
      </div>

      <ChatInterface
        messages={lastReply?.history ?? []}
        sending={chatMutation.isPending}
        providerMode={lastReply?.providerMode}
        toolsUsed={lastReply?.toolsUsed}
        onSend={async (q) => {
          await chatMutation.mutateAsync(q);
        }}
      />
    </div>
  );
}
