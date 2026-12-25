import { api } from "../api/client";
import type {
  Closure, EventMode, EventPage, Image, OpeningHours, Page, PlaceType, RestaurantInfo, DestinationInfo, Scope, Section, Submission,
  Verification, VegType,
} from "../api/types";

// The admin part of the backend. Every address here answers 403 unless the login has the ADMIN role,
// so hiding these pages in the browser is only for tidiness; the lock is on the server.

export type PlaceStatus = "DRAFT" | "ACTIVE" | "ARCHIVED";
export type AdminEventStatus = "DRAFT" | "PUBLISHED" | "POSTPONED" | "CANCELLED" | "ARCHIVED";

export interface PopularPlace {
  id: number;
  name: string;
  people: number;
}

export interface SectionHealth {
  section: Section;
  listings: number;
  withPhoto: number;
  withDetails: number;
  checked: number;
}

export interface Overview {
  waiting: { suggestions: number; oldestSuggestion: string | null; draftPlaces: number; draftEvents: number };
  totals: {
    places: number; archivedPlaces: number; upcomingEvents: number; users: number; newUsers: number;
    reviews: number; newReviews: number; hiddenReviews: number; saves: number;
  };
  sections: SectionHealth[];
  mostOpened: PopularPlace[];
  mostSaved: PopularPlace[];
}

export interface AdminSubmission extends Submission {
  userId: number;
  /** The entry to edit, also when it is hidden from visitors. */
  placeId: number | null;
  eventId: number | null;
}

export interface AdminReview {
  id: number;
  placeId: number;
  placeName: string;
  authorName: string;
  rating: number;
  title: string | null;
  body: string | null;
  status: "VISIBLE" | "HIDDEN";
  moderationReason: string | null;
  createdAt: string;
}

export interface PlaceRow {
  id: number;
  type: PlaceType;
  status: PlaceStatus;
  name: string;
  slug: string;
  categoryName: string;
  area: string | null;
  verification: Verification;
  reviewCount: number;
  createdAt: string;
}

export interface PlaceDetails {
  categoryId: number;
  name: string;
  shortDescription: string;
  description: string | null;
  address: string | null;
  area: string | null;
  areaId: number | null;
  latitude: number | null;
  longitude: number | null;
  scope: Scope;
  phone: string | null;
  websiteUrl: string | null;
  source: string | null;
  verification: Verification;
  verifiedOn: string | null;
  closure: Closure | null;
}

export interface AdminPlace {
  id: number;
  type: PlaceType;
  status: PlaceStatus;
  /** Sent back with every change, so two administrators cannot overwrite each other. */
  version: number;
  slug: string;
  details: PlaceDetails;
  destination: DestinationInfo | null;
  restaurant: RestaurantInfo | null;
  openingHours: OpeningHours | null;
}

export interface PlaceInput {
  slug: string | null;
  details: { [Field in keyof PlaceDetails]: PlaceDetails[Field] | null };
  version: number | null;
  hiddenGem?: boolean;
  entryFeeNote?: string | null;
  priceLevel?: number | null;
  vegType?: VegType | null;
  cuisineIds?: number[];
}

export interface AdminEvent {
  id: number;
  status: AdminEventStatus;
  version: number;
  event: Omit<EventPage, "status"> & { status: AdminEventStatus };
  categoryId: number;
  venuePlaceId: number | null;
  areaId: number | null;
}

export interface EventInput {
  slug: string | null;
  categoryId: number | null;
  title: string | null;
  summary: string | null;
  description: string | null;
  organizerName: string | null;
  organizerUrl: string | null;
  mode: EventMode | null;
  venueName: string | null;
  venuePlaceId: number | null;
  areaId: number | null;
  startDate: string | null;
  endDate: string | null;
  startTime: string | null;
  endTime: string | null;
  dateNote: string | null;
  registrationUrl: string | null;
  registrationDeadline: string | null;
  priceNote: string | null;
  audience: string | null;
  sourceUrl: string | null;
  verification: Verification;
  checkedOn: string | null;
  version: number | null;
}

export interface PhotoDetails {
  altText: string;
  credit: string;
  license: string;
  sourceUrl: string;
}

export type LogEntity = "USER" | "PLACE" | "PLACE_IMAGE" | "REVIEW" | "EVENT" | "SUBMISSION";

export interface LogEntry {
  id: number;
  /** null when the system itself made the change, for example the weekly map check. */
  actorName: string | null;
  action: string;
  entityType: LogEntity;
  entityId: number;
  before: unknown;
  after: unknown;
  createdAt: string;
}

export interface MapCheck {
  id: number;
  trigger: "SCHEDULE" | "ADMIN";
  status: "SUCCEEDED" | "FAILED";
  startedAt: string;
  mapDate: string | null;
  elements: number;
  added: number;
  alreadyListed: number;
  duplicates: number;
  notSorted: number;
  failed: number;
  addedPlaces: { id: number; name: string }[];
  missingPlaces: { id: number; name: string; source: string | null }[];
  message: string | null;
}

/** Leaves out empty filters, so the address stays short. */
type Params = Record<string, string | number | undefined>;
const get = async <T>(path: string, params?: Params) => (await api.get<T>(`/admin${path}`, { params })).data;
const post = async <T>(path: string, body?: unknown) => (await api.post<T>(`/admin${path}`, body)).data;

export const getOverview = () => get<Overview>("/overview");

export const listSubmissions = (status: Submission["status"], page: number) =>
  get<Page<AdminSubmission>>("/submissions", { status, page, size: 10 });
export const getSubmission = (id: number) => get<AdminSubmission>(`/submissions/${id}`);
export const decide = (id: number, decision: "approve" | "reject", note: string) =>
  post<AdminSubmission>(`/submissions/${id}/${decision}`, { note });

export const listReviews = (status: AdminReview["status"] | undefined, page: number) =>
  get<Page<AdminReview>>("/reviews", { status, page, size: 10 });
export const hideReview = (id: number, reason: string) => post<AdminReview>(`/reviews/${id}/hide`, { reason });
export const unhideReview = (id: number) => post<AdminReview>(`/reviews/${id}/unhide`);

export interface PlaceSearch {
  q?: string;
  status?: string;
  verification?: string;
  section?: string;
  page: number;
}

export const listPlaces = (search: PlaceSearch) => get<Page<PlaceRow>>("/places", { ...search, size: 25 });
export const getPlace = (id: number) => get<AdminPlace>(`/places/${id}`);

/** Destinations, restaurants and listings have their own addresses, because each has fields of its own. */
const FOLDER: Record<PlaceType, string> = { DESTINATION: "destinations", RESTAURANT: "restaurants", LISTING: "listings" };

export async function savePlace(type: PlaceType, id: number | null, input: PlaceInput) {
  const path = `/admin/${FOLDER[type]}`;
  return (id === null ? await api.post<AdminPlace>(path, input) : await api.put<AdminPlace>(`${path}/${id}`, input)).data;
}

export const changePlace = (id: number, action: "publish" | "archive" | "restore") => post<AdminPlace>(`/places/${id}/${action}`);

/** null removes the hours: the website then says "Hours not verified". */
export async function saveHours(id: number, hours: OpeningHours | null) {
  const path = `/admin/places/${id}/opening-hours`;
  return (hours ? await api.put<AdminPlace>(path, hours) : await api.delete<AdminPlace>(path)).data;
}

export const listPhotos = (placeId: number) => get<Image[]>(`/places/${placeId}/images`);

export async function addPhoto(placeId: number, file: File, details: PhotoDetails) {
  const form = new FormData();
  form.append("file", file);
  // The order of the gallery: a new photo goes to the end.
  for (const [field, value] of Object.entries(details)) {
    if (value.trim()) {
      form.append(field, value.trim());
    }
  }
  return (await api.post<Image>(`/admin/places/${placeId}/images`, form)).data;
}

export const makeCover = (photoId: number) => post<Image>(`/images/${photoId}/cover`);
export const deletePhoto = async (photoId: number) => void (await api.delete(`/admin/images/${photoId}`));

export const listEvents = (status: string | undefined, page: number) => get<Page<AdminEvent>>("/events", { status, page, size: 25 });
export const getEvent = (id: number) => get<AdminEvent>(`/events/${id}`);
export const saveEvent = async (id: number | null, input: EventInput) =>
  (id === null ? await api.post<AdminEvent>("/admin/events", input) : await api.put<AdminEvent>(`/admin/events/${id}`, input)).data;
export type EventAction = "publish" | "postpone" | "cancel" | "archive" | "restore";
export const changeEvent = (id: number, action: EventAction) => post<AdminEvent>(`/events/${id}/${action}`);

export const listLog = (entityType: string | undefined, page: number) =>
  get<Page<LogEntry>>("/audit-logs", { entityType, page, size: 25 });

export const listMapChecks = () => get<MapCheck[]>("/osm-sync/runs");
export const startMapCheck = () => post<{ message: string }>("/osm-sync/runs");
