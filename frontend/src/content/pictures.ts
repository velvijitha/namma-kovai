import type { AreaRef, Category, Image, RestaurantInfo, Section } from "../api/types";
import credits from "./example-photos.json";

/*
 * Pictures for listings that have no photo of their own yet.
 *
 * Most places in the directory have never been photographed under a free licence, so a card would
 * otherwise be an empty box. Instead it shows an example photo of the same kind of thing (a plate
 * of biryani for a biryani house, a dentist's chair for a dental clinic) and says so: the card
 * reads "Example photo", and the place page explains it and credits the photographer.
 *
 * The photos come from Wikimedia Commons; scripts/photos/get-example-photos.mjs downloads them and
 * writes example-photos.json. Every one is CC0, CC BY, CC BY-SA or public domain.
 */

interface Credit {
  alt: string;
  author: string;
  licence: string;
  source: string;
  width: number;
  height: number;
}

/** What the website needs to show a photo, whether it is the place's own or an example. */
export interface Picture {
  id: string;
  src: string;
  /** A larger copy, for the top of a place page. */
  large: string;
  /** Widths for the browser to choose from, when there is more than one copy ("a.webp 800w, b.webp 1920w"). */
  srcSet?: string;
  alt: string;
  credit: string;
  licence: string;
  source: string | null;
  /** True when the photo shows something like the place, not the place itself. */
  example: boolean;
}

const CREDITS = credits as Record<string, Credit>;

/** "biryani" → ["biryani-1", "biryani-2", ...]: the ids are numbered within each subject. */
const SUBJECTS = new Map<string, string[]>();
for (const id of Object.keys(CREDITS)) {
  const subject = id.replace(/-\d+$/, "");
  SUBJECTS.set(subject, [...(SUBJECTS.get(subject) ?? []), id]);
}

export function examplePicture(id: string): Picture | null {
  const credit = CREDITS[id];
  if (!credit) {
    return null;
  }
  const full = `/photos/${id}.webp`;
  // Wide photos also have an 800 px copy (see scripts/photos); phones load that one.
  const small = credit.width > 800 ? `/photos/${id}-small.webp` : full;
  return {
    id, src: small, large: full, srcSet: small === full ? undefined : `${small} 800w, ${full} ${credit.width}w`,
    alt: credit.alt, credit: credit.author, licence: credit.licence, source: credit.source, example: true,
  };
}

export function ownPicture(image: Image): Picture {
  return {
    id: `image-${image.id}`, src: image.thumbnailUrl, large: image.url, alt: image.altText, credit: image.credit,
    licence: image.license, source: image.sourceUrl, example: false,
  };
}

/** Every example photo, for the credits page. */
export function allExamplePictures(): Picture[] {
  return Object.keys(CREDITS).map((id) => examplePicture(id)!);
}

/* ---------- which subjects fit which place ---------- */

/** Dishes we never show for a pure vegetarian place, or for one whose menu we do not know. */
const MEAT = new Set([
  "biryani", "mutton", "fish", "prawn", "tandoori", "chicken65", "chicken", "friedchicken", "shawarma", "egg",
  "steak", "burger", "sushi",
]);

/** Words in a name that say more than the category does: "Ambur Star Biryani", "Zwarma", "KFC". */
const BY_NAME: [RegExp, string[]][] = [
  [/biriyani|biryani|thalappakatti/i, ["biryani"]],
  [/shawarma|zwarma|arabi|mandi|karama/i, ["shawarma"]],
  [/\bkfc\b|chicking|popeyes|fried chicken/i, ["friedchicken"]],
  [/pizza|domino/i, ["pizza"]],
  [/burger|mcdonald/i, ["burger"]],
  [/subway|sandwich/i, ["sandwich"]],
  [/momo/i, ["momo"]],
  [/barbe?que|grill/i, ["tandoori"]],
  [/\bfish|sea ?foods?|neydhal|coast/i, ["fish", "prawn"]],
  [/parotta|kothu/i, ["parotta", "kothu"]],
  [/waffle/i, ["waffle"]],
  [/ice ?cream|baskin|cream stone|gelato|scoop/i, ["icecream"]],
  [/cake|bakes|bakery|baker/i, ["cake"]],
  [/sweets/i, ["sweets"]],
  [/juice|smoothie/i, ["juice"]],
  [/\b(tea|chai)\b/i, ["tea"]],
  [/coffee|starbucks|\bcafe\b|cafe$/i, ["cafe"]],
  [/chaat|pani ?puri/i, ["chaat"]],
];

const BY_CUISINE: Record<string, string[]> = {
  biryani: ["biryani"],
  hyderabadi: ["biryani"],
  kongu: ["chicken", "mutton", "chicken65", "parotta", "meals"],
  chettinad: ["chicken", "mutton", "chicken65", "parotta"],
  andhra: ["chicken", "chicken65", "meals"],
  "south-indian": ["dosa", "idli", "meals", "tiffin", "poori", "parotta"],
  kerala: ["fish", "prawn", "parotta", "meals"],
  seafood: ["fish", "prawn"],
  "north-indian": ["thali", "chole", "tandoori"],
  barbecue: ["tandoori"],
  chinese: ["friedrice", "noodles"],
  "indo-chinese": ["friedrice", "noodles", "chicken65"],
  "pan-asian": ["noodles", "dimsum"],
  thai: ["noodles"],
  japanese: ["sushi"],
  "italian-pizza": ["pizza", "pasta"],
  continental: ["pasta", "steak", "salad"],
  "middle-eastern": ["shawarma"],
  "fast-food": ["burger", "sandwich", "friedchicken"],
  "bakery-desserts": ["cake", "waffle", "icecream"],
  beverages: ["juice", "cafe"],
  healthy: ["salad"],
};

const BY_CATEGORY: Record<string, string[]> = {
  // Food
  bakery: ["cake", "snacks"],
  desserts: ["icecream", "waffle", "cake"],
  "tea-juice": ["tea", "juice"],
  cafe: ["cafe"],
  "street-food": ["chaat", "snacks"],
  buffet: ["buffet", "diningroom"],
  "hotel-dining": ["diningroom", "buffet"],
  restobar: ["bar"],
  "food-court": ["foodcourt"],
  mess: ["meals", "parotta", "chicken"],
  "local-food-spot": ["parotta", "tiffin", "chaat"],
  // Stays
  "premium-hotels": ["lobby", "hotelpool", "room"],
  "business-hotels": ["room", "lobby"],
  "mid-range-hotels": ["room"],
  "budget-stays": ["room"],
  hostels: ["hostel"],
  "service-apartments": ["sofa", "room"],
  homestays: ["sofa", "room"],
  resorts: ["hotelpool"],
  // Visit
  temples: ["gopuram"],
  "museums-culture": ["science", "library"],
  "parks-nature": ["path", "flowers", "waterfall"],
  "waterfalls-dams": ["waterfall"],
  "hills-wildlife": ["tea-garden", "gaur"],
  "theme-parks": ["slide"],
  "tourist-attractions": ["gopuram", "path"],
  // Shopping
  malls: ["foodcourt", "popcorn"],
  markets: ["vegetables", "flowers"],
  textiles: ["saree", "silk"],
  jewellery: ["jewellery"],
  electronics: ["phones", "router", "laptop"],
  "books-sports": ["books", "shuttle"],
  "home-furniture": ["sofa"],
  // Education
  universities: ["lecture", "library"],
  "engineering-colleges": ["machine", "lecture", "laptop"],
  "arts-science-colleges": ["library", "lecture"],
  "medical-colleges": ["stethoscope", "lab"],
  "law-colleges": ["library", "books"],
  schools: ["corridor", "pencils", "chalk"],
  polytechnics: ["machine", "workshop"],
  "agri-vet": ["lab", "library"],
  // Training and careers
  "it-training": ["laptop"],
  "exam-coaching": ["exam", "chalk"],
  "government-exams": ["exam", "files"],
  "medical-entrance": ["stethoscope", "lab"],
  "language-coaching": ["books"],
  "tech-parks": ["office", "laptop"],
  incubators: ["laptop", "hackathon"],
  coworking: ["laptop"],
  // Health
  hospitals: ["theatre", "stethoscope"],
  "government-hospitals": ["stethoscope", "theatre"],
  "specialty-hospitals": ["theatre", "xray"],
  "eye-care": ["glasses"],
  clinics: ["stethoscope"],
  dental: ["dental"],
  "skin-clinics": ["stethoscope"],
  physiotherapy: ["physio"],
  "orthopaedic-clinics": ["xray"],
  maternity: ["baby"],
  "children-clinics": ["toys", "baby"],
  diagnostics: ["lab", "xray"],
  "blood-banks": ["blood"],
  pharmacies: ["pharmacy"],
  veterinary: ["puppy"],
  // Entertainment
  cinemas: ["cinema", "popcorn"],
  gaming: ["arcade"],
  "play-centres": ["toys", "arcade"],
  halls: ["lecture"],
  "hobby-classes": ["pencils"],
  // Sports
  stadiums: ["stadium", "track"],
  "sports-academies": ["cricket", "shuttle", "track"],
  turfs: ["turf"],
  gyms: ["gym"],
  badminton: ["shuttle"],
  swimming: ["pool"],
  courts: ["tennis", "shuttle"],
  athletics: ["track"],
  // Services
  "government-offices": ["files"],
  "police-safety": ["police", "policejeep"],
  banks: ["rupees", "coins"],
  "post-courier": ["post"],
  legal: ["files", "books"],
  "vehicle-services": ["workshop", "petrol"],
  pets: ["puppy", "fishtank"],
  weddings: ["garland", "flowers"],
  essentials: ["grocery"],
  connectivity: ["router"],
  "family-care": ["toys"],
  // Transport
  airport: ["plane"],
  "railway-stations": ["platform", "train"],
  "bus-stands": ["busstand", "bus"],
  "taxis-rentals": ["auto", "taxi"],
  "ev-charging": ["charger"],
  "travel-agencies": ["plane", "bus"],
  parking: ["auto"],
};

const BY_SECTION: Partial<Record<Section, string[]>> = {
  FOOD: ["diningroom", "meals"],
  STAYS: ["room"],
  VISIT: ["path"],
  SHOPPING: ["vegetables"],
  EDUCATION: ["library"],
  CAREERS: ["laptop"],
  HEALTH: ["stethoscope"],
  ENTERTAINMENT: ["cinema"],
  SPORTS: ["track"],
  SERVICES: ["files"],
  TRANSPORT: ["bus"],
};

/** The minimum a card or page gives us. */
export interface PlaceLike {
  id: number;
  name: string;
  category: Category;
  restaurant: RestaurantInfo | null;
}

function placeSubjects(place: PlaceLike): string[] {
  const named = BY_NAME.filter(([pattern]) => pattern.test(place.name)).flatMap(([, subjects]) => subjects);
  const { slug, section } = place.category;

  if (section === "FOOD") {
    const vegType = place.restaurant?.vegType ?? null;
    const fromCuisines = (place.restaurant?.cuisines ?? []).flatMap((cuisine) => BY_CUISINE[cuisine.slug] ?? []);
    let subjects = [...named, ...(BY_CATEGORY[slug] ?? []), ...fromCuisines];
    if (vegType === "PURE_VEG") {
      subjects = subjects.filter((subject) => !MEAT.has(subject));
    } else if (vegType === null) {
      // We do not know the menu, so no meat unless the name itself says so ("... Biryani").
      subjects = subjects.filter((subject) => !MEAT.has(subject) || named.includes(subject));
    }
    if (subjects.length === 0) {
      subjects = vegType === "PURE_VEG" ? ["meals", "dosa", "idli"] : ["diningroom", "meals"];
    }
    return subjects;
  }
  if (slug === "worship") {
    if (/church|cathedral|\bcsi\b|\bst\.? /i.test(place.name)) return ["church"];
    if (/mosque|masjid|jama|pallivasal|dargah/i.test(place.name)) return ["mosque"];
    return ["gopuram"];
  }
  if (slug === "banks" && /state bank|\bsbi\b/i.test(place.name)) {
    return ["sbi"];
  }
  if (slug === "vehicle-services" && /petrol|fuel|\bhp\b|indian oil|bharat petroleum|bunk/i.test(place.name)) {
    return ["petrol"];
  }
  return BY_CATEGORY[slug] ?? BY_SECTION[section] ?? ["path"];
}

/** Each place gets the same photo every time, but neighbours in a list usually get different ones. */
function candidates(place: PlaceLike): string[] {
  const ids = [...new Set(placeSubjects(place))].flatMap((subject) => SUBJECTS.get(subject) ?? []);
  if (ids.length === 0) {
    return [];
  }
  const start = (place.id * 7919) % ids.length;
  return [...ids.slice(start), ...ids.slice(0, start)];
}

export function placeExample(place: PlaceLike, preferred?: string | null): Picture | null {
  const options = candidates(place);
  const id = preferred && options.includes(preferred) ? preferred : options[0];
  return id ? examplePicture(id) : null;
}

/**
 * Example photos for a whole list at once, so that two cards side by side do not show the same
 * plate of biryani. Places with their own photo keep it.
 */
export function listPictures(places: (PlaceLike & { coverImage: Image | null })[]): Map<number, Picture | null> {
  const chosen = new Map<number, Picture | null>();
  const recent: string[] = [];
  for (const place of places) {
    if (place.coverImage) {
      chosen.set(place.id, ownPicture(place.coverImage));
      continue;
    }
    const options = candidates(place);
    const id = options.find((option) => !recent.includes(option)) ?? options[0];
    chosen.set(place.id, id ? examplePicture(id) : null);
    if (id) {
      recent.push(id);
      if (recent.length > 8) recent.shift();
    }
  }
  return chosen;
}

/* ---------- events and areas ---------- */

const EVENT_SUBJECTS: Record<string, string[]> = {
  "college-event": ["lecture", "conference"],
  "technical-symposium": ["conference"],
  hackathon: ["hackathon", "laptop"],
  "coding-contest": ["laptop", "hackathon"],
  workshop: ["laptop", "hackathon"],
  competition: ["hackathon"],
  "cultural-event": ["kolam", "concert"],
  meetup: ["laptop"],
  conference: ["conference"],
  "startup-event": ["conference", "laptop"],
  "job-fair": ["conference"],
  exhibition: ["science"],
  concert: ["concert"],
  comedy: ["concert"],
  festival: ["kolam", "flowers"],
  "sports-event": ["stadium", "track"],
  community: ["kolam"],
};

export function eventExample(event: { id: number; category: Category }): Picture | null {
  const ids = (EVENT_SUBJECTS[event.category.slug] ?? ["conference"]).flatMap((subject) => SUBJECTS.get(subject) ?? []);
  return ids.length > 0 ? examplePicture(ids[event.id % ids.length]!) : null;
}

const CITY_VIEWS = ["city-night", "city-flyover", "city-hills", "city-arch"];

/**
 * A real photo taken in that neighbourhood when Commons has one. Otherwise a view of another part
 * of the city; its description says what it shows, so nobody mistakes it for the area itself.
 */
export function areaPicture(area: AreaRef & { id?: number }): Picture | null {
  return examplePicture(`area-${area.slug}`)
    ?? examplePicture(CITY_VIEWS[(area.id ?? area.slug.length) % CITY_VIEWS.length]!);
}

/** True when the picture was taken in that area. */
export function isAreaPhoto(picture: Picture | null, area: AreaRef): boolean {
  return picture?.id === `area-${area.slug}`;
}
