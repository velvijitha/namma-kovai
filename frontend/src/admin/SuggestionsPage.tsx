import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { toProblem } from "../api/client";
import type { Submission, SubmissionType } from "../api/types";
import { Button, ButtonLink, ExternalLink, Notice, Spinner, TextArea } from "../components/ui";
import { date, isWebAddress } from "../lib/format";
import { decide, listSubmissions, type AdminSubmission } from "./api";
import { adminKey, AdminTitle, Choice, Pager, plural, Problem, useChange, useFilters } from "./parts";

const KIND: Record<SubmissionType, string> = {
  PLACE_CORRECTION: "Correction to a place",
  EVENT_CORRECTION: "Correction to an event",
  NEW_LISTING: "New place",
  NEW_EVENT: "New event",
};

/** Where the change itself is made. Approving only answers the visitor; it never edits a page by itself. */
function editLink(suggestion: AdminSubmission): { to: string; label: string } | null {
  switch (suggestion.type) {
    case "PLACE_CORRECTION":
      return suggestion.placeId ? { to: `/admin/places/${suggestion.placeId}`, label: "Open the place" } : null;
    case "EVENT_CORRECTION":
      return suggestion.eventId ? { to: `/admin/events/${suggestion.eventId}`, label: "Open the event" } : null;
    case "NEW_LISTING":
      return { to: `/admin/places/new?suggestion=${suggestion.id}`, label: "Create the place" };
    default:
      return { to: `/admin/events/new?suggestion=${suggestion.id}`, label: "Create the event" };
  }
}

function subject(suggestion: AdminSubmission): string {
  const { details, place, eventTitle, placeId, eventId } = suggestion;
  return details.name ?? place?.name ?? eventTitle ?? (placeId || eventId ? "An entry visitors cannot see any more" : "An entry that no longer exists");
}

function Suggestion({ suggestion }: { suggestion: AdminSubmission }) {
  const [note, setNote] = useState("");
  const change = useChange((decision: "approve" | "reject") => decide(suggestion.id, decision, note.trim()));
  const { details } = suggestion;
  const link = editLink(suggestion);
  const fields = change.isError ? toProblem(change.error).fields : {};

  return (
    <li className="grid gap-6 border-b border-line py-7 lg:grid-cols-[minmax(0,1fr)_330px]">
      <div className="min-w-0 space-y-3">
        <p className="text-sm text-muted">{KIND[suggestion.type]} · sent {date(suggestion.createdAt)}</p>
        <h2 className="font-board text-2xl leading-tight">{subject(suggestion)}</h2>
        {(details.categoryName || details.area) && (
          <p className="text-sm text-muted">{[details.categoryName, details.area].filter(Boolean).join(" · ")}</p>
        )}
        <p className="whitespace-pre-line break-words">{details.message}</p>
        {isWebAddress(details.evidenceUrl) && (
          <p className="break-all text-sm">Proof: <ExternalLink href={details.evidenceUrl}>{details.evidenceUrl}</ExternalLink></p>
        )}
      </div>
      {suggestion.status === "PENDING" ? (
        <div className="space-y-3">
          {link && <ButtonLink to={link.to} className="w-full">{link.label}</ButtonLink>}
          <TextArea label="Answer to the visitor" id={`note-${suggestion.id}`} name="note" rows={3} maxLength={500} value={note}
            onChange={(event) => setNote(event.target.value)} error={fields.note} hint="Optional. They read it under My suggestions." />
          <Problem error={change.error} />
          <div className="grid grid-cols-2 gap-2">
            <Button disabled={change.isPending} onClick={() => change.mutate("approve")}>Approve</Button>
            <Button variant="light" disabled={change.isPending} onClick={() => change.mutate("reject")}>Reject</Button>
          </div>
        </div>
      ) : (
        <div className="space-y-2 text-sm">
          <p className="font-semibold">{suggestion.status === "APPROVED" ? "Approved" : "Rejected"}{suggestion.reviewedAt && ` on ${date(suggestion.reviewedAt)}`}</p>
          <p className="text-muted">{suggestion.reviewerNote ?? "Without an answer."}</p>
          {suggestion.placeId && <Link to={`/admin/places/${suggestion.placeId}`} className="text-link hover:underline">Open the place</Link>}
          {suggestion.eventId && <Link to={`/admin/events/${suggestion.eventId}`} className="text-link hover:underline">Open the event</Link>}
        </div>
      )}
    </li>
  );
}

export function SuggestionsPage() {
  const { read, change, page, goTo } = useFilters();
  const status = (["APPROVED", "REJECTED"].find((value) => value === read("status")) ?? "PENDING") as Submission["status"];
  const suggestions = useQuery({ queryKey: adminKey("suggestions", status, page), queryFn: () => listSubmissions(status, page) });
  return (
    <>
      <AdminTitle title="Suggestions">
        Check the proof first, then change the place or event, then approve. Approving tells the visitor it is done; it does not change a page by itself.
      </AdminTitle>
      <Choice label="Which suggestions" value={status} onChange={(value) => change("status", value === "PENDING" ? undefined : value)} options={[
        { value: "PENDING", label: "Waiting" }, { value: "APPROVED", label: "Approved" }, { value: "REJECTED", label: "Rejected" },
      ]} />
      {suggestions.isPending && <Spinner />}
      {suggestions.isError && <Notice tone="error">{toProblem(suggestions.error).message}</Notice>}
      {suggestions.data && (suggestions.data.items.length === 0
        ? <p className="border-t border-line pt-6 text-muted">{status === "PENDING" ? "Nothing is waiting. Well done." : "None yet."}</p>
        : (
          <section>
            <p className="text-sm text-muted">{plural(suggestions.data.totalItems, "suggestion")}{status === "PENDING" && ", oldest first"}</p>
            <ul>{suggestions.data.items.map((suggestion) => <Suggestion key={suggestion.id} suggestion={suggestion} />)}</ul>
            <Pager data={suggestions.data} goTo={goTo} />
          </section>
        ))}
    </>
  );
}
