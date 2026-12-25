import { api } from "./client";
import type {
  Area, AuthResponse, CategoryCount, Cuisine, EventCard, EventPage, FilterOptions, OwnReview, Page, PlaceCard, PlacePage,
  PlaceSort, Recommendation, Review, Scope, Section, Submission, SubmissionType, User, VegType,
} from "./types";

/** Every filter of GET /places is optional. Empty values are left out of the address. */
export interface PlaceFilter {
  section?: Section;
  category?: string;
  area?: string;
  scope?: Scope;
  hiddenGem?: boolean;
  veg?: VegType;
  cuisine?: string;
  /** 1 = budget to 4 = expensive. */
  maxPrice?: number;
  minRating?: number;
  /** A point to measure distances from. "within" is in kilometres. */
  lat?: number;
  lng?: number;
  within?: number;
  sort?: PlaceSort;
  q?: string;
  page?: number;
  size?: number;
}

/** The backend refuses more than 50 per page. */
export const MAX_PAGE_SIZE = 50;

export async function listPlaces(filter: PlaceFilter = {}) {
  return (await api.get<Page<PlaceCard>>("/places", { params: filter })).data;
}

/** Corrects typing mistakes: "anapoorna" gives "annapoorna". Null when there is no better idea. */
export async function didYouMean(q: string) {
  return (await api.get<{ text: string | null }>("/places/did-you-mean", { params: { q } })).data.text;
}

export async function getFilterOptions(section: Section) {
  return (await api.get<FilterOptions>("/places/filter-options", { params: { section } })).data;
}

export async function getPlace(slug: string) {
  return (await api.get<PlacePage>(`/places/${encodeURIComponent(slug)}`)).data;
}

export async function listCategories(filter: { section?: Section; kind?: CategoryCount["kind"] } = {}) {
  return (await api.get<CategoryCount[]>("/categories", { params: filter })).data;
}

export async function listCuisines() {
  return (await api.get<Cuisine[]>("/cuisines")).data;
}

export async function listAreas() {
  return (await api.get<Area[]>("/areas")).data;
}

export async function getArea(slug: string) {
  return (await api.get<Area>(`/areas/${encodeURIComponent(slug)}`)).data;
}

export interface EventFilter {
  when?: "UPCOMING" | "PAST";
  category?: string;
  area?: string;
  q?: string;
  page?: number;
  size?: number;
}

export async function listEvents(filter: EventFilter = {}) {
  return (await api.get<Page<EventCard>>("/events", { params: filter })).data;
}

export async function getEvent(slug: string) {
  return (await api.get<EventPage>(`/events/${encodeURIComponent(slug)}`)).data;
}

export async function listReviews(placeId: number, page = 0) {
  return (await api.get<Page<Review>>(`/places/${placeId}/reviews`, { params: { page, size: 10 } })).data;
}

export interface ReviewInput {
  rating: number;
  title?: string;
  body?: string;
}

export async function listMyReviews(placeId?: number) {
  return (await api.get<Page<OwnReview>>("/users/me/reviews", { params: { placeId, size: 50 } })).data;
}

export async function createReview(placeId: number, review: ReviewInput) {
  return (await api.post<OwnReview>(`/places/${placeId}/reviews`, review)).data;
}

export async function updateReview(reviewId: number, review: ReviewInput) {
  return (await api.put<OwnReview>(`/reviews/${reviewId}`, review)).data;
}

export async function deleteReview(reviewId: number) {
  await api.delete(`/reviews/${reviewId}`);
}

/** A correction (with placeSlug or eventSlug) or a new listing (with name and categoryId). */
export interface SuggestionInput {
  type: SubmissionType;
  placeSlug?: string;
  eventSlug?: string;
  name?: string;
  categoryId?: number;
  area?: string;
  message: string;
  evidenceUrl: string;
}

export async function sendSuggestion(suggestion: SuggestionInput) {
  return (await api.post<Submission>("/submissions", suggestion)).data;
}

export async function listMySuggestions() {
  return (await api.get<Submission[]>("/submissions/mine")).data;
}

/** Saved places, last saved first. */
export async function listFavourites(page = 0) {
  return (await api.get<Page<PlaceCard>>("/users/me/favourites", { params: { page, size: 12 } })).data;
}

/** Only the IDs, to fill the bookmarks in any list. */
export async function listFavouriteIds() {
  return (await api.get<number[]>("/users/me/favourites/ids")).data;
}

export async function addFavourite(placeId: number) {
  await api.put(`/users/me/favourites/${placeId}`);
}

export async function removeFavourite(placeId: number) {
  await api.delete(`/users/me/favourites/${placeId}`);
}

/** The last places this user opened, the newest first. */
export async function listRecentlyViewed() {
  return (await api.get<Page<PlaceCard>>("/users/me/recently-viewed", { params: { size: 8 } })).data;
}

export async function recordView(placeId: number) {
  await api.post(`/users/me/recently-viewed/${placeId}`);
}

export async function clearRecentlyViewed() {
  await api.delete("/users/me/recently-viewed");
}

/** Places this user may like. Empty until they saved or opened three. */
export async function listRecommendations() {
  return (await api.get<Recommendation[]>("/users/me/recommendations")).data;
}

/** The last searches of this user, the newest first. */
export async function listSearches() {
  return (await api.get<string[]>("/users/me/searches")).data;
}

export async function recordSearch(query: string) {
  await api.post("/users/me/searches", { query });
}

export async function clearSearches() {
  await api.delete("/users/me/searches");
}

export async function register(email: string, password: string, displayName: string) {
  return (await api.post<AuthResponse>("/auth/register", { email, password, displayName })).data;
}

export async function login(email: string, password: string) {
  return (await api.post<AuthResponse>("/auth/login", { email, password })).data;
}

export async function logout() {
  await api.post("/auth/logout");
}

export async function updateProfile(displayName: string) {
  return (await api.patch<User>("/users/me", { displayName })).data;
}

export async function changePassword(currentPassword: string, newPassword: string) {
  return (await api.put<AuthResponse>("/users/me/password", { currentPassword, newPassword })).data;
}
