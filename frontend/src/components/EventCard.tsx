import { Link } from "react-router";
import type { EventCard as Event } from "../api/types";
import { eventExample } from "../content/pictures";
import { calendarLeaf, eventDates } from "../lib/format";
import { Photo } from "./Photo";

const STATUS_TEXT = { POSTPONED: "Postponed", CANCELLED: "Cancelled" } as const;

/**
 * One event as a line in a dated list: the day in big red numbers, what it is, when and where,
 * and a small picture on the right. Lists of events read like a notice board, not a shop window.
 */
export function EventRow({ event }: { event: Event }) {
  const leaf = calendarLeaf(event.startDate);
  const where = event.venue?.name ?? event.venueName ?? event.locality?.name;
  return (
    <li className="border-b border-line">
      <Link to={`/events/${event.slug}`} className="group flex items-center gap-4 py-4 sm:gap-6">
        <div className="w-12 shrink-0 text-center sm:w-14">
          <span className="block font-board text-[34px] leading-none text-kovai sm:text-[40px]">{leaf.day}</span>
          <span className="text-xs font-semibold uppercase tracking-wider text-muted">{leaf.month}</span>
        </div>
        <div className="min-w-0 flex-1">
          <p className="text-[13px] text-muted">{event.category.name}</p>
          <h3 className="mt-0.5 line-clamp-2 font-board text-xl leading-tight decoration-kovai decoration-2 underline-offset-4 group-hover:underline sm:text-2xl">
            {event.title}
          </h3>
          <p className="mt-1 line-clamp-1 text-sm text-muted">
            {eventDates(event)}{where && ` · ${where}`}
          </p>
          {event.status !== "PUBLISHED" && <p className="mt-1 text-sm font-semibold text-danger">{STATUS_TEXT[event.status]}</p>}
        </div>
        <Photo picture={eventExample(event)} label={false} className="hidden aspect-[4/3] w-36 shrink-0 rounded-sm sm:block" />
      </Link>
    </li>
  );
}

export function EventList({ events }: { events: Event[] }) {
  return (
    <ul className="border-t border-line">
      {events.map((event) => <EventRow key={event.id} event={event} />)}
    </ul>
  );
}

export function EventListSkeleton({ count = 3 }: { count?: number }) {
  return (
    <div aria-hidden className="border-t border-line">
      {Array.from({ length: count }, (_, index) => (
        <div key={index} className="flex gap-6 border-b border-line py-4">
          <div className="h-12 w-14 animate-pulse rounded bg-surface" />
          <div className="flex-1 space-y-2"><div className="h-4 w-1/3 rounded bg-surface" /><div className="h-5 w-2/3 rounded bg-surface" /></div>
        </div>
      ))}
    </div>
  );
}
