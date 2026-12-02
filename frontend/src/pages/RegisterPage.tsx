import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import { z } from "zod";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import { useState } from "react";

const registerSchema = z.object({
  name: z.string().min(2, "Name must be at least 2 characters").max(100),
  email: z.string().email("Enter a valid email address"),
  upiId: z
    .string()
    .regex(/^[a-zA-Z0-9.\-_]{2,}@[a-zA-Z0-9]{2,}$/, "UPI ID must look like name@bankhandle"),
  password: z.string().min(8, "Password must be at least 8 characters"),
});

type RegisterValues = z.infer<typeof registerSchema>;

export function RegisterPage() {
  const { register: registerUser } = useAuth();
  const { pushToast } = useToast();
  const navigate = useNavigate();
  const [serverError, setServerError] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<RegisterValues>({ resolver: zodResolver(registerSchema) });

  const onSubmit = async (values: RegisterValues) => {
    setServerError(null);
    try {
      await registerUser(values.name, values.email, values.upiId, values.password);
      pushToast("Account created successfully.");
      navigate("/app");
    } catch (err) {
      setServerError(err instanceof Error ? err.message : "Registration failed");
    }
  };

  return (
    <div className="min-h-screen bg-canvas flex items-center justify-center p-4">
      <div className="bg-card border border-line rounded-2xl max-w-md w-full p-7 space-y-5 shadow-xl">
        <div>
          <Link to="/" className="text-xs font-mono text-indigo-400 hover:underline">
            ← SplitGraph V2
          </Link>
          <h1 className="text-xl font-bold text-ink mt-2">Create your account</h1>
          <p className="text-xs text-muted mt-1">Register with your UPI VPA to send and confirm settlements.</p>
        </div>

        {serverError && (
          <div role="alert" className="text-xs text-red-300 bg-red-950/40 border border-red-500/40 rounded-lg p-3">
            {serverError}
          </div>
        )}

        <form onSubmit={handleSubmit(onSubmit)} className="space-y-3.5">
          <div>
            <label htmlFor="reg-name" className="block text-xs font-medium text-muted mb-1">
              Full Name
            </label>
            <input
              id="reg-name"
              type="text"
              {...register("name")}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
              placeholder="Priya Verma"
            />
            {errors.name && <p className="text-xs text-red-400 mt-1">{errors.name.message}</p>}
          </div>

          <div>
            <label htmlFor="reg-email" className="block text-xs font-medium text-muted mb-1">
              Email
            </label>
            <input
              id="reg-email"
              type="email"
              {...register("email")}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
              placeholder="priya@college.edu"
            />
            {errors.email && <p className="text-xs text-red-400 mt-1">{errors.email.message}</p>}
          </div>

          <div>
            <label htmlFor="reg-upi" className="block text-xs font-medium text-muted mb-1">
              UPI ID
            </label>
            <input
              id="reg-upi"
              type="text"
              {...register("upiId")}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm font-mono text-ink"
              placeholder="priya@okaxis"
            />
            {errors.upiId && <p className="text-xs text-red-400 mt-1">{errors.upiId.message}</p>}
          </div>

          <div>
            <label htmlFor="reg-password" className="block text-xs font-medium text-muted mb-1">
              Password (min 8 chars)
            </label>
            <input
              id="reg-password"
              type="password"
              {...register("password")}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
            />
            {errors.password && <p className="text-xs text-red-400 mt-1">{errors.password.message}</p>}
          </div>

          <button
            type="submit"
            disabled={isSubmitting}
            className="w-full py-2.5 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50"
          >
            {isSubmitting ? "Creating account..." : "Create Account"}
          </button>
        </form>

        <p className="text-xs text-muted text-center">
          Already have an account?{" "}
          <Link to="/login" className="text-indigo-400 font-semibold hover:underline">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  );
}
