import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router";
import { listAreas, listCategories, listEvents, listPlaces, MAX_PAGE_SIZE, type PlaceFilter } from "../api/endpoints";
import type { PlaceCard as Place, Section } from "../api/types";
import { EventList, EventListSkeleton } from "../components/EventCard";
import { Photo, PhotoCredit } from "../components/Photo";
import { PlaceCard, PlaceCardSkeleton, usePictures } from "../components/PlaceCard";
import { Row } from "../components/Row";
import { Notice, SectionHeading } from "../components/ui";
import { examplePicture } from "../content/pictures";
import { SECTIONS } from "../content/sections";

const HERO = examplePicture("hero");

/** The opening photo: the city from Marudhamalai, with a question in Kongu Tamil over its corner. */
function Opening({ total }: { total: number | undefined }) {
  return (
    <section className="relative">
      <Photo picture={HERO} large eager label={false} className="h-[46vh] min-h-[280px] w-full sm:h-[62vh] sm:max-h-[640px] [&_img]:object-[center_78%]" />
      <div className="page-width relative">
        <div className="-mt-20 w-fit max-w-full bg-page pr-6 pt-5 sm:-mt-36 sm:pr-10 sm:pt-7">
          <p lang="ta" className="font-board text-[38px] leading-[1.05] sm:text-[60px]">இன்னைக்கு எங்க போலாம்?</p>
          <h1 className="mt-1 font-board text-2xl font-semibold text-muted sm:text-[32px]">Where to today, Kovai?</h1>
          <p className="mt-4 max-w-xl text-[15px] leading-relaxed text-ink/85 sm:text-base">
            {total ? `${total.toLocaleString("en-IN")} places` : "Places"} across Coimbatore, from Kongu messes and biryani
            houses to colleges, hospitals and bus stands. Each one says how sure we are about it.
          </p>
        </div>
        {HERO && (
          <p className="mt-4 text-xs text-muted sm:text-right">
            {HERO.alt}. <PhotoCredit picture={{ ...HERO, example: false }} />
          </p>
        )}
      </div>
    </section>
  );
}

/** Dishes people come here for. Each one opens the food page with the matching filter. */
const CRAVINGS: { label: string; photo: string; to: string }[] = [
  { label: "Biryani", photo: "biryani-3", to: "/food?cuisine=biryani" },
  { label: "Parotta & salna", photo: "parotta-1", to: "/search?q=parotta&section=FOOD" },
  { label: "Dosa & tiffin", photo: "dosa-2", to: "/food?cuisine=south-indian&veg=PURE_VEG" },
  { label: "Meals on a leaf", photo: "meals-3", to: "/food?category=mess" },
  { label: "Chicken 65 & chukka", photo: "chicken65-3", to: "/food?cuisine=chettinad" },
  { label: "Fish & seafood", photo: "fish-2", to: "/food?cuisine=seafood" },
  { label: "Shawarma", photo: "shawarma-3", to: "/food?cuisine=middle-eastern" },
  { label: "Barbecue", photo: "tandoori-1", to: "/food?cuisine=barbecue" },
  { label: "Chinese", photo: "friedrice-1", to: "/food?cuisine=chinese" },
  { label: "Pizza & pasta", photo: "pizza-1", to: "/food?cuisine=italian-pizza" },
  { label: "Cakes & puffs", photo: "cake-1", to: "/food?category=bakery" },
  { label: "Filter coffee", photo: "coffee-1", to: "/food?category=cafe" },
];

function Cravings() {
  return (
    <section aria-labelledby="cravings" className="page-width">
      <SectionHeading id="cravings" title="What are you hungry for?" link={{ to: "/food", label: "All food" }} />
      <ul className="no-scrollbar -mx-4 flex snap-x gap-3 overflow-x-auto scroll-px-4 px-4 pb-2 sm:-mx-6 sm:scroll-px-6 sm:px-6">
        {CRAVINGS.map((craving) => (
          <li key={craving.label} className="w-36 shrink-0 snap-start sm:w-44">
            <Link to={craving.to} className="group block">
              <Photo picture={examplePicture(craving.photo)} label={false} className="aspect-square rounded-md" />
              <span className="mt-2 block text-[15px] font-medium decoration-kovai decoration-2 underline-offset-4 group-hover:underline">{craving.label}</span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** One big place and four smaller ones: places to visit with real photos. */
function AroundTheCity({ places, loading }: { places: Place[] | undefined; loading: boolean }) {
  const pictures = usePictures(places);
  const [first, ...rest] = places ?? [];
  return (
    <section aria-labelledby="around" className="page-width">
      <SectionHeading id="around" title="Around the city" subtitle="Temples, lakes, museums and parks inside Coimbatore" link={{ to: "/visit?scope=CITY", label: "All places to visit" }} />
      {loading || !first ? (
        <div className="grid gap-5 lg:grid-cols-2"><PlaceCardSkeleton /><PlaceCardSkeleton /></div>
      ) : (
        <div className="grid gap-x-5 gap-y-8 lg:grid-cols-[1.25fr_1fr]">
          <PlaceCard place={first} picture={pictures.get(first.id) ?? null} big />
          <div className="grid grid-cols-2 gap-x-4 gap-y-6">
            {rest.slice(0, 4).map((place) => <PlaceCard key={place.id} place={place} picture={pictures.get(place.id) ?? null} />)}
          </div>
        </div>
      )}
    </section>
  );
}

/** Photos for the other sections of the site; each tile says how many listings it has. */
const SECTION_PHOTOS: Partial<Record<Section, string>> = {
  STAYS: "room-1", SHOPPING: "saree-1", EDUCATION: "library-2", CAREERS: "laptop-1", HEALTH: "stethoscope-2",
  ENTERTAINMENT: "cinema-1", SPORTS: "turf-1", SERVICES: "post-1", TRANSPORT: "bus-1",
};

function MoreSections({ counts }: { counts: Map<Section, number> }) {
  const tiles = SECTIONS.filter((info) => SECTION_PHOTOS[info.section]);
  return (
    <section aria-labelledby="more" className="page-width">
      <SectionHeading id="more" title="And the rest of daily life" subtitle="Hotels, hospitals, colleges, cinemas, banks, buses" />
      <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-[1.4fr_1fr_1fr_1fr_1fr] lg:grid-rows-2">
        {tiles.map((info, index) => (
          <li key={info.section} className={index === 0 ? "col-span-2 sm:col-span-1 lg:row-span-2" : ""}>
            <Link to={info.path} className="group relative block h-full">
              <Photo picture={examplePicture(SECTION_PHOTOS[info.section]!)} label={false}
                className={`rounded-md ${index === 0 ? "aspect-[4/3] lg:aspect-auto lg:h-full" : "aspect-[4/3]"}`} />
              <span className="absolute inset-x-0 bottom-0 rounded-b-md bg-gradient-to-t from-page/90 to-transparent px-3 pb-2.5 pt-10">
                <span className="block font-board text-xl leading-tight group-hover:underline sm:text-2xl">{info.title}</span>
                {counts.get(info.section) ? <span className="text-[13px] text-ink/75">{counts.get(info.section)} listings</span> : null}
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

function usePlaces(key: string, filter: PlaceFilter) {
  return useQuery({ queryKey: ["home", key], queryFn: () => listPlaces({ size: MAX_PAGE_SIZE, ...filter }) });
}

/** Places with a photo of their own first, then the rest. */
function ownPhotosFirst(places: Place[] | undefined, count = 12) {
  if (!places) {
    return undefined;
  }
  return [...places].sort((a, b) => Number(!!b.coverImage) - Number(!!a.coverImage)).slice(0, count);
}

export function HomePage() {
  const visit = usePlaces("visit", { section: "VISIT", scope: "CITY" });
  const district = usePlaces("district", { section: "VISIT", scope: "DISTRICT" });
  const nonVeg = usePlaces("non-veg", { section: "FOOD", veg: "VEG_AND_NON_VEG" });
  const veg = usePlaces("veg", { section: "FOOD", veg: "PURE_VEG" });
  const events = useQuery({ queryKey: ["home", "events"], queryFn: () => listEvents({ size: 5 }) });
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas });
  const categories = useQuery({ queryKey: ["categories", "all"], queryFn: () => listCategories() });
  const failed = [visit, district, nonVeg, veg, events, categories].some((query) => query.isError);

  const counts = new Map<Section, number>();
  for (const category of categories.data ?? []) {
    if (category.kind !== "EVENT") counts.set(category.section, (counts.get(category.section) ?? 0) + category.count);
  }
  const total = categories.data ? [...counts.values()].reduce((sum, count) => sum + count, 0) : undefined;
  const upcoming = events.data?.items ?? [];
  const busyAreas = (areas.data ?? []).filter((area) => area.placeCount > 0).sort((a, b) => b.placeCount - a.placeCount);

  return (
    <div className="space-y-16 pb-4 sm:space-y-20">
      <title>namma kovai – a guide to Coimbatore</title>
      <Opening total={total} />
      {failed && <div className="page-width"><Notice tone="error">Some listings could not be loaded. Is the backend running?</Notice></div>}
      <Cravings />
      <div className="page-width space-y-16 sm:space-y-20">
        <Row title="Non-veg, done the Kongu way" subtitle="Biryani houses, messes, grills and shawarma counters"
          link={{ to: "/food?veg=VEG_AND_NON_VEG", label: "All non-veg" }} places={nonVeg.data?.items.slice(0, 14)} loading={nonVeg.isPending} />
        <Row title="Pure vegetarian" subtitle="Tiffin, meals and sweets, with no meat or egg in the kitchen"
          link={{ to: "/food?veg=PURE_VEG", label: "All pure veg" }} places={veg.data?.items.slice(0, 14)} loading={veg.isPending} />
      </div>

      <div className="page-width grid gap-12 lg:grid-cols-[1fr_340px] lg:gap-16">
        <section aria-labelledby="coming-up">
          <SectionHeading id="coming-up" title="Coming up" subtitle="Hackathons, college fests and meetups" link={{ to: "/events", label: "All events" }} />
          {events.isPending ? <EventListSkeleton /> : upcoming.length > 0 ? <EventList events={upcoming} />
            : <p className="border-t border-line pt-4 text-muted">Nothing announced yet. <Link to="/suggest?add=event" className="text-link underline underline-offset-4">Know of an event?</Link></p>}
        </section>
        {busyAreas.length > 0 && (
          <section aria-labelledby="areas">
            <SectionHeading id="areas" title="By area" link={{ to: "/areas", label: "All" }} />
            <ul className="columns-2 gap-6 border-t border-line pt-3">
              {busyAreas.map((area) => (
                <li key={area.id} className="break-inside-avoid">
                  <Link to={`/areas/${area.slug}`} className="flex items-baseline justify-between gap-2 py-1.5 hover:text-link">
                    <span className="text-[15px]">{area.name}</span>
                    <span className="text-xs tabular-nums text-muted">{area.placeCount}</span>
                  </Link>
                </li>
              ))}
            </ul>
          </section>
        )}
      </div>

      <AroundTheCity places={ownPhotosFirst(visit.data?.items, 5)} loading={visit.isPending} />
      <div className="page-width">
        <Row title="Worth the drive" subtitle="Waterfalls, dams, tea hills and wildlife across the district"
          link={{ to: "/visit?scope=DISTRICT", label: "All district trips" }} places={ownPhotosFirst(district.data?.items)} loading={district.isPending} />
      </div>
      <MoreSections counts={counts} />
    </div>
  );
}
