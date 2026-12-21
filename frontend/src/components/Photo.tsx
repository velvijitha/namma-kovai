import type { Picture } from "../content/pictures";

/**
 * A photo that fills its box. Example photos carry a small "Example photo" label in the corner, so
 * nobody takes a stock plate of biryani for a picture of that restaurant.
 */
export function Photo({ picture, large, eager, className = "", label = true, zoom = false }: {
  picture: Picture | null;
  /** Use the large copy (place pages, the home page). */
  large?: boolean;
  /** Load at once instead of when it scrolls into view (the first photo on a page). */
  eager?: boolean;
  className?: string;
  /** Show "Example photo" on example photos. */
  label?: boolean;
  /** Zoom in a little when the card around it (a "group") is hovered. */
  zoom?: boolean;
}) {
  if (!picture) {
    return <div aria-hidden className={`bg-surface ${className}`} />;
  }
  return (
    <div className={`relative overflow-hidden bg-surface ${className}`}>
      <img
        src={large ? picture.large : picture.src}
        srcSet={large ? picture.srcSet : undefined}
        sizes={large && picture.srcSet ? "100vw" : undefined}
        alt={picture.example ? `Example photo: ${picture.alt}` : picture.alt}
        loading={eager ? "eager" : "lazy"}
        decoding="async"
        className={`size-full object-cover ${zoom ? "transition-transform duration-500 ease-out group-hover:scale-[1.04] motion-reduce:transition-none" : ""}`}
      />
      {picture.example && label && (
        <span aria-hidden className="absolute bottom-2 left-2 rounded-sm bg-page/75 px-1.5 py-0.5 text-[10px] font-medium uppercase tracking-wider text-ink/80">
          Example photo
        </span>
      )}
    </div>
  );
}

/** "Photo: Sodabottle, CC BY-SA 3.0", linked to the photo's page on Wikimedia Commons. */
export function PhotoCredit({ picture, className = "" }: { picture: Picture; className?: string }) {
  return (
    <span className={className}>
      {picture.example ? "Example photo" : "Photo"}: {picture.credit},{" "}
      {picture.source
        ? <a href={picture.source} target="_blank" rel="noreferrer" className="underline underline-offset-2 hover:text-ink">{picture.licence}</a>
        : picture.licence}
    </span>
  );
}
