import type { Closure, EventCard, OpeningHours, PlaceCard, PlacePage, Verification, Weekday } from "../api/types";

export const WEEK: Weekday[] = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"];

const ZONE = "Asia/Kolkata";

export function dayName(day: Weekday): string {
  return day.charAt(0) + day.slice(1).toLowerCase();
}

/** "Wednesday" in Coimbatore, whatever time zone the visitor's phone is set to. */
export function todayInCoimbatore(now = new Date()): Weekday {
  const name = new Intl.DateTimeFormat("en-GB", { weekday: "long", timeZone: ZONE }).format(now);
  return name.toUpperCase() as Weekday;
}

/** "18:30" becomes "6:30 pm". */
export function time(value: string): string {
  const [hours = 0, minutes = 0] = value.split(":").map(Number);
  const suffix = hours < 12 ? "am" : "pm";
  const hour = hours % 12 === 0 ? 12 : hours % 12;
  return `${hour}${minutes ? `:${String(minutes).padStart(2, "0")}` : ""} ${suffix}`;
}

/** The text for one day, e.g. "6 am – 12:30 pm, 4 pm – 8 pm", "Open 24 hours" or "Closed". */
export function hoursOn(day: Weekday, hours: OpeningHours): string {
  const slots = hours.slots.filter((slot) => slot.day === day);
  if (slots.length === 0) {
    return "Closed";
  }
  return slots
    .map((slot) => {
      if (slot.opensAt === "00:00" && slot.closesAt === "00:00") {
        return "Open 24 hours";
      }
      const overnight = slot.closesAt <= slot.opensAt;
      return `${time(slot.opensAt)} – ${time(slot.closesAt)}${overnight ? " (next day)" : ""}`;
    })
    .join(", ");
}

/** "17 Dec 2026". Works for timestamps and for plain dates such as "2026-12-17". */
export function date(value: string): string {
  return new Intl.DateTimeFormat("en-IN", { day: "numeric", month: "short", year: "numeric", timeZone: ZONE })
    .format(new Date(value));
}

/** Plain dates ("2026-12-09") are read as that day in Coimbatore, never shifted by the phone's time zone. */
function parts(day: string) {
  const [year, month, dayOfMonth] = day.split("-").map(Number);
  return { year: year!, month: month!, day: dayOfMonth! };
}

const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];

/**
 * "18 Dec 2026", "9 – 22 Dec 2026", "28 Jan – 1 Feb 2027" or "30 Dec 2026 – 2 Jan 2027",
 * then the times when they were announced: "18 Dec 2026, 10 am – 4 pm".
 */
export function eventDates(event: Pick<EventCard, "startDate" | "endDate" | "startTime" | "endTime">): string {
  const start = parts(event.startDate);
  const end = event.endDate && event.endDate !== event.startDate ? parts(event.endDate) : null;
  let text: string;
  if (!end) {
    text = `${start.day} ${MONTHS[start.month - 1]} ${start.year}`;
  } else if (start.year !== end.year) {
    text = `${start.day} ${MONTHS[start.month - 1]} ${start.year} – ${end.day} ${MONTHS[end.month - 1]} ${end.year}`;
  } else if (start.month !== end.month) {
    text = `${start.day} ${MONTHS[start.month - 1]} – ${end.day} ${MONTHS[end.month - 1]} ${end.year}`;
  } else {
    text = `${start.day} – ${end.day} ${MONTHS[end.month - 1]} ${end.year}`;
  }
  if (event.startTime) {
    text += `, ${time(event.startTime)}${event.endTime ? ` – ${time(event.endTime)}` : ""}`;
  }
  return text;
}

/** The big day number and month for an event card: { day: "18", month: "Dec" }. */
export function calendarLeaf(startDate: string): { day: string; month: string } {
  const start = parts(startDate);
  return { day: String(start.day), month: MONTHS[start.month - 1]! };
}

const PRICE_WORDS = ["", "Budget", "Moderate", "Pricey", "Expensive"];

export function price(level: number | null): { symbols: string; words: string } | null {
  return level ? { symbols: "₹".repeat(level), words: PRICE_WORDS[level] ?? "" } : null;
}

/** The grey line under a card's name. Only facts we really have, never guesses. The veg mark is drawn next to it. */
export function cardDetails(place: PlaceCard): string {
  if (place.restaurant) {
    const parts = [place.restaurant.cuisines.map((cuisine) => cuisine.name).join(", ") || place.category.name];
    const cost = price(place.restaurant.priceLevel);
    if (cost) {
      parts.push(cost.symbols);
    }
    return parts.join(" • ");
  }
  return place.category.name;
}

/**
 * Some research leads carry a note instead of an area ("Branch not yet confirmed",
 * "Multiple branches"). Those are shown as they are, and left out of map searches.
 */
export function isAreaName(text: string | null): text is string {
  return !!text && !/confirmed|multiple|;|coimbatore/i.test(text);
}

/** "R.S. Puram, Coimbatore", "Branch not yet confirmed", or the district for places outside the city. */
export function whereText(place: Pick<PlaceCard, "area" | "locality" | "scope">): string {
  const area = place.locality?.name ?? place.area;
  if (place.scope === "DISTRICT") {
    return area ? `${area} · District trip` : "District trip";
  }
  if (!area) {
    return "Coimbatore";
  }
  return isAreaName(area) ? `${area}, Coimbatore` : area;
}

export interface Label {
  text: string;
  explanation: string;
}

/** Plain words for how sure we are, as the research document asks (section 16.5). */
export function verificationLabel(verification: Verification): Label {
  switch (verification) {
    case "VERIFIED":
      return { text: "Verified", explanation: "Checked against the official website or contact, including the map pin." };
    case "PLATFORM_CONFIRMED":
      return { text: "Platform-confirmed", explanation: "Seen as an active listing on the brand's own store list, or on a booking, delivery or ticket site." };
    default:
      return {
        text: "Needs verification",
        explanation: "We know the name and the kind of place. The branch, address and opening status are not yet confirmed.",
      };
  }
}

export function closureLabel(closure: Closure | null): string | null {
  if (closure === "TEMPORARILY_CLOSED") {
    return "Temporarily closed";
  }
  if (closure === "PERMANENTLY_CLOSED") {
    return "Permanently closed";
  }
  return null;
}

export function directionsUrl(latitude: number, longitude: number): string {
  return `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`;
}

export function mapUrl(latitude: number, longitude: number): string {
  return `https://www.openstreetmap.org/?mlat=${latitude}&mlon=${longitude}#map=16/${latitude}/${longitude}`;
}

/** A Google Maps search, for places that do not have a checked map pin yet. */
export function mapSearchUrl(text: string): string {
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(text)}`;
}

/** What to type into a map search for a place: its name, area and city. */
export function mapQuery(place: Pick<PlacePage, "name" | "area" | "locality">): string {
  const area = place.locality?.name ?? (isAreaName(place.area) ? place.area : null);
  return [place.name, area, "Coimbatore"].filter(Boolean).join(", ");
}

/** A web search limited to one site, e.g. this restaurant on zomato.com. */
export function googleSearchUrl(text: string): string {
  return `https://www.google.com/search?q=${encodeURIComponent(text)}`;
}

export function siteSearchUrl(site: string, text: string): string {
  return `https://www.google.com/search?q=${encodeURIComponent(`${text} site:${site}`)}`;
}

/** Live prices and rooms are on Booking.com; we never copy them. */
export function bookingSearchUrl(text: string): string {
  return `https://www.booking.com/searchresults.html?ss=${encodeURIComponent(text)}`;
}

export function isWebAddress(text: string | null): text is string {
  return !!text && /^https?:\/\/\S+$/.test(text);
}

/** Only addresses inside our own site, so a link cannot send people to a fake login page. */
export function safeNextPath(next: string | null): string {
  return next && next.startsWith("/") && !next.startsWith("//") && !next.startsWith("/\\") ? next : "/";
}
