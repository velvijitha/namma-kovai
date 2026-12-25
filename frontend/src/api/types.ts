// The JSON the backend sends. Field names match the Java records in backend/.../dto.

export type PlaceType = "DESTINATION" | "RESTAURANT" | "LISTING";

/** The top-level parts of the site. Same list as backend/.../category/Section.java. */
export type Section =
  | "FOOD" | "STAYS" | "VISIT" | "SHOPPING" | "EDUCATION" | "CAREERS" | "HEALTH"
  | "ENTERTAINMENT" | "SPORTS" | "SERVICES" | "TRANSPORT" | "EVENTS";

/**
 * How sure we are about a listing:
 * VERIFIED = checked against the official website or contact, map pin included;
 * PLATFORM_CONFIRMED = seen as an active listing on a booking, delivery or ticket site on a known day;
 * NEEDS_VERIFICATION = a known name from our research, with the details not yet checked.
 */
export type Verification = "VERIFIED" | "PLATFORM_CONFIRMED" | "NEEDS_VERIFICATION";

/** A known closure. null means no closure is known, NOT "open now". */
export type Closure = "TEMPORARILY_CLOSED" | "PERMANENTLY_CLOSED";

/** CITY = inside Coimbatore; DISTRICT = a trip out of town (Valparai, Anaikatti ...). */
export type Scope = "CITY" | "DISTRICT";

export type VegType = "PURE_VEG" | "VEG_AND_NON_VEG";

export type PlaceSort = "SUGGESTED" | "NAME" | "NEWEST" | "RATING" | "NEAREST";

/** Which filters make sense for a section right now. */
export interface FilterOptions {
  priceLevels: number[];
  /** How many places have a review. */
  reviewed: number;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface Category {
  id: number;
  kind: "DESTINATION" | "RESTAURANT" | "LISTING" | "EVENT";
  section: Section;
  name: string;
  slug: string;
  description: string | null;
}

/** A category in the category list, with its number of public places (or upcoming events). */
export interface CategoryCount extends Category {
  count: number;
}

export interface Cuisine {
  id: number;
  name: string;
  slug: string;
}

export interface AreaRef {
  slug: string;
  name: string;
}

/** A link to a place page; null when the place is not public. */
export type PlaceRef = AreaRef;

export interface Area {
  id: number;
  slug: string;
  name: string;
  description: string | null;
  placeCount: number;
  /** Only on the page of one area. */
  placesBySection: Partial<Record<Section, number>> | null;
}

export interface Image {
  id: number;
  url: string;
  thumbnailUrl: string;
  altText: string;
  credit: string;
  license: string;
  sourceUrl: string | null;
  sortOrder: number;
  cover: boolean;
}

export interface DestinationInfo {
  hiddenGem: boolean;
  entryFeeNote: string | null;
}

export interface RestaurantInfo {
  priceLevel: number | null;
  vegType: VegType | null;
  cuisines: Cuisine[];
}

export interface PlaceCard {
  id: number;
  type: PlaceType;
  name: string;
  slug: string;
  shortDescription: string;
  category: Category;
  area: string | null;
  locality: AreaRef | null;
  scope: Scope;
  /** null together with longitude: no checked map pin yet, so we offer a map search instead. */
  latitude: number | null;
  longitude: number | null;
  coverImage: Image | null;
  averageRating: number | null;
  reviewCount: number;
  verification: Verification;
  closure: Closure | null;
  destination: DestinationInfo | null;
  restaurant: RestaurantInfo | null;
}

export type Weekday = "MONDAY" | "TUESDAY" | "WEDNESDAY" | "THURSDAY" | "FRIDAY" | "SATURDAY" | "SUNDAY";

export interface OpeningHours {
  verifiedOn: string;
  source: string;
  slots: { day: Weekday; opensAt: string; closesAt: string }[];
}

export interface PlacePage extends Omit<PlaceCard, "coverImage"> {
  description: string | null;
  address: string | null;
  phone: string | null;
  websiteUrl: string | null;
  source: string | null;
  /** The day of the check or platform sighting; null while it needs verification. */
  verifiedOn: string | null;
  openingHours: OpeningHours | null;
  images: Image[];
}

export type EventMode = "IN_PERSON" | "ONLINE" | "HYBRID";
export type EventStatus = "PUBLISHED" | "POSTPONED" | "CANCELLED";

export interface EventCard {
  id: number;
  slug: string;
  title: string;
  summary: string;
  category: Category;
  startDate: string;
  endDate: string | null;
  /** Times are null when they were not announced. */
  startTime: string | null;
  endTime: string | null;
  dateNote: string | null;
  venueName: string | null;
  venue: PlaceRef | null;
  locality: AreaRef | null;
  mode: EventMode | null;
  priceNote: string | null;
  status: EventStatus;
  verification: Verification;
}

export interface EventPage extends EventCard {
  description: string | null;
  organizerName: string | null;
  organizerUrl: string | null;
  registrationUrl: string | null;
  registrationDeadline: string | null;
  audience: string | null;
  sourceUrl: string;
  /** null while the event needs verification. */
  checkedOn: string | null;
}

export interface Review {
  id: number;
  rating: number;
  title: string | null;
  body: string | null;
  authorName: string;
  createdAt: string;
}

export interface OwnReview {
  id: number;
  placeId: number;
  placeName: string;
  placeSlug: string;
  rating: number;
  title: string | null;
  body: string | null;
  status: "VISIBLE" | "HIDDEN";
  moderationReason: string | null;
  createdAt: string;
}

export type SubmissionType = "PLACE_CORRECTION" | "EVENT_CORRECTION" | "NEW_LISTING" | "NEW_EVENT";

export interface Submission {
  id: number;
  type: SubmissionType;
  status: "PENDING" | "APPROVED" | "REJECTED";
  place: PlaceRef | null;
  eventSlug: string | null;
  eventTitle: string | null;
  details: {
    message: string;
    evidenceUrl: string;
    name: string | null;
    categoryId: number | null;
    categoryName: string | null;
    area: string | null;
  };
  reviewerNote: string | null;
  createdAt: string;
  reviewedAt: string | null;
}

/** A place picked for this user, and what they like about it, e.g. ["Biryani", "Peelamedu"]. */
export interface Recommendation {
  place: PlaceCard;
  because: string[];
}

export interface User {
  id: number;
  email: string;
  displayName: string;
  roles: ("CITIZEN" | "ADMIN")[];
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: User;
}
