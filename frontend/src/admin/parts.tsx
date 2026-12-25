import { useMutation, useQueryClient } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import type { Page, Verification } from "../api/types";
import { Button, Chip, Notice } from "../components/ui";

/** Everything the dashboard loads is stored under "me", so logging out removes it from memory too. */
export const adminKey = (...parts: unknown[]) => ["me", "admin", ...parts];

/** A change made here can show on any page of the site, so every list is asked for again afterwards. */
export function useChange<Input, Output>(change: (input: Input) => Promise<Output>, onDone?: (output: Output) => void) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: change,
    onSuccess: (output) => {
      onDone?.(output);
      void queryClient.invalidateQueries();
    },
  });
}

/**
 * The version number to send with an edit. Publishing or adding hours also raises the number, and that
 * is no conflict. But when the CONTENT is no longer what this form was opened with, someone else saved
 * in between: then the old number is sent, and the backend refuses instead of overwriting their work.
 */
export function safeVersion<T extends { version: number }>(opened: T, latest: T, content: (item: T) => unknown): number {
  return JSON.stringify(content(opened)) === JSON.stringify(content(latest)) ? latest.version : opened.version;
}

/** What went wrong, in one line. Messages about single fields are shown at the field instead. */
export function Problem({ error }: { error: unknown }) {
  if (!error) {
    return null;
  }
  const problem = toProblem(error);
  return <Notice tone="error">{Object.keys(problem.fields).length ? "Not saved yet. Please check the marked fields." : problem.message}</Notice>;
}

export function AdminTitle({ title, children, actions }: { title: string; children?: ReactNode; actions?: ReactNode }) {
  return (
    <header className="flex flex-wrap items-end justify-between gap-4">
      <title>{`${title} – admin – namma kovai`}</title>
      <div>
        <h1 className="font-board text-4xl leading-none sm:text-5xl">{title}</h1>
        {children && <p className="mt-2 max-w-2xl text-[15px] text-muted">{children}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </header>
  );
}

const STATUS_LOOK: Record<string, { text: string; style: string }> = {
  DRAFT: { text: "Draft", style: "bg-tint text-warn" },
  ACTIVE: { text: "Published", style: "bg-tint text-link" },
  PUBLISHED: { text: "Published", style: "bg-tint text-link" },
  POSTPONED: { text: "Postponed", style: "bg-tint text-warn" },
  CANCELLED: { text: "Cancelled", style: "bg-tint text-danger" },
  ARCHIVED: { text: "Archived", style: "bg-tint text-muted" },
  HIDDEN: { text: "Hidden", style: "bg-tint text-danger" },
  VISIBLE: { text: "Visible", style: "bg-tint text-link" },
};

export function Status({ status }: { status: string }) {
  const look = STATUS_LOOK[status] ?? { text: status, style: "bg-tint text-muted" };
  return <span className={`inline-block whitespace-nowrap rounded-md px-2 py-0.5 text-xs font-semibold ${look.style}`}>{look.text}</span>;
}

export const VERIFICATION: { value: Verification; label: string }[] = [
  { value: "NEEDS_VERIFICATION", label: "Needs verification" },
  { value: "PLATFORM_CONFIRMED", label: "Platform-confirmed" },
  { value: "VERIFIED", label: "Verified" },
];

/** Filters live in the web address, so the back button and a reload keep them. A new filter starts at page 1. */
export function useFilters() {
  const [params, setParams] = useSearchParams();
  const page = Math.max(0, (Number(params.get("page")) || 1) - 1);
  const change = (name: string, value: string | undefined) =>
    setParams((old) => {
      const next = new URLSearchParams(old);
      next.delete("page");
      if (value) {
        next.set(name, value);
      } else {
        next.delete(name);
      }
      return next;
    }, { replace: true });
  const goTo = (index: number) => setParams((old) => {
    const next = new URLSearchParams(old);
    if (index > 0) {
      next.set("page", String(index + 1));
    } else {
      next.delete("page");
    }
    return next;
  });
  return { read: (name: string) => params.get(name) ?? undefined, change, page, goTo };
}

export function Choice({ label, options, value, onChange }: {
  label: string;
  options: { value: string | undefined; label: string; count?: number }[];
  value: string | undefined;
  onChange: (value: string | undefined) => void;
}) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-2">
      {options.map((option) => (
        <Chip key={option.label} active={value === option.value} onClick={() => onChange(option.value)} count={option.count}>{option.label}</Chip>
      ))}
    </div>
  );
}

export function Pager({ data, goTo }: { data: Page<unknown>; goTo: (page: number) => void }) {
  if (data.totalPages <= 1) {
    return null;
  }
  return (
    <nav aria-label="Pages" className="flex items-center justify-between gap-4 pt-2 text-sm text-muted">
      <Button variant="light" disabled={data.page === 0} onClick={() => goTo(data.page - 1)}>Previous</Button>
      <span>Page {data.page + 1} of {data.totalPages}</span>
      <Button variant="light" disabled={data.page + 1 >= data.totalPages} onClick={() => goTo(data.page + 1)}>Next</Button>
    </nav>
  );
}

export const number = (value: number) => value.toLocaleString("en-IN");
export const plural = (count: number, one: string, many = `${one}s`) => `${number(count)} ${count === 1 ? one : many}`;
/** An empty field means "not known", which the backend stores as null. */
export const orNull = (text: string) => text.trim() || null;
