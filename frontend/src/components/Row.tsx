import type { ReactNode } from "react";
import type { PlaceCard as Place } from "../api/types";
import { PlaceCard, PlaceCardSkeleton, usePictures } from "./PlaceCard";
import { SectionHeading } from "./ui";

/**
 * The row's track: swiped sideways on a phone or tablet, a tidy grid of four from 1024 px, so no
 * card is ever cut off at the edge of a laptop screen.
 */
export const ROW_TRACK =
  "no-scrollbar -mx-4 flex snap-x snap-mandatory gap-4 overflow-x-auto scroll-px-4 px-4 pb-2 sm:-mx-6 sm:scroll-px-6 sm:px-6 lg:mx-0 lg:grid lg:grid-cols-4 lg:gap-x-5 lg:gap-y-10 lg:overflow-visible lg:px-0 lg:pb-0";

/** A titled row of anything. */
export function Scroller({ title, subtitle, link, extra, toolbar, children }: {
  title: string;
  subtitle?: string;
  link?: { to: string; label: string };
  /** Shown next to the title. */
  extra?: ReactNode;
  /** Shown between the title and the cards, e.g. a switch. */
  toolbar?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section>
      <SectionHeading title={title} subtitle={subtitle} link={link} extra={extra} />
      {toolbar && <div className="-mt-1 mb-5">{toolbar}</div>}
      <div className={ROW_TRACK}>{children}</div>
    </section>
  );
}

/**
 * A row of place cards. On a laptop it shows `desktop` cards (a row of four, or two rows); on a
 * phone all of them, to swipe through.
 */
export function Row({ title, subtitle, link, extra, toolbar, places, loading, note, desktop = 4 }: {
  title: string;
  subtitle?: string;
  link?: { to: string; label: string };
  extra?: ReactNode;
  toolbar?: ReactNode;
  places: Place[] | undefined;
  loading: boolean;
  /** A line under each card, e.g. why it was picked. */
  note?: (place: Place) => string | undefined;
  desktop?: 4 | 8;
}) {
  const pictures = usePictures(places);
  if (!loading && (!places || places.length === 0)) {
    return null;
  }
  return (
    <Scroller title={title} subtitle={subtitle} link={link} extra={extra} toolbar={toolbar}>
      {loading
        ? [0, 1, 2, 3].map((index) => <PlaceCardSkeleton key={index} wide />)
        : places!.map((place, index) => (
          <PlaceCard key={place.id} place={place} picture={pictures.get(place.id) ?? null} wide note={note?.(place)}
            className={index >= desktop ? "lg:hidden" : ""} />
        ))}
    </Scroller>
  );
}
