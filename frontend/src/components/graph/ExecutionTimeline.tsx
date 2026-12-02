import { useEffect, useState } from "react";
import { Pause, Play, RotateCcw, SkipForward } from "lucide-react";
import type { AlgorithmStep } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function ExecutionTimeline({
  steps,
  onActiveStepChange,
}: {
  steps: AlgorithmStep[];
  onActiveStepChange: (actorIds: number[]) => void;
}) {
  const [currentIdx, setCurrentIdx] = useState(0);
  const [playing, setPlaying] = useState(false);

  useEffect(() => {
    setCurrentIdx(0);
    setPlaying(false);
  }, [steps]);

  useEffect(() => {
    const active = steps[currentIdx];
    if (!active) {
      onActiveStepChange([]);
      return;
    }
    const ids: number[] = [];
    if (active.actorFromId) ids.push(active.actorFromId);
    if (active.actorToId) ids.push(active.actorToId);
    onActiveStepChange(ids);
  }, [currentIdx, onActiveStepChange, steps]);

  useEffect(() => {
    if (!playing || steps.length === 0) return;
    const timer = setInterval(() => {
      setCurrentIdx((prev) => {
        if (prev >= steps.length - 1) {
          setPlaying(false);
          return prev;
        }
        return prev + 1;
      });
    }, 1100);
    return () => clearInterval(timer);
  }, [playing, steps.length]);

  if (steps.length === 0) {
    return null;
  }

  const activeStep = steps[currentIdx];

  return (
    <div className="bg-card border border-line rounded-xl p-5 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h3 className="text-sm font-semibold text-ink">Algorithm Execution Animation</h3>
          <p className="text-xs text-muted">
            Step {currentIdx + 1} of {steps.length} · Phase:{" "}
            <span className="font-mono text-indigo-400">{activeStep.phase}</span>
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setPlaying((p) => !p)}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
          >
            {playing ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
            {playing ? "Pause" : "Animate"}
          </button>
          <button
            type="button"
            onClick={() => setCurrentIdx((i) => Math.min(steps.length - 1, i + 1))}
            disabled={currentIdx >= steps.length - 1}
            className="p-1.5 rounded-lg border border-line text-muted hover:text-ink disabled:opacity-40"
            aria-label="Next step"
          >
            <SkipForward className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => {
              setPlaying(false);
              setCurrentIdx(0);
            }}
            className="p-1.5 rounded-lg border border-line text-muted hover:text-ink"
            aria-label="Reset animation"
          >
            <RotateCcw className="w-4 h-4" />
          </button>
        </div>
      </div>

      <div className="bg-surface border border-line rounded-lg p-3.5 flex items-center justify-between gap-3">
        <div>
          <p className="text-xs font-semibold text-ink">{activeStep.title}</p>
          <p className="text-xs text-muted mt-0.5">{activeStep.description}</p>
        </div>
        {activeStep.amountPaise !== null && activeStep.amountPaise > 0 && (
          <span className="text-sm font-bold font-mono text-emerald-400 shrink-0">
            {formatPaise(activeStep.amountPaise)}
          </span>
        )}
      </div>

      <div className="flex gap-1.5 overflow-x-auto pb-1">
        {steps.map((s, idx) => (
          <button
            key={s.stepNumber}
            type="button"
            onClick={() => {
              setPlaying(false);
              setCurrentIdx(idx);
            }}
            className={`px-2.5 py-1 rounded text-[11px] font-mono shrink-0 border transition-colors ${
              idx === currentIdx
                ? "bg-indigo-600 border-indigo-500 text-white"
                : idx < currentIdx
                  ? "bg-emerald-500/15 border-emerald-500/30 text-emerald-300"
                  : "bg-surface border-line text-muted"
            }`}
          >
            #{s.stepNumber}
          </button>
        ))}
      </div>
    </div>
  );
}
