import { Link } from "react-router-dom";
import { ArrowRight, Bot, GitBranch, Network, ShieldCheck, Smartphone } from "lucide-react";

export function LandingPage() {
  return (
    <div className="min-h-screen bg-canvas text-ink flex flex-col">
      <header className="border-b border-line bg-surface/80 backdrop-blur sticky top-0 z-20">
        <div className="max-w-6xl mx-auto px-4 sm:px-6 h-16 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-indigo-600 text-white flex items-center justify-center font-bold text-sm">
              SG
            </div>
            <span className="font-bold text-base tracking-tight">SplitGraph V2</span>
          </div>
          <div className="flex items-center gap-3">
            <Link to="/login" className="text-sm font-medium text-muted hover:text-ink px-3 py-1.5">
              Sign In
            </Link>
            <Link
              to="/register"
              className="text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 px-4 py-2 rounded-lg"
            >
              Get Started
            </Link>
          </div>
        </div>
      </header>

      <main className="flex-1 max-w-6xl w-full mx-auto px-4 sm:px-6 py-14 sm:py-20 space-y-16">
        <section className="max-w-3xl space-y-6">
          <span className="inline-flex items-center gap-2 px-3 py-1 rounded-full text-xs font-mono bg-indigo-500/15 text-indigo-400 border border-indigo-500/30">
            Integer-Paise Precision · Dual Max-Heap + Exact DP · UPI Deep-Link Engine
          </span>
          <h1 className="text-3xl sm:text-5xl font-bold tracking-tight text-ink leading-tight">
            Simplify complex group debts into the minimum UPI transfers.
          </h1>
          <p className="text-base sm:text-lg text-muted leading-relaxed">
            SplitGraph V2 models shared group expenses as a directed weighted graph, eliminates circular debt
            chains using 3-color DFS, minimizes transfers via Greedy, Exact Backtracking, or Bitmask DP,
            and tracks verified UPI settlements end-to-end.
          </p>
          <div className="flex flex-wrap items-center gap-3 pt-2">
            <Link
              to="/login"
              className="inline-flex items-center gap-2 px-5 py-3 rounded-xl text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
            >
              Launch Workbench <ArrowRight className="w-4 h-4" />
            </Link>
            <Link
              to="/register"
              className="inline-flex items-center gap-2 px-5 py-3 rounded-xl text-sm font-semibold border border-line bg-card text-ink hover:border-indigo-500/50"
            >
              Create Account
            </Link>
          </div>
        </section>

        <section className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-5">
          {[
            {
              icon: Network,
              title: "Before vs. After Graph",
              desc: "Compare raw debt webs against minimized settlement topologies with step-by-step execution animation.",
            },
            {
              icon: GitBranch,
              title: "DFS Cycle Detection",
              desc: "Detects A -> B -> C -> A circular debts and cancels redundant loops before a single rupee moves.",
            },
            {
              icon: Smartphone,
              title: "Verified UPI Lifecycle",
              desc: "One-tap upi://pay deep links, QR codes, UTR reporting, receiver confirmation, and PDF receipts.",
            },
            {
              icon: Bot,
              title: "AI OCR & Assistant",
              desc: "PaddleOCR receipt extraction with human approval and tool-grounded natural-language Q&A.",
            },
          ].map((feat) => {
            const Icon = feat.icon;
            return (
              <div key={feat.title} className="bg-card border border-line rounded-xl p-5 space-y-2.5">
                <div className="w-9 h-9 rounded-lg bg-indigo-500/15 text-indigo-400 flex items-center justify-center">
                  <Icon className="w-4 h-4" />
                </div>
                <h2 className="text-sm font-semibold text-ink">{feat.title}</h2>
                <p className="text-xs text-muted leading-relaxed">{feat.desc}</p>
              </div>
            );
          })}
        </section>

        <section className="bg-card border border-line rounded-xl p-6 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <ShieldCheck className="w-6 h-6 text-emerald-400 shrink-0" />
            <div>
              <p className="text-sm font-semibold text-ink">Preloaded Demo: Hostel Room 304</p>
              <p className="text-xs text-muted">
                Sign in with <span className="font-mono text-ink">rahul.sharma@college.edu</span> /{" "}
                <span className="font-mono text-ink">SplitGraph@2026</span> to inspect live circular debts.
              </p>
            </div>
          </div>
          <Link to="/login" className="text-xs font-semibold text-indigo-400 hover:underline">
            Sign in with demo credentials →
          </Link>
        </section>
      </main>
    </div>
  );
}
