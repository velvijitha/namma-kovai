import { useInfiniteQuery, useQuery, useQueryClient } from "@tanstack/react-query";
import { useCallback, useEffect } from "react";
import { Link, useSearchParams } from "react-router";
import { didYouMean, listEvents, listPlaces, recordSearch } from "../api/endpoints";
import type { Section } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { EventList } from "../components/EventCard";
import { PlaceGrid, PlaceGridSkeleton } from "../components/PlaceCard";
import { NearestNote, SortSelect, useSort } from "../components/SortSelect";
import { Button, Chip, Notice, SectionHeading } from "../components/ui";
import { SECTIONS } from "../content/sections";

const PAGE_SIZE = 24;

/** With fewer results than this, a typing mistake is likely enough to ask. */
const FEW = 3;

/**
 * Everything found for one search. When nothing is found, it asks the backend for a better
 * spelling and shows the results of that instead (it then contains itself once more).
 */
function Found({ query, section, onFound, corrected = false }: {
  query: string;
  section?: Section;
  onFound: (query: string) => void;
  corrected?: boolean;
}) {
  const { sort, sortFilter } = useSort();
  const places = useInfiniteQuery({
    queryKey: ["search", "places", query, section, sortFilter],
    queryFn: ({ pageParam }) => listPlaces({ q: query, section, ...sortFilter, page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  });
  const upcoming = useQuery({
    queryKey: ["search", "events", query],
    queryFn: () => listEvents({ q: query, size: 12 }),
    enabled: !section,
  });
  const past = useQuery({
    queryKey: ["search", "past-events", query],
    queryFn: () => listEvents({ q: query, when: "PAST", size: 6 }),
    enabled: !section,
  });
  const items = places.data?.pages.flatMap((page) => page.items) ?? [];
  const placeTotal = places.data?.pages[0]?.totalItems;
  const loaded = placeTotal !== undefined && (!!section || (upcoming.isSuccess && past.isSuccess));
  const total = (placeTotal ?? 0) + (upcoming.data?.totalItems ?? 0) + (past.data?.totalItems ?? 0);
  const spelling = useQuery({
    queryKey: ["search", "did-you-mean", query],
    queryFn: () => didYouMean(query),
    enabled: loaded && total < FEW && !corrected,
  });
  const better = spelling.data;

  // Only searches that found something are worth repeating.
  useEffect(() => {
    if (loaded && total > 0) {
      onFound(query);
    }
  }, [loaded, total, query, onFound]);

  if (places.isError || upcoming.isError) {
    return <Notice tone="error">The search did not work. Please try again.</Notice>;
  }
  if (loaded && total === 0) {
    if (spelling.isLoading) {
      return <PlaceGridSkeleton count={3} />;
    }
    if (better) {
      return (
        <>
          <Notice>Nothing found for “{query}”. These are the results for <strong className="text-ink">“{better}”</strong>.</Notice>
          <Found query={better} section={section} onFound={onFound} corrected />
        </>
      );
    }
    return <Notice>Nothing found for “{query}”{section && " in this section"}. Try fewer words, or an area like “Peelamedu”.</Notice>;
  }
  return (
    <>
      {better && (
        <p className="text-muted">
          Did you mean <Link to={`/search?q=${encodeURIComponent(better)}`} className="font-semibold text-link underline underline-offset-4">{better}</Link>?
        </p>
      )}
      {!section && upcoming.data && upcoming.data.items.length > 0 && (
        <section>
          <SectionHeading title={`Upcoming events (${upcoming.data.totalItems})`} />
          <EventList events={upcoming.data.items} />
        </section>
      )}
      {places.isPending && <PlaceGridSkeleton count={3} />}
      {(items.length > 0 || sort) && placeTotal !== undefined && (
        <section className="space-y-4">
          <SectionHeading title={`Places (${placeTotal})`} extra={<SortSelect first="Best match" reviewed={items.some((place) => place.reviewCount > 0)} />} />
          <NearestNote />
          <PlaceGrid places={items} />
          {places.hasNextPage && (
            <div className="flex justify-center pt-6">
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
  );
}

/** One search box for everything: places of every section, upcoming events and past events. */
export function SearchPage() {
  const [params, setParams] = useSearchParams();
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const query = (params.get("q") ?? "").trim().slice(0, 60);
  const section = SECTIONS.find((info) => info.section === params.get("section"))?.section;
  const choose = (next?: Section) => setParams((old) => {
    const changed = new URLSearchParams(old);
    if (next) {
      changed.set("section", next);
    } else {
      changed.delete("section");
    }
    return changed;
  }, { replace: true });

  // For logged-in readers the search box offers their last searches again.
  const loggedIn = !!user;
  const remember = useCallback((found: string) => {
    if (loggedIn) {
      recordSearch(found)
        .then(() => queryClient.invalidateQueries({ queryKey: ["me", "searches"] }))
        .catch(() => undefined); // Only a convenience: the results are there anyway.
    }
  }, [loggedIn, queryClient]);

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
          <Found query={query} section={section} onFound={remember} />
        </>
      )}
    </div>
  );
}
