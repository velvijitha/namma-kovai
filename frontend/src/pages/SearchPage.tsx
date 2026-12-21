import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { useSearchParams } from "react-router";
import { listEvents, listPlaces } from "../api/endpoints";
import { EventList } from "../components/EventCard";
import { PlaceGrid, PlaceGridSkeleton } from "../components/PlaceCard";
import { Button, Chip, Notice, SectionHeading } from "../components/ui";
import { SECTIONS } from "../content/sections";

const PAGE_SIZE = 24;

/** One search box for everything: places of every section, upcoming events and past events. */
export function SearchPage() {
  const [params, setParams] = useSearchParams();
  const query = (params.get("q") ?? "").trim();
  const section = SECTIONS.find((info) => info.section === params.get("section"))?.section;
  const places = useInfiniteQuery({
    queryKey: ["search", "places", query, section],
    queryFn: ({ pageParam }) => listPlaces({ q: query, section, page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    enabled: query.length > 0,
  });
  const upcoming = useQuery({
    queryKey: ["search", "events", query],
    queryFn: () => listEvents({ q: query, size: 12 }),
    enabled: query.length > 0 && !section,
  });
  const past = useQuery({
    queryKey: ["search", "past-events", query],
    queryFn: () => listEvents({ q: query, when: "PAST", size: 6 }),
    enabled: query.length > 0 && !section,
  });
  const items = places.data?.pages.flatMap((page) => page.items) ?? [];
  const placeTotal = places.data?.pages[0]?.totalItems;
  const nothing = placeTotal === 0 && (section || (upcoming.data?.totalItems === 0 && past.data?.totalItems === 0));
  const choose = (next?: string) => setParams(next ? { q: query, section: next } : { q: query }, { replace: true });

  return (
    <div className="page-width space-y-10 py-8 sm:py-12">
      <title>{query ? `${query} – search – namma kovai` : "Search – namma kovai"}</title>
      <h1 className="font-board text-[40px] leading-none sm:text-5xl">{query ? <>Results for <span className="text-kovai">“{query}”</span></> : "Search"}</h1>
      {!query && <Notice>Type a place, a dish, a college, a course, an event or an area into the search box above.</Notice>}
      {query && (
        <>
          <div className="no-scrollbar -mx-4 flex gap-2 overflow-x-auto px-4 pb-1" role="group" aria-label="Search in">
            <Chip active={!section} onClick={() => choose()}>Everything</Chip>
            {SECTIONS.map((info) => (
              <Chip key={info.section} active={section === info.section} onClick={() => choose(info.section)}>{info.title}</Chip>
            ))}
          </div>
          {(places.isError || upcoming.isError) && <Notice tone="error">The search did not work. Please try again.</Notice>}
          {nothing && <Notice>Nothing found for "{query}". Try a shorter word, or an area like "Peelamedu".</Notice>}
          {!section && upcoming.data && upcoming.data.items.length > 0 && (
            <section>
              <SectionHeading title={`Upcoming events (${upcoming.data.totalItems})`} />
              <EventList events={upcoming.data.items} />
            </section>
          )}
          {places.isPending && <PlaceGridSkeleton count={3} />}
          {items.length > 0 && (
            <section>
              <SectionHeading title={`Listings (${placeTotal})`} />
              <PlaceGrid places={items} />
              {places.hasNextPage && (
                <div className="mt-10 flex justify-center">
                  <Button variant="light" onClick={() => places.fetchNextPage()} disabled={places.isFetchingNextPage}>
                    {places.isFetchingNextPage ? "Loading..." : "Show more"}
                  </Button>
                </div>
              )}
            </section>
          )}
          {!section && past.data && past.data.items.length > 0 && (
            <section>
              <SectionHeading title={`Past events (${past.data.totalItems})`} />
              <EventList events={past.data.items} />
            </section>
          )}
        </>
      )}
    </div>
  );
}
