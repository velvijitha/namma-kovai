import { ExternalLink as ExternalIcon, ShieldAlert, ShieldCheck, Star } from "lucide-react";
import type { ReactNode } from "react";
import { Link } from "react-router";
import type { Closure, Verification } from "../api/types";
import { closureLabel, verificationLabel } from "../lib/format";
import { PhotoStack } from "./PhotoStack";

/** Green chip like "4.3 ★". A place without reviews shows nothing on cards, never "0 stars". */
export function RatingBadge({ rating, count, large }: { rating: number | null; count?: number; large?: boolean }) {
  if (rating === null) {
    return count === undefined ? null : <span className="text-sm text-muted">No reviews yet</span>;
  }
  return (
    <span className="inline-flex shrink-0 items-center gap-1.5">
      <span
        className={`inline-flex items-center gap-0.5 rounded-md bg-accent font-semibold text-ink ${large ? "px-2 py-1 text-base" : "px-1.5 py-0.5 text-xs"}`}
        aria-label={`Rated ${rating.toFixed(1)} out of 5`}
      >
        {rating.toFixed(1)}
        <Star aria-hidden className={large ? "size-4 fill-current" : "size-3 fill-current"} />
      </span>
      {count !== undefined && (
        <span className="text-sm text-muted">
          {count} {count === 1 ? "review" : "reviews"}
        </span>
      )}
    </span>
  );
}

/** "Needs verification", "Platform-confirmed" or "Verified", and a closure if one is known. */
export function TrustBadge({ verification, closure, small }: { verification: Verification; closure?: Closure | null; small?: boolean }) {
  const closed = closureLabel(closure ?? null);
  const label = verificationLabel(verification);
  const size = small ? "px-2 py-0.5 text-[11px]" : "px-2.5 py-1 text-xs";
  if (closed) {
    return <span className={`inline-flex items-center rounded-md bg-tint font-semibold text-danger ${size}`}>{closed}</span>;
  }
  const Icon = verification === "NEEDS_VERIFICATION" ? ShieldAlert : ShieldCheck;
  return (
    <span
      className={`inline-flex items-center gap-1 rounded-md bg-tint font-semibold ${verification === "NEEDS_VERIFICATION" ? "text-warn" : "text-link"} ${size}`}
      title={label.explanation}
    >
      <Icon aria-hidden className={small ? "size-3" : "size-3.5"} />
      {label.text}
    </span>
  );
}

export function SectionHeading({ title, subtitle, link, id, extra }: {
  title: string;
  subtitle?: string;
  link?: { to: string; label: string };
  id?: string;
  /** Shown after the link, e.g. scroll arrows. */
  extra?: ReactNode;
}) {
  return (
    <div className="mb-5 flex items-end justify-between gap-4">
      <div>
        <h2 id={id} className="font-board text-[28px] leading-none sm:text-[34px]">{title}</h2>
        {subtitle && <p className="mt-1.5 text-[15px] text-muted">{subtitle}</p>}
      </div>
      <div className="flex shrink-0 items-center gap-4">
        {link && (
          <Link to={link.to} className="text-sm font-semibold text-ink underline decoration-line decoration-2 underline-offset-4 hover:decoration-kovai">
            {link.label}
          </Link>
        )}
        {extra}
      </div>
    </div>
  );
}

/** A page's title. With `photos`, three example photos sit beside it in a tilted stack. */
export function PageTitle({ title, subtitle, photos, children }: { title: string; subtitle?: ReactNode; photos?: string[]; children?: ReactNode }) {
  const text = (
    <div className="space-y-3">
      <h1 className="font-board text-[44px] leading-[0.95] sm:text-6xl">{title}</h1>
      {subtitle && <p className="max-w-2xl text-[17px] leading-relaxed text-muted">{subtitle}</p>}
      {children}
    </div>
  );
  if (!photos) {
    return <header>{text}</header>;
  }
  return (
    <header className="grid items-center gap-6 md:grid-cols-[minmax(0,1fr)_minmax(0,360px)] lg:grid-cols-[minmax(0,1fr)_420px] lg:gap-12">
      {text}
      <PhotoStack ids={photos} className="mx-auto w-full max-w-[300px] py-2 md:max-w-none" />
    </header>
  );
}

export function Notice({ tone = "neutral", children }: { tone?: "neutral" | "error" | "success" | "warning"; children: ReactNode }) {
  const tones = {
    neutral: "border-line bg-surface text-ink",
    error: "border-danger bg-surface text-danger",
    success: "border-link bg-surface text-ink",
    warning: "border-warn bg-surface text-ink",
  };
  return (
    <div role={tone === "error" ? "alert" : "status"} className={`rounded-md border-l-[3px] px-4 py-3 text-sm ${tones[tone]}`}>
      {children}
    </div>
  );
}

export function Spinner({ label = "Loading" }: { label?: string }) {
  return (
    <div role="status" className="flex justify-center py-16">
      <span className="size-8 animate-spin rounded-full border-4 border-line border-t-link" />
      <span className="sr-only">{label}</span>
    </div>
  );
}

const BUTTON = "inline-flex items-center justify-center gap-2 rounded-md px-5 py-2.5 text-sm font-semibold transition-colors";
const BUTTON_VARIANTS = {
  dark: "bg-green text-ink hover:bg-accent disabled:bg-green/50 disabled:text-muted",
  light: "border border-line bg-surface text-ink hover:bg-raised disabled:text-muted",
  danger: "border border-danger/40 bg-surface text-danger hover:bg-raised",
};

export function Button({ children, variant = "dark", className = "", ...props }:
  React.ButtonHTMLAttributes<HTMLButtonElement> & { variant?: keyof typeof BUTTON_VARIANTS }) {
  return (
    <button className={`${BUTTON} ${BUTTON_VARIANTS[variant]} ${className}`} {...props}>
      {children}
    </button>
  );
}

/** A link that looks like a button: "Open Maps", "Official website" and so on. */
export function ButtonLink({ to, href, variant = "light", children, className = "" }: {
  to?: string;
  href?: string;
  variant?: keyof typeof BUTTON_VARIANTS;
  children: ReactNode;
  className?: string;
}) {
  const style = `${BUTTON} ${BUTTON_VARIANTS[variant]} ${className}`;
  if (href) {
    return <a href={href} target="_blank" rel="noreferrer" className={style}>{children}</a>;
  }
  return <Link to={to ?? "/"} className={style}>{children}</Link>;
}

/** A link to another website. It always opens in a new tab and says so to screen readers. */
export function ExternalLink({ href, children, className = "" }: { href: string; children: ReactNode; className?: string }) {
  return (
    <a href={href} target="_blank" rel="noreferrer" className={`inline-flex items-center gap-1 text-link underline-offset-4 hover:underline ${className}`}>
      {children}
      <ExternalIcon aria-hidden className="size-3.5 shrink-0" />
      <span className="sr-only">(opens in a new tab)</span>
    </a>
  );
}

/** A filter chip. A pressed chip turns white, like a switched-on light. */
export function Chip({ active, onClick, children, count }: { active: boolean; onClick: () => void; children: ReactNode; count?: number }) {
  return (
    <button
      type="button"
      aria-pressed={active}
      onClick={onClick}
      className={`inline-flex shrink-0 items-center gap-1.5 rounded-full border px-3.5 py-1.5 text-sm font-medium transition-colors ${active ? "border-ink bg-ink text-page" : "border-line text-ink/85 hover:border-muted"}`}
    >
      {children}
      {count !== undefined && <span className={active ? "text-page/70" : "text-muted"}>{count}</span>}
    </button>
  );
}

/** Guide text next to the listings: a heading under a thin rule, no box. */
export function InfoCard({ title, children, className = "" }: { title: string; children: ReactNode; className?: string }) {
  return (
    <section className={`border-t border-line pt-4 ${className}`}>
      <h2 className="mb-3 font-board text-2xl">{title}</h2>
      <div className="space-y-2 text-sm leading-relaxed text-muted">{children}</div>
    </section>
  );
}

const FIELD = "w-full rounded-md border bg-surface px-4 py-3 text-base text-ink outline-none transition-colors placeholder:text-muted/70 focus:border-link";

/** An error starts with the field's name: "Your message is needed". Fields pass errorName when their label is a question. */
function FieldNote({ id, label, error, hint }: { id: string; label: string; error?: string; hint?: string }) {
  if (!error && !hint) {
    return null;
  }
  return (
    <p id={`${id}-note`} className={`mt-1.5 text-sm ${error ? "text-danger" : "text-muted"}`}>
      {error ? `${label} ${error}` : hint}
    </p>
  );
}

export function TextField({ label, errorName, error, hint, ...props }:
  React.InputHTMLAttributes<HTMLInputElement> & { label: string; errorName?: string; error?: string; hint?: string }) {
  const id = props.id ?? props.name!;
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">{label}</label>
      <input
        id={id}
        aria-invalid={!!error}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        className={`${FIELD} ${error ? "border-danger" : "border-line"}`}
        {...props}
      />
      <FieldNote id={id} label={errorName ?? label} error={error} hint={hint} />
    </div>
  );
}

export function TextArea({ label, errorName, error, hint, ...props }:
  React.TextareaHTMLAttributes<HTMLTextAreaElement> & { label: string; errorName?: string; error?: string; hint?: string }) {
  const id = props.id ?? props.name!;
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">{label}</label>
      <textarea
        id={id}
        aria-invalid={!!error}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        className={`${FIELD} ${error ? "border-danger" : "border-line"}`}
        {...props}
      />
      <FieldNote id={id} label={errorName ?? label} error={error} hint={hint} />
    </div>
  );
}

export function SelectField({ label, errorName, error, hint, children, ...props }:
  React.SelectHTMLAttributes<HTMLSelectElement> & { label: string; errorName?: string; error?: string; hint?: string }) {
  const id = props.id ?? props.name!;
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-semibold">{label}</label>
      <select
        id={id}
        aria-invalid={!!error}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        className={`${FIELD} ${error ? "border-danger" : "border-line"}`}
        {...props}
      >
        {children}
      </select>
      <FieldNote id={id} label={errorName ?? label} error={error} hint={hint} />
    </div>
  );
}
