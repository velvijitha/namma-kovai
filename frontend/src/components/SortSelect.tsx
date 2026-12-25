import { useState } from "react";
import { useSearchParams } from "react-router";
import type { PlaceFilter } from "../api/endpoints";
import type { PlaceSort } from "../api/types";
import { askForLocation, useHere } from "../lib/location";

const LABELS: Record<Exclude<PlaceSort, "SUGGESTED">, string> = {
  NEAREST: "Nearest to me",
  RATING: "Best reviewed",
  NAME: "Name, A to Z",
  NEWEST: "Newly added",
};

/**
 * The chosen order, read from the address bar like the filters. "Nearest" needs the reader's
 * location, so a shared link with it shows the usual order until they press it themselves.
 */
export function useSort(): { sort: PlaceSort | undefined; sortFilter: PlaceFilter } {
  const [params] = useSearchParams();
  const here = useHere();
  const wanted = params.get("sort") as Exclude<PlaceSort, "SUGGESTED"> | null;
  if (!wanted || !(wanted in LABELS) || (wanted === "NEAREST" && !here)) {
    return { sort: undefined, sortFilter: {} };
  }
  return { sort: wanted, sortFilter: wanted === "NEAREST" ? { sort: wanted, ...here } : { sort: wanted } };
}

/** @param first what the usual order is called, e.g. "Best match" on the search page */
export function SortSelect({ first, reviewed }: { first: string; reviewed: boolean }) {
  const [, setParams] = useSearchParams();
  const { sort } = useSort();
  const here = useHere();
  const [state, setState] = useState<{ asking?: boolean; problem?: string }>({});

  const choose = async (value: string) => {
    if (value === "NEAREST" && !here) {
      setState({ asking: true });
      try {
        await askForLocation();
      } catch (error) {
        setState({ problem: (error as Error).message });
        return;
      }
    }
    setState({});
    setParams((params) => {
      const next = new URLSearchParams(params);
      if (value) {
        next.set("sort", value);
      } else {
        next.delete("sort");
      }
      return next;
    }, { replace: true });
  };

  // Without any review, "Best reviewed" would change nothing, so it is only offered once there is one.
  const choices = (Object.keys(LABELS) as (keyof typeof LABELS)[]).filter((key) => key !== "RATING" || reviewed);
  return (
    <div className="flex flex-col items-end gap-1.5">
      <label className="flex items-center gap-2 text-sm text-muted">
        <span>{state.asking ? "Finding you..." : "Sort"}</span>
        <select value={sort ?? ""} disabled={state.asking} onChange={(event) => void choose(event.target.value)} aria-label="Sort by"
          className="rounded-md border border-line bg-surface px-3 py-2 text-sm text-ink outline-none focus:border-link disabled:opacity-60">
          <option value="">{first}</option>
          {choices.map((key) => <option key={key} value={key}>{LABELS[key]}</option>)}
        </select>
      </label>
      {state.problem && <p role="alert" className="max-w-xs text-right text-[13px] text-danger">{state.problem}</p>}
    </div>
  );
}

/** Said once above a list by distance, because a missing place would otherwise look like a mistake. */
export function NearestNote() {
  const { sort } = useSort();
  return sort === "NEAREST"
    ? <p className="text-sm text-muted">In a straight line from where you are now. Places without a map pin are left out.</p>
    : null;
}
