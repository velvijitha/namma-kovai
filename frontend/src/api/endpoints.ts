import { api } from "./client";
import type {
  Area, AuthResponse, CategoryCount, Cuisine, EventCard, EventPage, OwnReview, Page, PlaceCard, PlacePage, Review,
  Scope, Section, Submission, SubmissionType, User, VegType,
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
  q?: string;
  page?: number;
  size?: number;
}

/** The backend refuses more than 50 per page. */
export const MAX_PAGE_SIZE = 50;

export async function listPlaces(filter: PlaceFilter = {}) {
  return (await api.get<Page<PlaceCard>>("/places", { params: filter })).data;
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
