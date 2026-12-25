import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { Link, useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import { getFilterOptions, listAreas, listCategories, listCuisines, listPlaces, type PlaceFilter } from "../api/endpoints";
import type { Scope, Section, VegType } from "../api/types";
import { PlaceGrid, PlaceGridSkeleton, PlaceList, PlaceListSkeleton } from "../components/PlaceCard";
import { MapSearchChips, SectionGuide } from "../components/SectionGuide";
import { NearestNote, SortSelect, useSort } from "../components/SortSelect";
import { VegMark } from "../components/VegMark";
import { Button, Notice, PageTitle } from "../components/ui";
import type { SectionInfo } from "../content/sections";
import { price } from "../lib/format";

const PAGE_SIZE = 12;

/** Practical sections are shown as a compact list; a big photo of the tenth bank helps nobody. */
const COMPACT: Section[] = ["SERVICES", "TRANSPORT", "HEALTH"];

/** A number from the address bar, or nothing when it is not one of the choices. */
const oneOf = (value: string | null, choices: number[]) => choices.find((choice) => String(choice) === value);

const VEG_TYPES: VegType[] = ["VEG_AND_NON_VEG", "PURE_VEG"];

function FilterSelect({ label, value, onChange, options }: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  options: { value: string; label: string }[];
}) {
  return (
    <label className="block shrink-0">
      <span className="mb-1 hidden text-xs font-semibold uppercase tracking-wider text-muted lg:block">{label}</span>
      <select value={value} onChange={(event) => onChange(event.target.value)} aria-label={label}
        className={`w-full rounded-md border bg-surface px-3 py-2 text-sm outline-none focus:border-link ${value ? "border-ink text-ink" : "border-line text-muted"}`}>
        <option value="">{label}: all</option>
        {options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
      </select>
    </label>
  );
}

/**
 * One choice in the "kind of place" filter: a pill that scrolls sideways on a phone, and a plain
 * line in the side column on a wide screen, with a red bar beside the chosen one.
 */
function Choice({ active, onClick, count, children }: { active: boolean; onClick: () => void; count?: number; children: ReactNode }) {
  return (
    <button type="button" aria-pressed={active} onClick={onClick}
      className={`flex shrink-0 items-center justify-between gap-2 rounded-full border px-3.5 py-1.5 text-sm transition-colors lg:w-full lg:rounded-none lg:border-0 lg:border-l-[3px] lg:px-3 lg:py-1.5 lg:text-left lg:text-[15px] ${active
        ? "border-ink bg-ink text-page lg:border-kovai lg:bg-transparent lg:font-semibold lg:text-ink"
        : "border-line text-ink/85 hover:border-muted lg:border-transparent lg:text-muted lg:hover:text-ink"}`}>
      <span className="inline-flex items-center gap-1.5">{children}</span>
      {count !== undefined && <span className={`text-xs tabular-nums ${active ? "text-page/70 lg:text-muted" : "text-muted"}`}>{count}</span>}
    </button>
  );
}

function Group({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div role="group" aria-label={label}
      className="no-scrollbar -mx-4 flex gap-2 overflow-x-auto px-4 pb-1 sm:-mx-6 sm:px-6 lg:mx-0 lg:block lg:space-y-0.5 lg:overflow-visible lg:px-0">
      <p className="hidden pb-1 text-xs font-semibold uppercase tracking-wider text-muted lg:block">{label}</p>
      {children}
    </div>
  );
}

/** Reads the filters from the address bar, so a filtered list can be shared or bookmarked. */
function useFilters(info: SectionInfo) {
  const [params, setParams] = useSearchParams();
  const scope = params.get("scope");
  const veg = params.get("veg");
  const filter: PlaceFilter = {
    section: info.section,
    category: params.get("category") || undefined,
    area: params.get("area") || undefined,
    minRating: oneOf(params.get("rating"), [3, 4]),
  };
  if (info.section === "FOOD") {
    filter.cuisine = params.get("cuisine") || undefined;
    filter.veg = VEG_TYPES.find((type) => type === veg);
    filter.maxPrice = oneOf(params.get("price"), [1, 2, 3, 4]);
  }
  if (info.section === "VISIT") {
    filter.scope = scope === "CITY" || scope === "DISTRICT" ? (scope as Scope) : undefined;
    filter.hiddenGem = params.get("gem") === "true" || undefined;
  }
  const set = (key: string, value: string | undefined) => {
    const next = new URLSearchParams(params);
    if (value) {
      next.set(key, value);
    } else {
      next.delete(key);
    }
    setParams(next, { replace: true });
  };
  // The order is not a filter: it hides nothing, and "Clear filters" keeps it.
  const order = params.get("sort");
  const filtered = [...params.keys()].some((key) => key !== "sort");
  return { filter, set, filtered, clear: () => setParams(order ? { sort: order } : {}, { replace: true }) };
}

/** The three example photos beside each section's title. */
const STACKS: Record<SectionInfo["section"], string[]> = {
  FOOD: ["biryani-3", "dosa-2", "chicken65-3"],
  STAYS: ["room-1", "hotelpool-1", "lobby-1"],
  VISIT: ["gopuram-1", "waterfall-1", "tea-garden-1"],
  SHOPPING: ["saree-1", "jewellery-1", "vegetables-1"],
  EDUCATION: ["library-2", "lecture-1", "lab-1"],
  CAREERS: ["laptop-1", "workshop-1", "conference-1"],
  HEALTH: ["stethoscope-2", "pharmacy-1", "dental-1"],
  ENTERTAINMENT: ["cinema-1", "popcorn-1", "arcade-1"],
  SPORTS: ["turf-1", "gym-1", "cricket-1"],
  SERVICES: ["post-1", "coins-1", "petrol-1"],
  TRANSPORT: ["bus-1", "train-1", "auto-1"],
};

/** One section of the sitemap, e.g. "Hotels & Stays": filters beside the listings, then the guide text. */
export function SectionPage({ info }: { info: SectionInfo }) {
  const { filter, set, filtered, clear } = useFilters(info);
  const { sort, sortFilter } = useSort();
  const categories = useQuery({ queryKey: ["categories", info.section], queryFn: () => listCategories({ section: info.section }) });
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas });
  const cuisines = useQuery({ queryKey: ["cuisines"], queryFn: listCuisines, enabled: info.section === "FOOD" });
  const options = useQuery({ queryKey: ["filter-options", info.section], queryFn: () => getFilterOptions(info.section) });
  const reviewed = (options.data?.reviewed ?? 0) > 0;
  const places = useInfiniteQuery({
    queryKey: ["places", filter, sortFilter],
    queryFn: ({ pageParam }) => listPlaces({ ...filter, ...sortFilter, page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  });
  const items = places.data?.pages.flatMap((page) => page.items) ?? [];
  const total = places.data?.pages[0]?.totalItems;
  const listed = categories.data?.filter((category) => category.count > 0) ?? [];
  const notListed = categories.data?.filter((category) => category.count === 0) ?? [];
  // Sorted by distance, the places without a map pin are missing from the count.
  const listings = `${total} ${total === 1 ? "listing" : "listings"}${sort === "NEAREST" ? " with a map pin" : ""}`;
  const sectionEmpty = !filtered && !sort && total === 0;
  const badFilter = places.isError && toProblem(places.error).status === 400;
  const compact = COMPACT.includes(info.section);
  const columns = "sm:grid-cols-2 xl:grid-cols-3";

  return (
    <div className="page-width space-y-12 py-8 sm:py-12">
      <title>{`${info.title} in Coimbatore – namma kovai`}</title>
      <PageTitle title={info.title} subtitle={info.intro} photos={STACKS[info.section]}>
        <p className="text-sm text-muted">
          {total === undefined ? " "
            : filtered ? `${listings} ${total === 1 ? "matches" : "match"} your filters.`
              : total === 0 ? "No listings yet." : `${listings}.`}
          {total ? " Most are still marked “needs verification”: we know the name and the kind of place, but not yet the exact branch or whether it is open. Check before you go." : ""}
        </p>
      </PageTitle>

      {sectionEmpty && <SectionGuide section={info.section} />}

      {!sectionEmpty && (
        <div className="grid grid-cols-[minmax(0,1fr)] gap-8 lg:grid-cols-[220px_minmax(0,1fr)] lg:gap-12">
          <aside className="min-w-0 space-y-4 lg:space-y-6">
            {info.section === "FOOD" && (
              <Group label="Veg or non-veg">
                <Choice active={filter.veg === "VEG_AND_NON_VEG"} onClick={() => set("veg", filter.veg === "VEG_AND_NON_VEG" ? undefined : "VEG_AND_NON_VEG")}>
                  <VegMark type="VEG_AND_NON_VEG" /> Non-veg
                </Choice>
                <Choice active={filter.veg === "PURE_VEG"} onClick={() => set("veg", filter.veg === "PURE_VEG" ? undefined : "PURE_VEG")}>
                  <VegMark type="PURE_VEG" /> Pure veg
                </Choice>
              </Group>
            )}
            {info.section === "VISIT" && (
              <Group label="Where">
                <Choice active={filter.scope === "CITY"} onClick={() => set("scope", filter.scope === "CITY" ? undefined : "CITY")}>In the city</Choice>
                <Choice active={filter.scope === "DISTRICT"} onClick={() => set("scope", filter.scope === "DISTRICT" ? undefined : "DISTRICT")}>District trips</Choice>
                <Choice active={!!filter.hiddenGem} onClick={() => set("gem", filter.hiddenGem ? undefined : "true")}>Hidden gems</Choice>
              </Group>
            )}
            {listed.length > 0 && (
              <Group label="Kind of place">
                <Choice active={!filter.category} onClick={() => set("category", undefined)}>All</Choice>
                {listed.map((category) => (
                  <Choice key={category.slug} active={filter.category === category.slug} count={category.count}
                    onClick={() => set("category", filter.category === category.slug ? undefined : category.slug)}>
                    {category.name}
                  </Choice>
                ))}
              </Group>
            )}
            <div className="flex flex-wrap gap-2 lg:block lg:space-y-4" role="group" aria-label="More filters">
              <FilterSelect label="Area" value={filter.area ?? ""} onChange={(value) => set("area", value)}
                options={(areas.data ?? []).map((area) => ({ value: area.slug, label: area.name }))} />
              {info.section === "FOOD" && (
                <FilterSelect label="Cuisine" value={filter.cuisine ?? ""} onChange={(value) => set("cuisine", value)}
                  options={(cuisines.data ?? []).map((cuisine) => ({ value: cuisine.slug, label: cuisine.name }))} />
              )}
              {(options.data?.priceLevels.length ?? 0) > 0 && (
                <FilterSelect label="Price" value={String(filter.maxPrice ?? "")} onChange={(value) => set("price", value)}
                  options={options.data!.priceLevels.map((level) => ({ value: String(level), label: `Up to ${price(level)?.symbols}` }))} />
              )}
              {reviewed && (
                <FilterSelect label="Reviews" value={String(filter.minRating ?? "")} onChange={(value) => set("rating", value)}
                  options={[{ value: "4", label: "4 stars and up" }, { value: "3", label: "3 stars and up" }]} />
              )}
              {filtered && (
                <button type="button" onClick={clear} className="px-1 py-2 text-sm font-semibold text-link underline-offset-4 hover:underline">Clear filters</button>
              )}
            </div>
          </aside>

          <div className="min-w-0 space-y-6">
            <div className="flex items-start justify-between gap-4">
              <p className="py-2 text-sm text-muted">{total ? `${items.length} of ${total} shown` : ""}</p>
              <SortSelect first="Suggested" reviewed={reviewed} />
            </div>
            <NearestNote />
            {info.section === "VISIT" && filter.scope === "DISTRICT" && (
              <p className="text-sm text-muted">District trips are outside the city. Check the distance and the road before you go.</p>
            )}
            {badFilter && <Notice tone="error">One of these filters is not known. <button type="button" onClick={clear} className="font-semibold underline">Clear filters</button></Notice>}
            {places.isError && !badFilter && <Notice tone="error">Could not load the list. Please try again in a minute.</Notice>}
            {!places.isPending && !places.isError && items.length === 0 && (
              <Notice>Nothing matches these filters yet. <button type="button" onClick={clear} className="font-semibold underline">Clear filters</button></Notice>
            )}
            {places.isPending
              ? (compact ? <PlaceListSkeleton /> : <PlaceGridSkeleton columns={columns} />)
              : (compact ? <PlaceList places={items} /> : <PlaceGrid places={items} columns={columns} />)}
            {places.hasNextPage && (
              <div className="flex justify-center">
                <Button variant="light" onClick={() => places.fetchNextPage()} disabled={places.isFetchingNextPage}>
                  {places.isFetchingNextPage ? "Loading..." : `Show more (${(total ?? 0) - items.length} left)`}
                </Button>
              </div>
            )}
          </div>
        </div>
      )}

      {!sectionEmpty && <SectionGuide section={info.section} />}

      {notListed.length > 0 && (
        <section aria-labelledby="not-listed" className="space-y-3 border-t border-line pt-4">
          <h2 id="not-listed" className="font-board text-2xl">Not listed yet</h2>
          <p className="text-sm text-muted">We have no entries for these yet. Each one opens a Google Maps search for Coimbatore.</p>
          <MapSearchChips links={notListed.map((category) => ({ label: category.name, mapSearch: `${category.name} in Coimbatore` }))} />
        </section>
      )}

      <p className="text-[15px] text-muted">
        Know a place we are missing?{" "}
        <Link to={`/suggest?add=listing&section=${info.section}`} className="font-semibold text-ink underline decoration-kovai decoration-2 underline-offset-4">
          Suggest it
        </Link>{" "}
        with a link we can check.
      </p>
    </div>
  );
}
