import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Link } from "react-router";
import { toProblem } from "../api/client";
import { Notice, Spinner } from "../components/ui";
import { listLog, type LogEntity, type LogEntry } from "./api";
import { adminKey, AdminTitle, Choice, Pager, plural, useFilters } from "./parts";

const ENTITY: Record<LogEntity, string> = {
  PLACE: "place", PLACE_IMAGE: "photo", EVENT: "event", REVIEW: "review", SUBMISSION: "suggestion", USER: "member",
};

const moment = new Intl.DateTimeFormat("en-IN", {
  day: "numeric", month: "short", year: "numeric", hour: "numeric", minute: "2-digit", timeZone: "Asia/Kolkata",
});

/** {details: {name: "X"}} becomes {"details.name": "X"}, so two versions can be compared field by field. */
function flatten(value: unknown, path = "", into: Record<string, string> = {}): Record<string, string> {
  if (value && typeof value === "object" && !Array.isArray(value)) {
    for (const [key, inner] of Object.entries(value)) {
      flatten(inner, path ? `${path}.${key}` : key, into);
    }
  } else if (value !== null && value !== undefined && path) {
    into[path] = Array.isArray(value) ? JSON.stringify(value) : String(value);
  }
  return into;
}

/** Goes up with every save, or repeats another field, so it says nothing. */
const NOISE = ["version", "event.status"];

/** Only the fields that differ. */
export function differences(before: unknown, after: unknown): { field: string; from?: string; to?: string }[] {
  const old = flatten(before);
  const now = flatten(after);
  return [...new Set([...Object.keys(old), ...Object.keys(now)])]
    .filter((field) => !NOISE.includes(field) && old[field] !== now[field])
    .map((field) => ({ field, from: old[field], to: now[field] }));
}

function nameOf(entry: LogEntry): string | null {
  const fields = { ...flatten(entry.before), ...flatten(entry.after) };
  return fields["details.name"] ?? fields["event.title"] ?? fields.placeName ?? fields["place.name"] ?? fields.eventTitle ?? fields.name ?? fields.title ?? fields.altText ?? null;
}

function Entry({ entry }: { entry: LogEntry }) {
  const changes = differences(entry.before, entry.after);
  const name = nameOf(entry);
  const page = entry.entityType === "PLACE" ? `/admin/places/${entry.entityId}` : entry.entityType === "EVENT" ? `/admin/events/${entry.entityId}` : null;
  return (
    <li className="border-b border-line py-3.5">
      <p className="text-sm text-muted">{moment.format(new Date(entry.createdAt))} · {entry.actorName ?? "The system"}</p>
      <p className="mt-0.5 break-words">
        {entry.action.charAt(0) + entry.action.slice(1).toLowerCase().replaceAll("_", " ")} {ENTITY[entry.entityType]}{" "}
        {page ? <Link to={page} className="font-semibold hover:underline">{name ?? `number ${entry.entityId}`}</Link> : <span className="font-semibold">{name ?? `number ${entry.entityId}`}</span>}
      </p>
      {changes.length > 0 && (
        <details className="mt-1">
          <summary className="cursor-pointer text-sm text-link">{plural(changes.length, "field")}</summary>
          <dl className="mt-2 space-y-2 text-sm">
            {changes.map(({ field, from, to }) => (
              <div key={field} className="grid gap-x-4 sm:grid-cols-[190px_minmax(0,1fr)]">
                <dt className="break-words text-muted">{field}</dt>
                <dd className="min-w-0 break-words">
                  {from !== undefined && <del className="text-muted">{from}</del>}{from !== undefined && to !== undefined && " "}
                  {to !== undefined && <ins className="no-underline">{to}</ins>}
                </dd>
              </div>
            ))}
          </dl>
        </details>
      )}
    </li>
  );
}

export function LogPage() {
  const { read, change, page, goTo } = useFilters();
  const kind = read("kind");
  const log = useQuery({ queryKey: adminKey("log", kind, page), queryFn: () => listLog(kind, page), placeholderData: keepPreviousData });
  return (
    <>
      <AdminTitle title="Change log">Who changed what, and when. Nobody can edit or delete these lines, administrators included.</AdminTitle>
      <Choice label="What was changed" value={kind} onChange={(value) => change("kind", value)} options={[
        { value: undefined, label: "Everything" }, { value: "PLACE", label: "Places" }, { value: "PLACE_IMAGE", label: "Photos" }, { value: "EVENT", label: "Events" },
        { value: "REVIEW", label: "Reviews" }, { value: "SUBMISSION", label: "Suggestions" }, { value: "USER", label: "Members" },
      ]} />
      {log.isPending && <Spinner />}
      {log.isError && <Notice tone="error">{toProblem(log.error).message}</Notice>}
      {log.data && (log.data.items.length === 0 ? <p className="border-t border-line pt-6 text-muted">No changes yet.</p> : (
        <section className={log.isPlaceholderData ? "opacity-60" : ""}>
          <p className="mb-2 text-sm text-muted">{plural(log.data.totalItems, "change")}, newest first</p>
          <ul className="border-t border-line">{log.data.items.map((entry) => <Entry key={entry.id} entry={entry} />)}</ul>
          <Pager data={log.data} goTo={goTo} />
        </section>
      ))}
    </>
  );
}
