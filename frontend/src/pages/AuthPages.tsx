import { useState, type FormEvent, type ReactNode } from "react";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router";
import { toProblem, type Problem } from "../api/client";
import { useAuth } from "../auth/AuthContext";
import { Photo, PhotoCredit } from "../components/Photo";
import { Button, Notice, TextField } from "../components/ui";
import { examplePicture } from "../content/pictures";
import { safeNextPath } from "../lib/format";

const SIDE_PHOTO = examplePicture("area-town-hall");

function AuthCard({ title, subtitle, children }: { title: string; subtitle: string; children: ReactNode }) {
  return (
    <div className="mx-auto grid w-full max-w-5xl gap-10 px-4 py-8 sm:px-6 sm:py-12 md:grid-cols-[1fr_1fr] md:gap-14">
      <figure className="hidden md:block">
        <Photo picture={SIDE_PHOTO} label={false} className="aspect-[4/5] rounded-2xl" />
        {SIDE_PHOTO && <figcaption className="mt-2 text-xs text-muted">{SIDE_PHOTO.alt}. <PhotoCredit picture={{ ...SIDE_PHOTO, example: false }} /></figcaption>}
      </figure>
      <div className="md:pt-6">
        <h1 className="font-board text-5xl leading-none">{title}</h1>
        <p className="mt-2 text-muted">{subtitle}</p>
        <div className="mt-8">{children}</div>
        <p className="mt-10 border-t border-line pt-4 text-sm text-muted">
          With an account you can save places, rate the ones you visit and suggest corrections. We also keep a list of the places
          you open, which only you can see and clear. Browsing never needs an account.
        </p>
      </div>
    </div>
  );
}

function useAfterLogin() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const next = safeNextPath(params.get("next"));
  return { next, go: () => navigate(next, { replace: true }) };
}

export function LoginPage() {
  const { user, login } = useAuth();
  const { next, go } = useAfterLogin();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [problem, setProblem] = useState<Problem | null>(null);
  const [busy, setBusy] = useState(false);

  if (user && !busy) {
    return <Navigate to={next} replace />;
  }

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setProblem(null);
    try {
      await login(email, password);
      go();
    } catch (error) {
      setProblem(toProblem(error));
      setBusy(false);
    }
  };

  return (
    <AuthCard title="Welcome back" subtitle="Log in to save places, write reviews and suggest edits.">
      <form onSubmit={submit} className="space-y-4" noValidate>
        {problem && Object.keys(problem.fields).length === 0 && <Notice tone="error">{problem.message}</Notice>}
        <TextField label="E-mail" name="email" type="email" autoComplete="email" required value={email}
          onChange={(event) => setEmail(event.target.value)} error={problem?.fields.email} />
        <TextField label="Password" name="password" type="password" autoComplete="current-password" required
          value={password} onChange={(event) => setPassword(event.target.value)} error={problem?.fields.password} />
        <Button type="submit" className="w-full py-3" disabled={busy}>{busy ? "Logging in..." : "Log in"}</Button>
      </form>
      <p className="mt-6 text-center text-sm text-muted">
        New here? <Link to={`/register?next=${encodeURIComponent(next)}`} className="font-semibold text-link underline underline-offset-4">Create an account</Link>
      </p>
    </AuthCard>
  );
}

export function RegisterPage() {
  const { user, register } = useAuth();
  const { next, go } = useAfterLogin();
  const [form, setForm] = useState({ displayName: "", email: "", password: "" });
  const [problem, setProblem] = useState<Problem | null>(null);
  const [busy, setBusy] = useState(false);

  if (user && !busy) {
    return <Navigate to={next} replace />;
  }

  const change = (field: keyof typeof form) => (event: React.ChangeEvent<HTMLInputElement>) =>
    setForm({ ...form, [field]: event.target.value });

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setProblem(null);
    try {
      await register(form.email, form.password, form.displayName);
      go();
    } catch (error) {
      setProblem(toProblem(error));
      setBusy(false);
    }
  };

  return (
    <AuthCard title="Create your account" subtitle="It is free and takes half a minute.">
      <form onSubmit={submit} className="space-y-4" noValidate>
        {problem && Object.keys(problem.fields).length === 0 && <Notice tone="error">{problem.message}</Notice>}
        <TextField label="Your name" name="displayName" autoComplete="nickname" required value={form.displayName}
          onChange={change("displayName")} error={problem?.fields.displayName} hint="Shown next to your reviews." />
        <TextField label="E-mail" name="email" type="email" autoComplete="email" required value={form.email}
          onChange={change("email")} error={problem?.fields.email} />
        <TextField label="Password" name="password" type="password" autoComplete="new-password" required
          value={form.password} onChange={change("password")} error={problem?.fields.password}
          hint="At least 10 characters. A short sentence is easy to remember." />
        <Button type="submit" className="w-full py-3" disabled={busy}>{busy ? "Creating account..." : "Create account"}</Button>
      </form>
      <p className="mt-6 text-center text-sm text-muted">
        Already have an account? <Link to={`/login?next=${encodeURIComponent(next)}`} className="font-semibold text-link underline underline-offset-4">Log in</Link>
      </p>
    </AuthCard>
  );
}
