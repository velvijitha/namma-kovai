import { ChevronLeft, ChevronRight } from "lucide-react";
import { useRef, type ReactNode } from "react";
import type { PlaceCard as Place } from "../api/types";
import { PlaceCard, PlaceCardSkeleton, usePictures } from "./PlaceCard";
import { SectionHeading } from "./ui";

/** A titled row that scrolls sideways. Shows nothing when it is empty. */
export function Scroller({ title, subtitle, link, count, children }: {
  title: string;
  subtitle?: string;
  link?: { to: string; label: string };
  /** How many cards there are; the arrows only appear when they cannot all fit. */
  count: number;
  children: ReactNode;
}) {
  const scroller = useRef<HTMLDivElement>(null);
  const scroll = (direction: number) =>
    scroller.current?.scrollBy({ left: direction * scroller.current.clientWidth * 0.9, behavior: "smooth" });

  // The arrows sit next to the title, so they never cover a card.
  const arrows = count > 4 && (
    <span className="hidden gap-1 sm:flex">
      {[-1, 1].map((direction) => (
        <button
          key={direction}
          type="button"
          onClick={() => scroll(direction)}
          aria-label={direction < 0 ? `Scroll ${title} back` : `Scroll ${title} on`}
          className="grid size-8 place-items-center rounded-full text-muted hover:bg-surface hover:text-ink"
        >
          {direction < 0 ? <ChevronLeft className="size-5" /> : <ChevronRight className="size-5" />}
        </button>
      ))}
    </span>
  );

  return (
    <section>
      <SectionHeading title={title} subtitle={subtitle} link={link} extra={arrows || undefined} />
      <div ref={scroller} className="no-scrollbar -mx-4 flex snap-x snap-mandatory gap-4 overflow-x-auto scroll-px-4 px-4 pb-2 sm:-mx-6 sm:scroll-px-6 sm:px-6 sm:gap-5">
        {children}
      </div>
    </section>
  );
}

/** A row of place cards. */
export function Row({ title, subtitle, link, places, loading }: {
  title: string;
  subtitle?: string;
  link?: { to: string; label: string };
  places: Place[] | undefined;
  loading: boolean;
}) {
  const pictures = usePictures(places);
  if (!loading && (!places || places.length === 0)) {
    return null;
  }
  return (
    <Scroller title={title} subtitle={subtitle} link={link} count={loading ? 0 : places!.length}>
      {loading
        ? [0, 1, 2, 3].map((index) => <PlaceCardSkeleton key={index} wide />)
        : places!.map((place) => <PlaceCard key={place.id} place={place} picture={pictures.get(place.id) ?? null} wide />)}
    </Scroller>
  );
}
