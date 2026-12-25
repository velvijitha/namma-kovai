import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Link } from "react-router";
import { toProblem } from "../api/client";
import { ButtonLink, Notice, Spinner } from "../components/ui";
import { eventDates } from "../lib/format";
import { listEvents } from "./api";
import { adminKey, AdminTitle, Choice, Pager, plural, Status, useFilters } from "./parts";

/** "2026-12-23" in Coimbatore, to compare with the plain dates of events. */
const today = () => new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata" }).format(new Date());

export function EventsPage() {
  const { read, change, page, goTo } = useFilters();
  const status = read("status");
  const events = useQuery({ queryKey: adminKey("events", status, page), queryFn: () => listEvents(status, page), placeholderData: keepPreviousData });
  return (
    <>
      <AdminTitle title="Events" actions={<ButtonLink to="/admin/events/new" variant="dark">Add an event</ButtonLink>}>
        Published events leave the public list by themselves when they are over.
      </AdminTitle>
      <Choice label="Status" value={status} onChange={(value) => change("status", value)} options={[
        { value: undefined, label: "All" }, { value: "DRAFT", label: "Drafts" }, { value: "PUBLISHED", label: "Published" },
        { value: "POSTPONED", label: "Postponed" }, { value: "CANCELLED", label: "Cancelled" }, { value: "ARCHIVED", label: "Archived" },
      ]} />
      {events.isPending && <Spinner />}
      {events.isError && <Notice tone="error">{toProblem(events.error).message}</Notice>}
      {events.data && (events.data.items.length === 0 ? <p className="border-t border-line pt-6 text-muted">No events here.</p> : (
        <section>
          <p className="mb-2 text-sm text-muted">{plural(events.data.totalItems, "event")}, by date</p>
          <ul className="border-t border-line">
            {events.data.items.map(({ id, status: state, event }) => (
              <li key={id} className="border-b border-line">
                <Link to={`/admin/events/${id}`} className="group flex items-center justify-between gap-4 py-3">
                  <span className="min-w-0">
                    <span className="block truncate font-semibold group-hover:underline">{event.title}</span>
                    <span className="block text-sm text-muted">
                      {eventDates(event)}{(event.endDate ?? event.startDate) < today() && " · over"}
                    </span>
                  </span>
                  <Status status={state} />
                </Link>
              </li>
            ))}
          </ul>
          <Pager data={events.data} goTo={goTo} />
        </section>
      ))}
    </>
  );
}
