import { useState } from "react";
import { Bot, Send, Sparkles } from "lucide-react";
import type { AssistantChatResponse } from "../../types/api";

const SUGGESTED_QUESTIONS = [
  "Who owes me the most?",
  "How much did our group spend this month?",
  "Show all expenses above ₹500",
  "Generate a settlement summary",
];

export function ChatInterface({
  messages,
  sending,
  providerMode,
  toolsUsed,
  onSend,
}: {
  messages: AssistantChatResponse["history"];
  sending: boolean;
  providerMode?: string;
  toolsUsed?: string[];
  onSend: (question: string) => Promise<void>;
}) {
  const [input, setInput] = useState("");

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!input.trim() || sending) return;
    const q = input.trim();
    setInput("");
    await onSend(q);
  };

  return (
    <div className="bg-card border border-line rounded-xl flex flex-col h-[560px] overflow-hidden">
      <div className="px-5 py-3.5 border-b border-line flex items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Bot className="w-4 h-4 text-indigo-400" />
          <h3 className="text-sm font-semibold text-ink">AI Financial Assistant</h3>
        </div>
        {providerMode && (
          <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-surface border border-line text-muted">
            {providerMode}
          </span>
        )}
      </div>

      <div className="px-4 py-2.5 border-b border-line bg-surface/50 flex flex-wrap gap-1.5">
        {SUGGESTED_QUESTIONS.map((q) => (
          <button
            key={q}
            type="button"
            onClick={() => void onSend(q)}
            disabled={sending}
            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full text-[11px] bg-card border border-line text-muted hover:text-ink hover:border-indigo-500/50"
          >
            <Sparkles className="w-3 h-3 text-indigo-400" />
            {q}
          </button>
        ))}
      </div>

      <div className="flex-1 overflow-y-auto p-4 space-y-3">
        {messages.length === 0 ? (
          <p className="text-xs text-muted text-center py-12">
            Ask any financial question about this group. Answers are grounded strictly in verified Java ledger tools.
          </p>
        ) : (
          messages.map((m) => (
            <div
              key={m.id}
              className={`max-w-[85%] rounded-xl px-4 py-3 text-sm whitespace-pre-line ${
                m.role === "USER"
                  ? "ml-auto bg-indigo-600 text-white"
                  : "mr-auto bg-surface border border-line text-ink"
              }`}
            >
              <p>{m.content}</p>
              {m.role !== "USER" && m.toolsUsed && (
                <p className="mt-2 pt-1.5 border-t border-line text-[10px] font-mono text-muted">
                  Verified Tools: {m.toolsUsed}
                </p>
              )}
            </div>
          ))
        )}
      </div>

      {toolsUsed && toolsUsed.length > 0 && (
        <div className="px-4 py-1.5 border-t border-line bg-surface/40 text-[10px] font-mono text-muted">
          Active Grounding Tools: {toolsUsed.join(" · ")}
        </div>
      )}

      <form onSubmit={handleSubmit} className="p-3 border-t border-line flex items-center gap-2">
        <input
          type="text"
          aria-label="Ask the AI financial assistant"
          value={input}
          onChange={(e) => setInput(e.target.value)}
          placeholder="Ask about balances, spending, or settlements..."
          className="flex-1 rounded-lg bg-surface border border-line px-3.5 py-2 text-sm text-ink focus:outline-none focus:ring-2 focus:ring-indigo-500"
        />
        <button
          type="submit"
          disabled={sending || !input.trim()}
          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50"
        >
          <Send className="w-4 h-4" />
          {sending ? "..." : "Ask"}
        </button>
      </form>
    </div>
  );
}
