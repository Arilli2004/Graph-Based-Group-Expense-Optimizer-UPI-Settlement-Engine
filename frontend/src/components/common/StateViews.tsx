import { AlertCircle, Inbox, Loader2 } from "lucide-react";

export function LoadingCards({ count = 4 }: { count?: number }) {
  return (
    <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
      {Array.from({ length: count }).map((_, idx) => (
        <div key={idx} className="bg-card border border-line rounded-xl p-5 animate-pulse space-y-3">
          <div className="h-3 w-24 bg-slate-700/40 rounded" />
          <div className="h-7 w-32 bg-slate-700/50 rounded" />
          <div className="h-3 w-20 bg-slate-700/30 rounded" />
        </div>
      ))}
    </div>
  );
}

export function SpinnerBanner({ label = "Loading..." }: { label?: string }) {
  return (
    <div className="flex items-center justify-center gap-2.5 py-12 text-sm text-muted">
      <Loader2 className="w-5 h-5 animate-spin text-indigo-500" />
      <span>{label}</span>
    </div>
  );
}

export function EmptyState({
  title,
  description,
  actionLabel,
  onAction,
}: {
  title: string;
  description: string;
  actionLabel?: string;
  onAction?: () => void;
}) {
  return (
    <div className="bg-card border border-line rounded-xl p-8 text-center space-y-3">
      <div className="w-11 h-11 rounded-full bg-indigo-500/10 text-indigo-400 flex items-center justify-center mx-auto">
        <Inbox className="w-5 h-5" />
      </div>
      <h3 className="text-base font-semibold text-ink">{title}</h3>
      <p className="text-sm text-muted max-w-md mx-auto">{description}</p>
      {actionLabel && onAction && (
        <button
          type="button"
          onClick={onAction}
          className="inline-flex items-center px-4 py-2 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 transition-colors"
        >
          {actionLabel}
        </button>
      )}
    </div>
  );
}

export function ErrorBanner({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div className="bg-red-950/30 border border-red-500/40 rounded-xl p-4 flex items-center justify-between gap-3 text-sm text-red-300">
      <div className="flex items-center gap-2.5">
        <AlertCircle className="w-4 h-4 shrink-0 text-red-400" />
        <span>{message}</span>
      </div>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="px-3 py-1 rounded-lg text-xs font-semibold bg-red-600/30 hover:bg-red-600/50 text-red-200"
        >
          Retry
        </button>
      )}
    </div>
  );
}
