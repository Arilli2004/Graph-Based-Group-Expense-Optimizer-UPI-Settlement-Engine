import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { z } from "zod";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import { useState } from "react";

const loginSchema = z.object({
  email: z.string().email("Enter a valid email address"),
  password: z.string().min(1, "Password is required"),
});

type LoginValues = z.infer<typeof loginSchema>;

export function LoginPage() {
  const { login } = useAuth();
  const { pushToast } = useToast();
  const navigate = useNavigate();
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<LoginValues>({ resolver: zodResolver(loginSchema) });

  const onSubmit = async (values: LoginValues) => {
    setServerError(null);
    try {
      await login(values.email, values.password);
      pushToast("Welcome back to SplitGraph V2.");
      navigate("/app");
    } catch (err) {
      setServerError(err instanceof Error ? err.message : "Login failed");
    }
  };

  const fillDemo = (email: string, password: string) => {
    setValue("email", email);
    setValue("password", password);
  };

  return (
    <div className="min-h-screen bg-canvas flex items-center justify-center p-4">
      <div className="bg-card border border-line rounded-2xl max-w-md w-full p-7 space-y-5 shadow-xl">
        <div>
          <Link to="/" className="text-xs font-mono text-indigo-400 hover:underline">
            ← SplitGraph V2
          </Link>
          <h1 className="text-xl font-bold text-ink mt-2">Sign in to your account</h1>
          <p className="text-xs text-muted mt-1">Access group expense graphs, settlements, and analytics.</p>
        </div>

        {serverError && (
          <div role="alert" className="text-xs text-red-300 bg-red-950/40 border border-red-500/40 rounded-lg p-3">
            {serverError}
          </div>
        )}

        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          <div>
            <label htmlFor="login-email" className="block text-xs font-medium text-muted mb-1">
              Email
            </label>
            <input
              id="login-email"
              type="email"
              {...register("email")}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2.5 text-sm text-ink"
              placeholder="rahul.sharma@college.edu"
            />
            {errors.email && <p className="text-xs text-red-400 mt-1">{errors.email.message}</p>}
          </div>

          <div>
            <label htmlFor="login-password" className="block text-xs font-medium text-muted mb-1">
              Password
            </label>
            <input
              id="login-password"
              type="password"
              {...register("password")}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2.5 text-sm text-ink"
              placeholder="••••••••"
            />
            {errors.password && <p className="text-xs text-red-400 mt-1">{errors.password.message}</p>}
          </div>

          <button
            type="submit"
            disabled={isSubmitting}
            className="w-full py-2.5 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50"
          >
            {isSubmitting ? "Signing in..." : "Sign In"}
          </button>
        </form>

        <div className="pt-3 border-t border-line space-y-2">
          <p className="text-[11px] font-medium text-muted uppercase tracking-wider">Demo Quick-Fill</p>
          <div className="grid grid-cols-2 gap-2">
            <button
              type="button"
              onClick={() => fillDemo("rahul.sharma@college.edu", "SplitGraph@2026")}
              className="px-2.5 py-1.5 rounded-lg border border-line bg-surface text-xs text-ink hover:border-indigo-500/50"
            >
              Rahul (Owner)
            </button>
            <button
              type="button"
              onClick={() => fillDemo("admin@splitgraph.app", "Admin@2026")}
              className="px-2.5 py-1.5 rounded-lg border border-line bg-surface text-xs text-ink hover:border-indigo-500/50"
            >
              Platform Admin
            </button>
          </div>
        </div>

        <p className="text-xs text-muted text-center">
          New to SplitGraph?{" "}
          <Link to="/register" className="text-indigo-400 font-semibold hover:underline">
            Create an account
          </Link>
        </p>
      </div>
    </div>
  );
}
