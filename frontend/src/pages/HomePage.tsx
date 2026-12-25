import { useQuery } from "@tanstack/react-query";
import { ArrowRight, MapPin } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router";
import { listAreas, listCategories, listEvents, listPlaces, listRecentlyViewed, listRecommendations, MAX_PAGE_SIZE, type PlaceFilter } from "../api/endpoints";
import type { PlaceCard as Place, Section, VegType } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { EventList, EventListSkeleton } from "../components/EventCard";
import { SearchBox } from "../components/Layout";
import { Photo, PhotoCredit } from "../components/Photo";
import { PlaceCard, PlaceCardSkeleton, usePictures } from "../components/PlaceCard";
import { Row } from "../components/Row";
import { Notice, SectionHeading } from "../components/ui";
import { VegMark } from "../components/VegMark";
import { examplePicture } from "../content/pictures";
import { SECTIONS } from "../content/sections";

const HERO = examplePicture("hero");

/** Shortcuts under the big search box, for the things people look up most. */
const QUICK: { label: string; to: string }[] = [
  { label: "Biryani", to: "/food?cuisine=biryani" },
  { label: "Pure veg", to: "/food?veg=PURE_VEG" },
  { label: "Hackathons", to: "/events?category=hackathon" },
  { label: "Day trips", to: "/visit?scope=DISTRICT" },
  { label: "Peelamedu", to: "/areas/peelamedu" },
  { label: "Cinemas", to: "/entertainment" },
  { label: "Hospitals", to: "/health" },
];

const CHIP = "inline-flex items-center gap-2 rounded-full border border-line px-3.5 py-1.5 text-sm text-ink/90 transition-colors hover:border-lime hover:text-lime";

/**
 * The opening: the question in Kongu Tamil, a big search box and shortcuts on the left; the city
 * from Marudhamalai on the right, with a sticker saying where it was taken.
 */
function Opening({ total }: { total: number | undefined }) {
  return (
    <section className="page-width pt-6 sm:pt-12">
      <div className="grid items-center gap-8 lg:grid-cols-[minmax(0,1.05fr)_minmax(0,1fr)] lg:gap-14">
        <div>
          <p className="inline-block -rotate-2 rounded-full bg-lime px-3.5 py-1 text-[13px] font-bold text-page">
            {total ? `${total.toLocaleString("en-IN")} places, one city` : "One city, sorted"}
          </p>
          <p lang="ta" className="mt-5 font-board text-[42px] leading-[1.04] sm:text-[64px]">இன்னைக்கு எங்க போலாம்?</p>
          <h1 className="mt-2 font-board text-[26px] leading-tight text-lime sm:text-[34px]">Where to today, Kovai?</h1>
          <p className="mt-4 max-w-lg text-[15px] leading-relaxed text-ink/80 sm:text-base">
            Kongu messes and biryani houses, temples and waterfalls, colleges, hospitals and bus stands.
            Every place says how sure we are about it.
          </p>
          <SearchBox large label="Search places, food and areas" className="mt-6 max-w-xl" />
          <ul className="mt-4 flex max-w-xl flex-wrap gap-2">
            {QUICK.map((item) => <li key={item.label}><Link to={item.to} className={CHIP}>{item.label}</Link></li>)}
          </ul>
        </div>
        {HERO && (
          <figure className="relative">
            <Photo picture={HERO} large eager label={false}
              className="aspect-[4/3] rounded-3xl sm:aspect-[16/11] lg:aspect-[5/4] [&_img]:object-[center_78%]" />
            <span className="absolute left-3 top-3 inline-flex -rotate-3 items-center gap-1.5 rounded-lg bg-ink px-3 py-1.5 text-sm font-bold text-page shadow-lg sm:left-5 sm:top-5">
              <MapPin aria-hidden className="size-4" /> Seen from Marudhamalai
            </span>
            <figcaption className="mt-2.5 text-xs text-muted">
              {HERO.alt}. <PhotoCredit picture={{ ...HERO, example: false }} />
            </figcaption>
          </figure>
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
  { label: "Chicken 65", photo: "chicken65-3", to: "/food?cuisine=chettinad" },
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
      <ul className="grid grid-cols-3 gap-x-3 gap-y-5 sm:grid-cols-4 sm:gap-x-4 lg:grid-cols-6 lg:gap-x-5">
        {CRAVINGS.map((craving) => (
          <li key={craving.label}>
            <Link to={craving.to} className="group block">
              <Photo picture={examplePicture(craving.photo)} label={false} zoom className="aspect-square rounded-2xl" />
              <span className="mt-2 block text-center text-sm font-medium leading-tight decoration-lime decoration-2 underline-offset-4 group-hover:underline sm:text-[15px]">
                {craving.label}
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

const MENU: Record<VegType, { label: string; subtitle: string; link: string }> = {
  VEG_AND_NON_VEG: { label: "Non-veg", subtitle: "Biryani houses, messes, grills and shawarma counters", link: "All non-veg" },
  PURE_VEG: { label: "Pure veg", subtitle: "Tiffin, meals and sweets, with no meat or egg in the kitchen", link: "All pure veg" },
};

/** Restaurants, with a switch between non-veg and pure veg. Both lists load at once, so switching is instant. */
function WhereToEat() {
  const [veg, setVeg] = useState<VegType>("VEG_AND_NON_VEG");
  const nonVeg = usePlaces("non-veg", { section: "FOOD", veg: "VEG_AND_NON_VEG" });
  const pureVeg = usePlaces("veg", { section: "FOOD", veg: "PURE_VEG" });
  const shown = veg === "PURE_VEG" ? pureVeg : nonVeg;
  const toolbar = (
    <div role="group" aria-label="Veg or non-veg" className="flex gap-2">
      {(Object.keys(MENU) as VegType[]).map((type) => (
        <button key={type} type="button" aria-pressed={veg === type} onClick={() => setVeg(type)}
          className={`inline-flex items-center gap-2 rounded-full px-4 py-2 text-sm font-semibold transition-colors ${veg === type
            ? "bg-ink text-page"
            : "border border-line text-ink/85 hover:border-ink"}`}>
          <VegMark type={type} />
          {MENU[type].label}
        </button>
      ))}
    </div>
  );
  return (
    <div className="page-width">
      <Row title="Where to eat" subtitle={MENU[veg].subtitle} toolbar={toolbar} desktop={8}
        link={{ to: `/food?veg=${veg}`, label: MENU[veg].link }}
        places={shown.data?.items.slice(0, 12)} loading={shown.isPending} />
    </div>
  );
}

/**
 * For logged-in readers: places like the ones they saved, opened or reviewed well. Each card says
 * why it is there. Nothing is shown until the backend knows at least three places they like.
 */
function PickedForYou() {
  const { user } = useAuth();
  const picks = useQuery({ queryKey: ["me", "picks"], queryFn: listRecommendations, enabled: !!user });
  if (!user || !picks.data || picks.data.length < 4) {
    return null;
  }
  const why = new Map(picks.data.map((pick) => [pick.place.id, `You like ${pick.because.join(" and ")}`]));
  return (
    <div className="page-width">
      <Row title="Picked for you" subtitle="Like the places you saved and opened. New ones every day."
        places={picks.data.map((pick) => pick.place)} note={(place) => why.get(place.id)} desktop={picks.data.length >= 8 ? 8 : 4} loading={false} />
    </div>
  );
}

/** For logged-in readers: the places they opened last. It waits for four, a full row on a laptop. */
function PickUpAgain() {
  const { user } = useAuth();
  const viewed = useQuery({ queryKey: ["me", "viewed"], queryFn: listRecentlyViewed, enabled: !!user });
  if (!user || !viewed.data || viewed.data.items.length < 4) {
    return null;
  }
  return (
    <div className="page-width">
      <Row title="You looked at these" link={{ to: "/saved", label: "Saved places" }} places={viewed.data.items} loading={false} />
    </div>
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
      <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-[1.4fr_1fr_1fr_1fr_1fr] lg:grid-rows-2 lg:gap-4">
        {tiles.map((info, index) => (
          <li key={info.section} className={index === 0 ? "col-span-2 sm:col-span-1 lg:row-span-2" : ""}>
            <Link to={info.path} className="group relative block h-full overflow-hidden rounded-2xl">
              <Photo picture={examplePicture(SECTION_PHOTOS[info.section]!)} label={false} zoom
                className={index === 0 ? "aspect-[4/3] lg:aspect-auto lg:h-full" : "aspect-[4/3]"} />
              <span className="absolute inset-x-0 bottom-0 bg-gradient-to-t from-page/90 to-transparent px-3.5 pb-3 pt-10">
                <span className="block font-board text-xl leading-tight sm:text-2xl">{info.title}</span>
                {counts.get(info.section) ? <span className="text-[13px] text-ink/75">{counts.get(info.section)} listings</span> : null}
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** The last thing on the page: a lime card asking for places and events we do not have yet. */
function SuggestCard() {
  return (
    <section className="page-width">
      <div className="relative overflow-hidden rounded-3xl bg-lime px-6 py-10 text-page sm:px-12 sm:py-14">
        <svg aria-hidden viewBox="0 0 48 48" className="absolute -right-6 -top-6 hidden size-56 rotate-12 text-page/10 sm:block">
          <path d="M24 0Q27 21 48 24Q27 27 24 48Q21 27 0 24Q21 21 24 0Z" fill="currentColor" />
        </svg>
        <h2 className="relative max-w-xl font-board text-[34px] leading-none sm:text-5xl">Know a spot we missed?</h2>
        <p className="relative mt-3 max-w-xl text-[15px] font-medium text-page/75 sm:text-base">
          A new cafe, the mess your hostel swears by, a fest at your college. Send it with a link we can check and we will add it.
        </p>
        <div className="relative mt-7 flex flex-wrap gap-3">
          <Link to="/suggest" className="inline-flex items-center gap-2 rounded-full bg-page px-6 py-3 text-sm font-semibold text-ink transition-colors hover:bg-surface">
            Suggest a place <ArrowRight aria-hidden className="size-4" />
          </Link>
          <Link to="/suggest?add=event" className="inline-flex items-center rounded-full border-2 border-page px-6 py-3 text-sm font-semibold transition-colors hover:bg-page hover:text-ink">
            Add an event
          </Link>
        </div>
      </div>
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
  // New events appear on an open page within five minutes.
  const events = useQuery({ queryKey: ["home", "events"], queryFn: () => listEvents({ size: 5 }), refetchInterval: 5 * 60_000 });
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas });
  const categories = useQuery({ queryKey: ["categories", "all"], queryFn: () => listCategories() });
  const failed = [visit, district, events, categories].some((query) => query.isError);

  const counts = new Map<Section, number>();
  for (const category of categories.data ?? []) {
    if (category.kind !== "EVENT") counts.set(category.section, (counts.get(category.section) ?? 0) + category.count);
  }
  const total = categories.data ? [...counts.values()].reduce((sum, count) => sum + count, 0) : undefined;
  const upcoming = events.data?.items ?? [];
  const busyAreas = (areas.data ?? []).filter((area) => area.placeCount > 0).sort((a, b) => b.placeCount - a.placeCount);

  return (
    <div className="space-y-16 pb-4 sm:space-y-24">
      <title>namma kovai – a guide to Coimbatore</title>
      <Opening total={total} />
      {failed && <div className="page-width"><Notice tone="error">Some listings could not be loaded. Please try again in a minute.</Notice></div>}
      <PickedForYou />
      <PickUpAgain />
      <Cravings />
      <WhereToEat />

      <div className="page-width grid gap-12 lg:grid-cols-[minmax(0,1fr)_380px] lg:gap-14">
        <section aria-labelledby="coming-up">
          <SectionHeading id="coming-up" title="Coming up" subtitle="Hackathons, college fests and meetups" link={{ to: "/events", label: "All events" }} />
          {events.isPending ? <EventListSkeleton /> : upcoming.length > 0 ? <EventList events={upcoming} />
            : <p className="border-t border-line pt-4 text-muted">Nothing announced yet. <Link to="/suggest?add=event" className="text-link underline underline-offset-4">Know of an event?</Link></p>}
        </section>
        {busyAreas.length > 0 && (
          <section aria-labelledby="areas" className="self-start rounded-3xl bg-surface p-5 sm:p-7">
            <SectionHeading id="areas" title="By area" subtitle="Pick a neighbourhood" link={{ to: "/areas", label: "All" }} />
            <ul className="flex flex-wrap gap-2">
              {busyAreas.map((area) => (
                <li key={area.id}>
                  <Link to={`/areas/${area.slug}`} className={CHIP}>
                    {area.name}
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
      <SuggestCard />
    </div>
  );
}
