import { useMemo } from "react";
import { Link } from "react-router";
import type { PlaceCard as Place } from "../api/types";
import { listPictures, type Picture } from "../content/pictures";
import { cardDetails, closureLabel, verificationLabel, whereText } from "../lib/format";
import { distanceKm, distanceText, useHere } from "../lib/location";
import { Photo } from "./Photo";
import { SaveButton } from "./SaveButton";
import { VegMark } from "./VegMark";
import { RatingBadge } from "./ui";

/**
 * A small line of good news, or of a closure. "Needs verification" is not repeated on every card:
 * the list page says it once, and the place page explains it in full.
 */
function Status({ place }: { place: Place }) {
  const closed = closureLabel(place.closure);
  if (closed) {
    return <p className="mt-1 text-[13px] font-semibold text-danger">{closed}</p>;
  }
  const good = [
    place.verification !== "NEEDS_VERIFICATION" && verificationLabel(place.verification).text,
    place.destination?.hiddenGem && "Hidden gem",
  ].filter(Boolean);
  return good.length > 0 ? <p className="mt-1 text-[13px] text-link">{good.join(" · ")}</p> : null;
}

/** Where the place is, and how far away once the reader has shared their location. */
function Where({ place }: { place: Place }) {
  const here = useHere();
  const km = here && distanceKm(here, place);
  return (
    <p className="flex gap-1.5 text-sm text-muted">
      {km !== null && <span className="shrink-0 font-semibold text-ink">{distanceText(km)}</span>}
      <span className="line-clamp-1">{whereText(place)}</span>
    </p>
  );
}

/** Width of a card in a row: swiped on a phone, one column of a grid from 1024 px. */
export const ROW_CARD = "w-[72vw] sm:w-[300px] lg:w-auto";

/**
 * One place in a list: a photo, the name, what it is and where. The picture chosen for the card
 * goes along to the place page, so the page opens with the same photo.
 */
export function PlaceCard({ place, picture, wide, big, note, className = "" }: {
  place: Place;
  picture: Picture | null;
  /** In a row that scrolls sideways on phones. */
  wide?: boolean;
  big?: boolean;
  /** One line about why this card is here, e.g. "350 m from here". */
  note?: string;
  className?: string;
}) {
  // The bookmark sits on the photo but beside the link, because a button inside a link is not allowed.
  return (
    <div className={`relative shrink-0 snap-start ${wide ? ROW_CARD : "w-full"} ${className}`}>
      <Link to={`/p/${place.slug}`} state={{ picture: picture?.example ? picture.id : null }} className="group block">
        <Photo picture={picture} zoom className={`rounded-xl ${big ? "aspect-[4/3] sm:aspect-[16/10]" : "aspect-[4/3]"}`} />
        <div className="pt-3">
          <div className="flex items-start justify-between gap-3">
            <h3 className={`font-board leading-tight text-ink decoration-kovai decoration-2 underline-offset-4 group-hover:underline ${big ? "text-2xl sm:text-3xl" : "text-xl"}`}>
              {place.name}
            </h3>
            <RatingBadge rating={place.averageRating} />
          </div>
          <p className="mt-1 flex items-center gap-1.5 text-sm text-muted">
            <VegMark type={place.restaurant?.vegType} />
            <span className="line-clamp-1">{cardDetails(place)}</span>
          </p>
          {note ? <p className="line-clamp-1 text-sm text-muted">{whereText(place)}</p> : <Where place={place} />}
          {note && <p className="mt-1 line-clamp-1 text-[13px] text-lime">{note}</p>}
          {big && <p className="mt-2 line-clamp-2 max-w-xl text-[15px] text-ink/85">{place.shortDescription}</p>}
          <Status place={place} />
        </div>
      </Link>
      <SaveButton place={place} round className="absolute right-2 top-2" />
    </div>
  );
}

export function PlaceCardSkeleton({ wide }: { wide?: boolean }) {
  return (
    <div className={`shrink-0 ${wide ? ROW_CARD : "w-full"}`} aria-hidden>
      <div className="aspect-[4/3] animate-pulse rounded-xl bg-surface" />
      <div className="mt-3 h-5 w-2/3 animate-pulse rounded bg-surface" />
      <div className="mt-2 h-4 w-1/2 animate-pulse rounded bg-surface" />
    </div>
  );
}

/** Pictures for a list, worked out once per list. */
export function usePictures(places: Place[] | undefined) {
  return useMemo(() => listPictures(places ?? []), [places]);
}

/** The list layout of section, area and search pages. */
export function PlaceGrid({ places, columns = "sm:grid-cols-2 lg:grid-cols-3" }: { places: Place[]; columns?: string }) {
  const pictures = usePictures(places);
  return (
    <div className={`grid gap-x-5 gap-y-9 ${columns}`}>
      {places.map((place) => <PlaceCard key={place.id} place={place} picture={pictures.get(place.id) ?? null} />)}
    </div>
  );
}

export function PlaceGridSkeleton({ count = 6, columns = "sm:grid-cols-2 lg:grid-cols-3" }: { count?: number; columns?: string }) {
  return (
    <div className={`grid gap-x-5 gap-y-9 ${columns}`}>
      {Array.from({ length: count }, (_, index) => <PlaceCardSkeleton key={index} />)}
    </div>
  );
}

/**
 * A plainer list for practical things (banks, police stations, pharmacies, bus stands): a small
 * photo and the facts, two to a row. Seventy banks in big cards would be a lot of scrolling.
 */
export function PlaceList({ places }: { places: Place[] }) {
  const pictures = usePictures(places);
  return (
    <ul className="grid gap-x-8 sm:grid-cols-2">
      {places.map((place) => {
        const picture = pictures.get(place.id) ?? null;
        return (
          <li key={place.id} className="border-b border-line">
            <Link to={`/p/${place.slug}`} state={{ picture: picture?.example ? picture.id : null }} className="group flex gap-4 py-3.5">
              <Photo picture={picture} label={false} zoom className="aspect-[4/3] w-24 shrink-0 rounded-lg sm:w-28" />
              <div className="min-w-0 flex-1">
                <h3 className="font-board text-lg leading-tight decoration-kovai decoration-2 underline-offset-4 group-hover:underline">{place.name}</h3>
                <p className="mt-0.5 line-clamp-1 text-sm text-muted">{cardDetails(place)}</p>
                <Where place={place} />
                {picture?.example && <p className="mt-0.5 text-[11px] uppercase tracking-wider text-muted/80">Example photo</p>}
              </div>
              <RatingBadge rating={place.averageRating} />
            </Link>
          </li>
        );
      })}
    </ul>
  );
}

export function PlaceListSkeleton({ count = 6 }: { count?: number }) {
  return (
    <div className="grid gap-x-8 sm:grid-cols-2" aria-hidden>
      {Array.from({ length: count }, (_, index) => (
        <div key={index} className="flex gap-4 border-b border-line py-3.5">
          <div className="aspect-[4/3] w-24 animate-pulse rounded-lg bg-surface sm:w-28" />
          <div className="flex-1 space-y-2 pt-1"><div className="h-4 w-2/3 rounded bg-surface" /><div className="h-3 w-1/2 rounded bg-surface" /></div>
        </div>
      ))}
    </div>
  );
}
