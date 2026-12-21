import type { VegType } from "../api/types";

const TEXT: Record<VegType, string> = { PURE_VEG: "Pure veg", VEG_AND_NON_VEG: "Serves non-veg" };

/**
 * The marks every food packet and menu in India carries: a green dot for vegetarian, a red-brown
 * triangle for non-vegetarian. A place we know nothing about gets no mark at all.
 */
export function VegMark({ type, className = "size-3.5" }: { type: VegType | null | undefined; className?: string }) {
  if (!type) {
    return null;
  }
  const colour = type === "PURE_VEG" ? "#4fae6c" : "#e0654f";
  return (
    <svg viewBox="0 0 16 16" className={`shrink-0 ${className}`} role="img" aria-label={TEXT[type]}>
      <title>{TEXT[type]}</title>
      <rect x="1" y="1" width="14" height="14" rx="1.5" fill="none" stroke={colour} strokeWidth="1.6" />
      {type === "PURE_VEG" ? <circle cx="8" cy="8" r="3.4" fill={colour} /> : <path d="M8 4.3 12 11.6H4Z" fill={colour} />}
    </svg>
  );
}
