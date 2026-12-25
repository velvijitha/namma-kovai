import { useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowRight, BookOpen, Clock, ExternalLink as ExternalIcon, Gem, Map, MapPin, Navigation, PencilLine, Phone, Search, ShieldCheck, Ticket } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Link, useLocation, useParams } from "react-router";
import { toProblem } from "../api/client";
import { getPlace, listPlaces, MAX_PAGE_SIZE, recordView } from "../api/endpoints";
import type { Image, PlacePage as Place } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { Photo, PhotoCredit } from "../components/Photo";
import { Reviews } from "../components/Reviews";
import { Row } from "../components/Row";
import { SaveButton } from "../components/SaveButton";
import { VegMark } from "../components/VegMark";
import { ButtonLink, Notice, RatingBadge, Spinner, TrustBadge } from "../components/ui";
import { chainNote, CHAINS } from "../content/chains";
import { placeExample } from "../content/pictures";
import { sectionInfo } from "../content/sections";
import {
  bookingSearchUrl, closureLabel, date, dayName, directionsUrl, googleSearchUrl, hoursOn, isWebAddress, mapQuery, mapSearchUrl, mapUrl,
  price, siteSearchUrl, todayInCoimbatore, verificationLabel, WEEK, whereText,
} from "../lib/format";
import { distanceKm, distanceText } from "../lib/location";
import { NotFoundPage } from "./NotFoundPage";

/**
 * No photo of this place yet: show the example photo its card showed, and say plainly what it is.
 */
function ExampleGallery({ place, className }: { place: Place; className: string }) {
  const state = useLocation().state as { picture?: string | null } | null;
  const picture = placeExample(place, state?.picture);
  if (!picture) {
    return null;
  }
  return (
    <figure>
      <Photo picture={picture} large eager label={false} className={className} />
      <figcaption className="mt-2 text-xs leading-relaxed text-muted">
        <span className="font-semibold text-ink/80">We have no photo of {place.name} yet.</span>{" "}
        This one only shows what to expect ({picture.alt.charAt(0).toLowerCase() + picture.alt.slice(1)}).{" "}
        <PhotoCredit picture={picture} />. Took a photo here?{" "}
        <Link to={`/suggest?place=${encodeURIComponent(place.slug)}`} className="underline underline-offset-2 hover:text-ink">Tell us</Link>.
      </figcaption>
    </figure>
  );
}

export function Gallery({ place }: { place: Place }) {
  const [chosen, setChosen] = useState(0);
  const images = place.images;
  const main: Image | undefined = images[chosen];
  if (!main) {
    return null;
  }
  // The next one or two photos go in a column on the right (desktop only), starting again after the last.
  const numbered = images.map((image, index) => ({ image, index }));
  const others = [...numbered.slice(chosen + 1), ...numbered.slice(0, chosen)].slice(0, 2);
  return (
    <div>
      <div className={`grid gap-2 sm:h-[440px] ${others.length > 0 ? "sm:grid-cols-[2fr_1fr] sm:grid-rows-2" : ""}`}>
        <div className="aspect-[16/9] overflow-hidden rounded-3xl bg-surface sm:row-span-2 sm:aspect-auto sm:min-h-0">
          <img src={main.url} alt={main.altText} className="size-full object-cover object-[center_35%]" />
        </div>
        {others.map(({ image, index }) => (
          <button key={image.id} type="button" onClick={() => setChosen(index)}
            className={`hidden min-h-0 overflow-hidden rounded-2xl sm:block ${others.length === 1 ? "sm:row-span-2" : ""}`}
            aria-label={`Show photo: ${image.altText}`}>
            <img src={image.thumbnailUrl} alt="" className="size-full object-cover transition-transform hover:scale-105" />
          </button>
        ))}
      </div>
      {/* All photos in a row: always on a phone, on a laptop only when the three above are not all of them. */}
      {images.length > 1 && (
        <div className={`no-scrollbar -mx-1 mt-1 flex gap-2 overflow-x-auto p-1 ${images.length > 3 ? "" : "sm:hidden"}`}>
          {images.map((image, index) => (
            <button key={image.id} type="button" onClick={() => setChosen(index)} aria-label={`Show photo ${index + 1}: ${image.altText}`} aria-current={index === chosen}
              className={`size-16 shrink-0 sm:h-20 sm:w-28 overflow-hidden rounded-lg ring-2 ${index === chosen ? "ring-link" : "ring-transparent"}`}>
              <img src={image.thumbnailUrl} alt="" className="size-full object-cover" />
            </button>
          ))}
        </div>
      )}
      <p className="mt-2 text-xs text-muted">
        {main.altText}. Photo: {main.credit} · {main.sourceUrl
          ? <a href={main.sourceUrl} target="_blank" rel="noreferrer" className="text-link underline underline-offset-2">{main.license}</a>
          : main.license}
      </p>
    </div>
  );
}

function Hours({ place }: { place: Place }) {
  const hours = place.openingHours;
  if (!hours) {
    return (
      <div className="flex gap-3 border-t border-line pt-4 text-sm">
        <Clock aria-hidden className="mt-0.5 size-5 shrink-0 text-muted" />
        <p><span className="font-semibold">Hours not verified.</span> <span className="text-muted">Check with the place before you go.</span></p>
      </div>
    );
  }
  const today = todayInCoimbatore();
  return (
    <div className="border-t border-line pt-4">
      <h2 className="mb-3 font-board text-2xl">Opening hours</h2>
      <dl className="space-y-1.5 text-sm">
        {WEEK.map((day) => (
          <div key={day} className={`flex justify-between gap-4 ${day === today ? "font-semibold" : "text-muted"}`}>
            <dt>{dayName(day)}{day === today && <span className="ml-1.5 text-xs text-link">Today</span>}</dt>
            <dd className="text-right">{hoursOn(day, hours)}</dd>
          </div>
        ))}
      </dl>
      <p className="mt-3 text-xs wrap-anywhere text-muted">Checked on {date(hours.verifiedOn)}. Source: {hours.source}</p>
    </div>
  );
}

/** Buttons that look the place up on the sites where people order, book or buy tickets. */
function findLinks(place: Pick<Place, "name" | "area" | "locality" | "category">): { label: string; href: string }[] {
  const text = mapQuery(place).replaceAll(",", "");
  if (place.category.section === "FOOD") {
    return [
      { label: "Zomato", href: siteSearchUrl("zomato.com", text) },
      { label: "Swiggy", href: siteSearchUrl("swiggy.com", text) },
      { label: "District", href: siteSearchUrl("district.in", text) },
    ];
  }
  if (place.category.section === "STAYS") {
    return [{ label: "Booking.com", href: bookingSearchUrl(`${place.name}, Coimbatore`) }];
  }
  if (place.category.slug === "cinemas") {
    return [
      { label: "BookMyShow", href: siteSearchUrl("bookmyshow.com", text) },
      { label: "District", href: siteSearchUrl("district.in", text) },
    ];
  }
  return [];
}

function Actions({ place }: { place: Place }) {
  const pinned = place.latitude !== null && place.longitude !== null;
  const links = findLinks(place);
  const findWord = place.category.section === "FOOD" ? "Order or book"
    : place.category.slug === "cinemas" ? "Showtimes and tickets" : "Rooms and prices";
  return (
    <div className="space-y-3">
      {pinned ? (
        <div className="flex gap-2">
          <ButtonLink href={directionsUrl(place.latitude!, place.longitude!)} variant="dark" className="flex-1">
            <Navigation aria-hidden className="size-4" /> Directions
          </ButtonLink>
          <ButtonLink href={mapUrl(place.latitude!, place.longitude!)} className="flex-1">
            <Map aria-hidden className="size-4" /> Map
          </ButtonLink>
        </div>
      ) : (
        <div className="space-y-1.5">
          <ButtonLink href={mapSearchUrl(place.address ? `${place.name}, ${place.address}` : mapQuery(place))} variant="dark" className="w-full">
            <Search aria-hidden className="size-4" /> Find on Google Maps
          </ButtonLink>
          <p className="text-xs text-muted">
            No checked map pin yet, so this searches by {place.address ? "name and address" : "name and area"}. Make sure the result is the right branch.
          </p>
        </div>
      )}
      {place.category.section === "FOOD" && (
        <div className="space-y-1.5">
          <ButtonLink href={googleSearchUrl(`${mapQuery(place).replaceAll(",", "")} menu`)} className="w-full">
            <BookOpen aria-hidden className="size-4" /> See the menu on Google
          </ButtonLink>
          <p className="text-xs text-muted">Menus and prices change often and belong to the restaurant, so we link to the menu instead of copying it.</p>
        </div>
      )}
      {links.length > 0 && (
        <div>
          <p className="mb-1.5 text-xs font-semibold uppercase tracking-wide text-muted">{findWord}</p>
          <div className="flex flex-wrap gap-2">
            {links.map((link) => (
              <ButtonLink key={link.label} href={link.href} className="px-3.5 py-2">
                {link.label} <ExternalIcon aria-hidden className="size-3.5" />
              </ButtonLink>
            ))}
          </div>
        </div>
      )}
      {place.websiteUrl && (
        <ButtonLink href={place.websiteUrl} className="w-full">
          <ExternalIcon aria-hidden className="size-4" /> Official website
        </ButtonLink>
      )}
    </div>
  );
}

function Trust({ place }: { place: Place }) {
  const label = verificationLabel(place.verification);
  const closed = closureLabel(place.closure);
  return (
    <div className="space-y-3 border-t border-line pt-4 text-sm">
      <h2 className="flex items-center gap-2 font-board text-2xl">
        <ShieldCheck aria-hidden className={`size-5 ${place.verification === "NEEDS_VERIFICATION" ? "text-warn" : "text-link"}`} />
        {label.text}
      </h2>
      <p className="text-muted">{label.explanation}</p>
      {closed && <p className="font-semibold text-danger">{closed}, according to our last check.</p>}
      {/* A source can hold a long web address, which must wrap or it makes the page wider than a phone. */}
      <p className="wrap-anywhere text-muted">
        {place.verifiedOn && <>Checked on {date(place.verifiedOn)}. </>}
        Source: {isWebAddress(place.source)
          ? <a href={place.source} target="_blank" rel="noreferrer" className="text-link underline underline-offset-2">{new URL(place.source).hostname}</a>
          : place.source}
      </p>
      <Link to={`/suggest?place=${encodeURIComponent(place.slug)}`} className="inline-flex items-center gap-1.5 font-semibold text-link hover:underline">
        <PencilLine aria-hidden className="size-4" /> Suggest an edit
      </Link>
    </div>
  );
}

/** The other branches of a chain: places on the site with exactly the same name. */
function Branches({ place }: { place: Place }) {
  const branches = useQuery({
    queryKey: ["branches", place.name],
    queryFn: () => listPlaces({ q: place.name.slice(0, 60), section: place.category.section, size: MAX_PAGE_SIZE }),
  });
  const others = (branches.data?.items ?? []).filter((other) => other.name === place.name && other.id !== place.id);
  if (others.length === 0) {
    return null;
  }
  const storeList = CHAINS[place.name]?.storeList;
  return (
    <section aria-labelledby="branches">
      <h2 id="branches" className="font-board text-[28px] leading-none sm:text-[34px]">Other {place.name} branches</h2>
      <p className="mt-1.5 text-[15px] text-muted">
        {chainNote(place.name, others.length + 1)}{" "}
        {storeList && <a href={storeList} target="_blank" rel="noreferrer" className="text-link underline underline-offset-2">Their store list</a>}
      </p>
      <ul className="mt-4 grid gap-2 sm:grid-cols-2">
        {others.map((other) => (
          <li key={other.id}>
            <Link to={`/p/${other.slug}`} className="group flex items-center justify-between gap-3 rounded-xl border border-line px-4 py-3 transition-colors hover:border-lime">
              <span className="min-w-0">
                <span className="block truncate font-semibold">{other.area ?? other.locality?.name ?? "Coimbatore"}</span>
                <span className="block truncate text-sm text-muted">{whereText(other)}</span>
              </span>
              <ArrowRight aria-hidden className="size-4 shrink-0 text-muted transition-colors group-hover:text-lime" />
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** Something to eat near a temple or a hospital, and something to see near a restaurant. Needs a map pin. */
function CloseBy({ place }: { place: Place }) {
  const food = place.category.section === "FOOD";
  const point = place.latitude !== null && place.longitude !== null ? { lat: place.latitude, lng: place.longitude } : null;
  const near = useQuery({
    queryKey: ["close-by", place.id],
    queryFn: () => listPlaces({ ...point, section: food ? "VISIT" : "FOOD", within: food ? 10 : 6, sort: "NEAREST", size: 12 }),
    enabled: !!point,
  });
  // A cocktail bar is not a good tip beside a temple, a school or a hospital.
  const places = near.data?.items.filter((other) => other.category.slug !== "restobar").slice(0, 4);
  if (!point || !places || places.length < 2) {
    return null;
  }
  return (
    <Row title={food ? "Things to see close by" : "Eat close by"} subtitle="Distances are straight lines. By road it is further."
      places={places} note={(other) => `${distanceText(distanceKm(point, other) ?? 0)} from here`} loading={false} />
  );
}

function Facts({ place }: { place: Place }) {
  const cost = price(place.restaurant?.priceLevel ?? null);
  const hasFacts = place.address || place.phone || place.destination?.entryFeeNote || cost;
  return (
    <aside className="space-y-6 lg:sticky lg:top-24">
      <div className="space-y-4 text-sm">
        {hasFacts && (
          <div className="space-y-3">
            {place.address && <p className="flex gap-3"><MapPin aria-hidden className="size-5 shrink-0 text-muted" />{place.address}</p>}
            {place.phone && (
              <p className="flex gap-3"><Phone aria-hidden className="size-5 shrink-0 text-muted" />
                <a href={`tel:${place.phone}`} className="text-link underline underline-offset-2">{place.phone}</a></p>
            )}
            {place.destination?.entryFeeNote && (
              <p className="flex gap-3"><Ticket aria-hidden className="size-5 shrink-0 text-muted" />{place.destination.entryFeeNote}</p>
            )}
            {cost && <p className="flex gap-3"><span className="w-5 shrink-0 text-center font-semibold text-muted">₹</span>{cost.symbols} · {cost.words}</p>}
          </div>
        )}
        <Actions place={place} />
      </div>
      <Hours place={place} />
      <Trust place={place} />
    </aside>
  );
}

/** Adds the opened place to "Recently viewed", once per visit. Visitors who are not logged in have no such list. */
function useRecordView(placeId: number | undefined) {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const recorded = useRef<number>(undefined);
  useEffect(() => {
    if (!user || placeId === undefined || recorded.current === placeId) {
      return;
    }
    recorded.current = placeId;
    // If this fails the page still works, so the reader does not need to hear about it.
    recordView(placeId).then(() => queryClient.invalidateQueries({ queryKey: ["me", "viewed"] }), () => {});
  }, [user, placeId, queryClient]);
}

export function PlacePage() {
  const { slug = "" } = useParams();
  const place = useQuery({ queryKey: ["place", slug], queryFn: () => getPlace(slug) });
  useRecordView(place.data?.id);

  if (place.isPending) {
    return <div className="page-width py-10"><Spinner /></div>;
  }
  if (place.isError) {
    return toProblem(place.error).status === 404
      ? <NotFoundPage />
      : <div className="page-width py-10"><Notice tone="error">This place could not be loaded. Please try again.</Notice></div>;
  }
  const data = place.data;
  const section = sectionInfo(data.category.section);
  const vegType = data.restaurant?.vegType;
  const details = data.restaurant
    ? [data.restaurant.cuisines.map((cuisine) => cuisine.name).join(", ") || data.category.name,
      vegType === "PURE_VEG" ? "Pure veg" : vegType === "VEG_AND_NON_VEG" ? "Serves non-veg" : null]
    : [data.category.name];

  return (
    <article className="page-width space-y-8 py-6 sm:py-8">
      <title>{`${data.name} – namma kovai`}</title>
      {section && (
        <nav aria-label="Breadcrumb" className="text-sm text-muted">
          <Link to={section.path} className="hover:text-ink hover:underline">{section.title}</Link>
          <span aria-hidden> / </span>
          <Link to={`${section.path}?category=${data.category.slug}`} className="hover:text-ink hover:underline">{data.category.name}</Link>
        </nav>
      )}
      <Gallery place={data} />
      {/* With no photo of its own, the example photo goes on top on a phone and beside the facts on a laptop. */}
      {data.images.length === 0 && <div className="lg:hidden"><ExampleGallery place={data} className="aspect-[16/10] rounded-3xl" /></div>}
      <div className="grid gap-10 lg:grid-cols-[minmax(0,1fr)_360px]">
        <div className="space-y-8">
          <header>
            <div className="flex flex-wrap items-start justify-between gap-3">
              <h1 className="font-board text-[40px] leading-[0.95] sm:text-6xl">{data.name}</h1>
              <div className="flex items-center gap-4">
                <RatingBadge rating={data.averageRating} count={data.reviewCount} large />
                <SaveButton place={data} />
              </div>
            </div>
            <p className="mt-3 flex flex-wrap items-center gap-x-1.5 text-muted">
              <VegMark type={vegType} className="size-4" />
              {details.filter(Boolean).join(" • ")}
              {data.locality ? (
                <> · <Link to={`/areas/${data.locality.slug}`} className="text-link hover:underline">{data.locality.name}</Link></>
              ) : data.area && ` · ${data.area}`}
            </p>
            <div className="mt-3 flex flex-wrap gap-2">
              <TrustBadge verification={data.verification} closure={data.closure} />
              {data.scope === "DISTRICT" && (
                <span className="rounded-sm bg-surface px-2.5 py-1 text-xs font-semibold text-ink">District trip, outside the city</span>
              )}
              {data.destination?.hiddenGem && (
                <span className="inline-flex items-center gap-1 rounded-sm bg-surface px-2.5 py-1 text-xs font-semibold text-link">
                  <Gem aria-hidden className="size-3.5" /> Hidden gem
                </span>
              )}
            </div>
          </header>
          <section>
            <p className="max-w-2xl text-lg leading-relaxed">{data.shortDescription}</p>
            {data.description && <p className="mt-4 whitespace-pre-line leading-relaxed text-ink/85">{data.description}</p>}
          </section>
          <div className="lg:hidden"><Facts place={data} /></div>
          <Branches place={data} />
          <Reviews placeId={data.id} count={data.reviewCount} />
        </div>
        <div className="hidden space-y-8 lg:block">
          {data.images.length === 0 && <ExampleGallery place={data} className="aspect-[4/3] rounded-3xl" />}
          <Facts place={data} />
        </div>
      </div>
      <CloseBy place={data} />
    </article>
  );
}
