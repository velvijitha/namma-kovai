import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { CalendarDays, Clock, MapPin, PencilLine, ShieldCheck, Ticket, Users } from "lucide-react";
import { Link, useParams, useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import { getEvent, listCategories, listEvents } from "../api/endpoints";
import type { EventPage as Event } from "../api/types";
import { EventList, EventListSkeleton } from "../components/EventCard";
import { Photo, PhotoCredit } from "../components/Photo";
import { Button, ButtonLink, Chip, ExternalLink, Notice, PageTitle, Spinner, TrustBadge } from "../components/ui";
import { eventExample } from "../content/pictures";
import { date, eventDates, isWebAddress, verificationLabel } from "../lib/format";
import { NotFoundPage } from "./NotFoundPage";

const PAGE_SIZE = 12;

const CHECK_FIRST = "Dates, fees and deadlines can change. Always confirm on the organiser's own page before you register or travel.";

/** "Events & Hackathons": upcoming (soonest first) or past events. */
export function EventsPage() {
  const [params, setParams] = useSearchParams();
  const past = params.get("when") === "past";
  const category = params.get("category") ?? undefined;
  const categories = useQuery({ queryKey: ["categories", "EVENTS"], queryFn: () => listCategories({ section: "EVENTS" }) });
  const events = useInfiniteQuery({
    queryKey: ["events", { past, category }],
    refetchInterval: 5 * 60_000,
    queryFn: ({ pageParam }) => listEvents({ when: past ? "PAST" : "UPCOMING", category, page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  });
  const items = events.data?.pages.flatMap((page) => page.items) ?? [];
  const set = (next: { past?: boolean; category?: string }) => {
    const search = new URLSearchParams();
    if (next.past) {
      search.set("when", "past");
    }
    if (next.category) {
      search.set("category", next.category);
    }
    setParams(search, { replace: true });
  };
  // The counts are of upcoming events, so they only make sense on the "Upcoming" tab.
  const withEvents = (categories.data ?? []).filter((item) => item.count > 0 || item.slug === category);

  return (
    <div className="page-width space-y-8 py-8 sm:py-12">
      <title>Events and hackathons in Coimbatore – namma kovai</title>
      <PageTitle title="Events & Hackathons" subtitle="College fests, hackathons, symposiums, meetups and conferences around Coimbatore."
        photos={["hackathon-1", "concert-1", "conference-2"]} />
      <Notice tone="warning">{CHECK_FIRST}</Notice>
      <div className="space-y-3">
        <div className="flex gap-2" role="group" aria-label="When">
          <Chip active={!past} onClick={() => set({ category })}>Upcoming</Chip>
          <Chip active={past} onClick={() => set({ past: true, category })}>Past</Chip>
        </div>
        {withEvents.length > 0 && (
          <div className="no-scrollbar -mx-4 flex gap-2 overflow-x-auto px-4 pb-1" role="group" aria-label="Kind of event">
            <Chip active={!category} onClick={() => set({ past })}>All</Chip>
            {withEvents.map((item) => (
              <Chip key={item.slug} active={category === item.slug} count={past ? undefined : item.count}
                onClick={() => set({ past, category: category === item.slug ? undefined : item.slug })}>
                {item.name}
              </Chip>
            ))}
          </div>
        )}
      </div>
      {events.isError && <Notice tone="error">Could not load the events. Please try again in a minute.</Notice>}
      {!events.isPending && !events.isError && items.length === 0 && (
        <Notice>{past ? "No past events here yet." : "No upcoming events of this kind yet."}</Notice>
      )}
      {events.isPending ? <EventListSkeleton count={4} /> : items.length > 0 && <EventList events={items} />}
      {events.hasNextPage && (
        <div className="flex justify-center">
          <Button variant="light" onClick={() => events.fetchNextPage()} disabled={events.isFetchingNextPage}>
            {events.isFetchingNextPage ? "Loading..." : "Show more"}
          </Button>
        </div>
      )}
      <p className="text-[15px] text-muted">
        Organising something?{" "}
        <Link to="/suggest?add=event" className="font-semibold text-ink underline decoration-kovai decoration-2 underline-offset-4">Suggest your event</Link>{" "}
        with a link to its official page.
      </p>
    </div>
  );
}

const MODE_TEXT = { IN_PERSON: "In person", ONLINE: "Online", HYBRID: "In person and online" } as const;

function Row({ icon: Icon, children }: { icon: typeof Clock; children: React.ReactNode }) {
  return (
    <p className="flex gap-3">
      <Icon aria-hidden className="mt-0.5 size-5 shrink-0 text-muted" />
      <span>{children}</span>
    </p>
  );
}

function EventFacts({ event }: { event: Event }) {
  const label = verificationLabel(event.verification);
  return (
    <aside className="space-y-6 lg:sticky lg:top-24">
      <div className="space-y-3 border-t border-line pt-4 text-sm">
        <Row icon={CalendarDays}>
          <span className="font-semibold">{eventDates(event)}</span>
          {event.dateNote && <span className="block text-muted">{event.dateNote}</span>}
          {!event.startTime && <span className="block text-muted">Times not announced yet.</span>}
        </Row>
        {(event.venue || event.venueName || event.locality) && (
          <Row icon={MapPin}>
            {event.venue
              ? <Link to={`/p/${event.venue.slug}`} className="text-link hover:underline">{event.venue.name}</Link>
              : event.venueName}
            {event.locality && (
              <span className="block"><Link to={`/areas/${event.locality.slug}`} className="text-link hover:underline">{event.locality.name}</Link></span>
            )}
          </Row>
        )}
        {event.mode && <Row icon={Users}>{MODE_TEXT[event.mode]}{event.audience && ` · ${event.audience}`}</Row>}
        {!event.mode && event.audience && <Row icon={Users}>{event.audience}</Row>}
        {event.priceNote && <Row icon={Ticket}>{event.priceNote}</Row>}
        {event.registrationDeadline && <Row icon={Clock}>Register by {date(event.registrationDeadline)}</Row>}
        {event.registrationUrl && (
          <ButtonLink href={event.registrationUrl} variant="dark" className="w-full">Register on the organiser's page</ButtonLink>
        )}
        {event.organizerName && (
          <p className="text-muted">
            Organised by {event.organizerUrl ? <ExternalLink href={event.organizerUrl}>{event.organizerName}</ExternalLink> : event.organizerName}
          </p>
        )}
      </div>
      <div className="space-y-3 border-t border-line pt-4 text-sm">
        <h2 className="flex items-center gap-2 font-board text-2xl">
          <ShieldCheck aria-hidden className={`size-5 ${event.verification === "NEEDS_VERIFICATION" ? "text-warn" : "text-link"}`} />
          {label.text}
        </h2>
        <p className="text-muted">{CHECK_FIRST}</p>
        <p className="text-muted">
          {event.checkedOn && <>Checked on {date(event.checkedOn)}. </>}
          Source: {isWebAddress(event.sourceUrl)
            ? <ExternalLink href={event.sourceUrl}>{new URL(event.sourceUrl).hostname}</ExternalLink>
            : event.sourceUrl}
        </p>
        <Link to={`/suggest?event=${encodeURIComponent(event.slug)}`} className="inline-flex items-center gap-1.5 font-semibold text-link hover:underline">
          <PencilLine aria-hidden className="size-4" /> Suggest a correction
        </Link>
      </div>
    </aside>
  );
}

export function EventPage() {
  const { slug = "" } = useParams();
  const event = useQuery({ queryKey: ["event", slug], queryFn: () => getEvent(slug) });

  if (event.isPending) {
    return <div className="page-width py-10"><Spinner /></div>;
  }
  if (event.isError) {
    return toProblem(event.error).status === 404
      ? <NotFoundPage />
      : <div className="page-width py-10"><Notice tone="error">This event could not be loaded. Please try again.</Notice></div>;
  }
  const data = event.data;
  const picture = eventExample(data);
  return (
    <article className="page-width space-y-8 py-6 sm:py-8">
      <title>{`${data.title} – namma kovai`}</title>
      <nav aria-label="Breadcrumb" className="text-sm text-muted">
        <Link to="/events" className="hover:text-ink hover:underline">Events & Hackathons</Link>
        <span aria-hidden> / </span>
        <Link to={`/events?category=${data.category.slug}`} className="hover:text-ink hover:underline">{data.category.name}</Link>
      </nav>
      <div className="grid gap-10 lg:grid-cols-[1fr_360px]">
        <div className="space-y-6">
          <header className="space-y-3">
            <p className="text-sm font-semibold uppercase tracking-wider text-kovai">{data.category.name}</p>
            <h1 className="font-board text-[40px] leading-[0.95] sm:text-6xl">{data.title}</h1>
            <div className="flex flex-wrap gap-2">
              {data.status === "POSTPONED" && <span className="rounded-sm bg-surface px-2.5 py-1 text-xs font-semibold text-danger">Postponed</span>}
              {data.status === "CANCELLED" && <span className="rounded-sm bg-surface px-2.5 py-1 text-xs font-semibold text-danger">Cancelled</span>}
              <TrustBadge verification={data.verification} />
            </div>
          </header>
          <p className="max-w-2xl text-lg leading-relaxed">{data.summary}</p>
          {data.description && <p className="max-w-2xl whitespace-pre-line leading-relaxed text-ink/85">{data.description}</p>}
          {picture && (
            <figure className="max-w-2xl pt-2">
              <Photo picture={picture} label={false} className="aspect-[16/9] rounded-2xl" />
              <figcaption className="mt-2 text-xs text-muted">
                Not from this event: a picture of {picture.alt.charAt(0).toLowerCase() + picture.alt.slice(1)}. <PhotoCredit picture={picture} />
              </figcaption>
            </figure>
          )}
        </div>
        <EventFacts event={data} />
      </div>
    </article>
  );
}
