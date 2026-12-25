import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import * as endpoints from "../api/endpoints";
import type { Image, Page, User } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { AdminLayout } from "./AdminLayout";
import * as admin from "./api";
import type { AdminEvent, AdminPlace, AdminReview, AdminSubmission, MapCheck, Overview } from "./api";
import { EventEditPage } from "./EventEditPage";
import { EventsPage } from "./EventsPage";
import { differences } from "./LogPage";
import { MapCheckPage } from "./MapCheckPage";
import { OverviewPage } from "./OverviewPage";
import { safeVersion } from "./parts";
import { PlaceEditPage } from "./PlaceEditPage";
import { PlacesPage } from "./PlacesPage";
import { ReviewsPage } from "./ReviewsPage";
import { SuggestionsPage } from "./SuggestionsPage";

vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));
vi.mock("../api/endpoints");
vi.mock("./api");

const page = <T,>(items: T[]): Page<T> => ({ items, page: 0, size: 10, totalItems: items.length, totalPages: items.length ? 1 : 0 });

const overview: Overview = {
  waiting: { suggestions: 2, oldestSuggestion: "2026-12-17T10:00:00Z", draftPlaces: 0, draftEvents: 1 },
  totals: { places: 2674, archivedPlaces: 104, upcomingEvents: 8, users: 4, newUsers: 4, reviews: 0, newReviews: 0, hiddenReviews: 0, saves: 0 },
  sections: [{ section: "FOOD", listings: 200, withPhoto: 1, withDetails: 50, checked: 0 }], mostOpened: [], mostSaved: [],
};

const suggestion: AdminSubmission = {
  id: 5, type: "NEW_LISTING", status: "PENDING", place: null, eventSlug: null, eventTitle: null, userId: 9, placeId: null, eventId: null,
  details: { message: "It opened last month.", evidenceUrl: "https://example.test/new", name: "Sample Clinic", categoryId: 2, categoryName: "Hospitals", area: "Peelamedu" },
  reviewerNote: null, createdAt: "2026-12-17T10:00:00Z", reviewedAt: null,
};

const place: AdminPlace = {
  id: 7, type: "LISTING", status: "ACTIVE", version: 3, slug: "sample-clinic",
  details: {
    categoryId: 2, name: "Sample Clinic", shortDescription: "A clinic for the tests", description: null, address: null, area: "Peelamedu", areaId: 1,
    latitude: null, longitude: null, scope: "CITY", phone: null, websiteUrl: null, source: "https://example.test/new",
    verification: "NEEDS_VERIFICATION", verifiedOn: null, closure: null,
  },
  destination: null, restaurant: null, openingHours: null,
};

const photo: Image = {
  id: 31, url: "/media/a.jpg", thumbnailUrl: "/media/a-small.jpg", altText: "The front door", credit: "Tester", license: "Own photo",
  sourceUrl: null, sortOrder: 0, cover: true,
};

function show(address: string, roles: User["roles"] | null = ["CITIZEN", "ADMIN"]) {
  vi.mocked(useAuth).mockReturnValue({ user: roles && ({ id: 1, displayName: "Tester", roles } as User), checking: false } as ReturnType<typeof useAuth>);
  const router = createMemoryRouter([
    { path: "/login", element: <h1>Log in</h1> },
    { path: "/admin", element: <AdminLayout />, children: [
      { index: true, element: <OverviewPage /> },
      { path: "suggestions", element: <SuggestionsPage /> },
      { path: "reviews", element: <ReviewsPage /> },
      { path: "map-check", element: <MapCheckPage /> },
      { path: "events", element: <EventsPage /> },
      { path: "events/new", element: <EventEditPage /> },
      { path: "events/:id", element: <EventEditPage /> },
      { path: "places", element: <PlacesPage /> },
      { path: "places/new", element: <PlaceEditPage /> },
      { path: "places/:id", element: <PlaceEditPage /> },
    ] },
  ], { initialEntries: [address] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>);
  return router;
}

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

beforeEach(() => {
  vi.resetAllMocks();
  vi.spyOn(window, "scrollTo").mockImplementation(() => {});
  vi.mocked(admin.getOverview).mockResolvedValue(overview);
  vi.mocked(admin.listMapChecks).mockResolvedValue([]);
  vi.mocked(admin.listPhotos).mockResolvedValue([]);
  vi.mocked(admin.getSubmission).mockResolvedValue(suggestion);
  vi.mocked(admin.getPlace).mockResolvedValue(place);
  vi.mocked(admin.savePlace).mockResolvedValue(place);
  vi.mocked(endpoints.listAreas).mockResolvedValue([{ id: 1, slug: "peelamedu", name: "Peelamedu", description: null, placeCount: 1, placesBySection: null }]);
  vi.mocked(endpoints.listCuisines).mockResolvedValue([{ id: 4, name: "Chettinad", slug: "chettinad" }]);
  vi.mocked(endpoints.listCategories).mockResolvedValue([
    { id: 1, kind: "RESTAURANT", section: "FOOD", name: "Non-veg", slug: "non-veg", description: null, count: 1 },
    { id: 2, kind: "LISTING", section: "HEALTH", name: "Hospitals", slug: "hospitals", description: null, count: 1 },
    { id: 3, kind: "EVENT", section: "EVENTS", name: "Hackathon", slug: "hackathon", description: null, count: 1 },
  ]);
});

describe("who may open the admin pages", () => {
  it("sends visitors to the login page and back", async () => {
    const router = show("/admin/suggestions?status=REJECTED", null);
    expect(await screen.findByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(router.state.location.search).toBe("?next=%2Fadmin%2Fsuggestions%3Fstatus%3DREJECTED");
  });

  it("shows members nothing, and asks the backend for nothing", () => {
    show("/admin", ["CITIZEN"]);
    expect(screen.queryByRole("navigation", { name: "Admin" })).not.toBeInTheDocument();
    expect(admin.getOverview).not.toHaveBeenCalled();
  });

  it("shows administrators what waits, and how complete a section is", async () => {
    show("/admin");
    expect(await screen.findByRole("link", { name: /2 suggestions to answer/ })).toHaveAttribute("href", "/admin/suggestions");
    expect(screen.getByRole("link", { name: /1 event not published yet/ })).toBeInTheDocument();
    expect(screen.queryByText(/places? not published yet/)).not.toBeInTheDocument();
    const food = screen.getByRole("row", { name: /Food/ });
    expect(within(food).getAllByRole("cell").map((cell) => cell.textContent)).toEqual(["200", "under 1%", "25%", "0%"]);
  });
});

describe("answering a suggestion", () => {
  it("links to the filled-in form and sends the answer", async () => {
    vi.mocked(admin.listSubmissions).mockResolvedValue(page([suggestion]));
    vi.mocked(admin.decide).mockResolvedValue({ ...suggestion, status: "APPROVED" });
    show("/admin/suggestions");
    expect(await screen.findByRole("link", { name: "Create the place" })).toHaveAttribute("href", "/admin/places/new?suggestion=5");
    type("Answer to the visitor", "  Added, thank you.  ");
    fireEvent.click(screen.getByRole("button", { name: "Approve" }));
    await waitFor(() => expect(admin.decide).toHaveBeenCalledWith(5, "approve", "Added, thank you."));
  });

  it("starts a new place with the suggested facts, and unknown things stay unknown", async () => {
    const router = show("/admin/places/new?suggestion=5");
    expect(await screen.findByLabelText("Name")).toHaveValue("Sample Clinic");
    expect(screen.getByLabelText("Area page")).toHaveValue("1");
    type("Short description", "A clinic for the tests");
    fireEvent.click(screen.getByRole("button", { name: "Save as a draft" }));
    await waitFor(() => expect(admin.savePlace).toHaveBeenCalledTimes(1));
    const [kind, id, input] = vi.mocked(admin.savePlace).mock.calls[0]!;
    expect([kind, id, input.version]).toEqual(["LISTING", null, null]);
    expect(input.details).toMatchObject({ phone: null, latitude: null, verifiedOn: null, source: "https://example.test/new" });
    expect(input).not.toHaveProperty("cuisineIds");
    await waitFor(() => expect(router.state.location.pathname).toBe("/admin/places/7"));
  });
});

describe("the form of a place", () => {
  it("offers the food fields only for restaurants", async () => {
    show("/admin/places/new");
    await screen.findByLabelText("Name");
    expect(screen.queryByLabelText("Kitchen")).not.toBeInTheDocument();
    expect(screen.queryByRole("option", { name: "Hackathon" })).not.toBeInTheDocument();
    type("Category", "1");
    expect(screen.getByLabelText("Kitchen")).toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Chettinad" }));
    fireEvent.click(screen.getByRole("button", { name: "Save as a draft" }));
    await waitFor(() => expect(admin.savePlace).toHaveBeenCalledWith("RESTAURANT", null, expect.objectContaining({ cuisineIds: [4], vegType: null })));
  });

  it("deletes a photo only after asking", async () => {
    vi.mocked(admin.listPhotos).mockResolvedValue([photo]);
    vi.mocked(admin.deletePhoto).mockResolvedValue(undefined);
    show("/admin/places/7");
    fireEvent.click(await screen.findByRole("button", { name: "Delete" }));
    expect(admin.deletePhoto).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Delete for good" }));
    await waitFor(() => expect(admin.deletePhoto).toHaveBeenCalledWith(31));
  });

  it("never overwrites what someone else saved in the meantime", () => {
    const content = (item: AdminPlace) => item.details;
    const published = { ...place, version: 4 };
    const editedByAnother = { ...place, version: 5, details: { ...place.details, name: "New name" } };
    expect(safeVersion(place, published, content)).toBe(4);
    expect(safeVersion(place, editedByAnother, content)).toBe(3);
  });
});

it("the change log shows only the fields that differ", () => {
  expect(differences(
    { version: 1, status: "DRAFT", details: { name: "Old", phone: null, area: "Gandhipuram" } },
    { version: 2, status: "ACTIVE", details: { name: "Old", phone: "0422 000000", area: null } },
  )).toEqual([
    { field: "status", from: "DRAFT", to: "ACTIVE" },
    { field: "details.area", from: "Gandhipuram", to: undefined },
    { field: "details.phone", from: undefined, to: "0422 000000" },
  ]);
});

const review: AdminReview = {
  id: 11, placeId: 7, placeName: "Sample Clinic", authorName: "Asha", rating: 1, title: null, body: "The doctor lives at 12 Sample Street.",
  status: "VISIBLE", moderationReason: null, createdAt: "2026-12-17T10:00:00Z",
};

describe("moderating reviews", () => {
  it("hides a review only with a reason, and can show it again", async () => {
    vi.mocked(admin.listReviews).mockResolvedValue(page([review]));
    vi.mocked(admin.hideReview).mockResolvedValue(review);
    vi.mocked(admin.unhideReview).mockResolvedValue(review);
    show("/admin/reviews");
    fireEvent.click(await screen.findByRole("button", { name: "Hide this review" }));
    expect(admin.hideReview).not.toHaveBeenCalled();
    fireEvent.change(screen.getByRole("textbox"), { target: { value: "It gives a private address." } });
    vi.mocked(admin.listReviews).mockResolvedValue(page([{ ...review, status: "HIDDEN", moderationReason: "It gives a private address." }]));
    fireEvent.click(screen.getByRole("button", { name: "Hide it" }));
    expect(await screen.findByText("Hidden because: It gives a private address.")).toBeInTheDocument();
    expect(admin.hideReview).toHaveBeenCalledWith(11, "It gives a private address.");
    fireEvent.click(screen.getByRole("button", { name: "Show it again" }));
    await waitFor(() => expect(admin.unhideReview).toHaveBeenCalledWith(11));
  });
});

describe("the list of places", () => {
  it("searches, filters and turns pages through the web address", async () => {
    vi.mocked(admin.listPlaces).mockResolvedValue({
      items: [{ id: 7, type: "LISTING", status: "DRAFT", name: "Sample Clinic", slug: "sample-clinic", categoryName: "Hospitals", area: "Peelamedu",
        verification: "NEEDS_VERIFICATION", reviewCount: 2, createdAt: "2026-12-17T10:00:00Z" }], page: 0, size: 25, totalItems: 60, totalPages: 3,
    });
    const router = show("/admin/places");
    expect(await screen.findByRole("link", { name: /Sample Clinic/ })).toHaveAttribute("href", "/admin/places/7");
    fireEvent.click(screen.getByRole("button", { name: "Next" }));
    expect(router.state.location.search).toBe("?page=2");
    type("Search places", " clinic ");
    fireEvent.submit(screen.getByRole("search"));
    fireEvent.click(screen.getByRole("button", { name: "Drafts" }));
    type("Section", "HEALTH");
    await waitFor(() => expect(admin.listPlaces).toHaveBeenLastCalledWith({ q: "clinic", status: "DRAFT", section: "HEALTH", verification: undefined, page: 0 }));
    expect(router.state.location.search).toBe("?q=clinic&status=DRAFT&section=HEALTH");
  });
});

const check: MapCheck = {
  id: 1, trigger: "SCHEDULE", status: "SUCCEEDED", startedAt: "2026-12-20T10:00:00Z", mapDate: "2026-12-20", elements: 3100, added: 1, alreadyListed: 3000,
  duplicates: 9, notSorted: 90, failed: 0, addedPlaces: [{ id: 50, name: "New Bakery" }],
  missingPlaces: [{ id: 51, name: "Old Shop", source: "javascript:alert(1)" }], message: null,
};

describe("the weekly map check", () => {
  it("shows results, and makes no link from a source that is no web address", async () => {
    vi.mocked(admin.listMapChecks).mockResolvedValue([check, { ...check, id: 2, status: "FAILED", message: "The map did not answer", addedPlaces: [], missingPlaces: [] }]);
    show("/admin/map-check");
    expect(await screen.findByText("New Bakery")).toHaveAttribute("href", "/admin/places/50");
    expect(screen.getByText("Old Shop")).toHaveAttribute("href", "/admin/places/51");
    expect(screen.queryByText("where it was on the map")).not.toBeInTheDocument();
    expect(screen.getByText(/It did not work: The map did not answer/)).toBeInTheDocument();
  });

  it("asks before it starts, because it publishes places", async () => {
    vi.mocked(admin.startMapCheck).mockResolvedValue({ message: "started" });
    show("/admin/map-check");
    fireEvent.click(await screen.findByRole("button", { name: "Check now" }));
    expect(admin.startMapCheck).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole("button", { name: "Start the check" }));
    expect(await screen.findByText(/The check is running/)).toBeInTheDocument();
  });
});

const event: AdminEvent = {
  id: 21, status: "DRAFT", version: 4, categoryId: 3, venuePlaceId: null, areaId: 1,
  event: {
    id: 21, slug: "sample-hack", title: "Sample Hack", summary: "A hackathon for the tests", description: null, startDate: "2027-01-10", endDate: "2027-01-10",
    category: { id: 3, kind: "EVENT", section: "EVENTS", name: "Hackathon", slug: "hackathon", description: null },
    startTime: "09:30:00", endTime: null, dateNote: null, venueName: null, venue: null, locality: null, mode: null, priceNote: null, status: "DRAFT",
    verification: "NEEDS_VERIFICATION", organizerName: null, organizerUrl: null, registrationUrl: null, registrationDeadline: null, audience: null,
    sourceUrl: "https://example.test/hack", checkedOn: null,
  },
};

describe("events", () => {
  it("lists them with their state and says which are over", async () => {
    vi.mocked(admin.listEvents).mockResolvedValue(page([event, { ...event, id: 22, status: "PUBLISHED", event: { ...event.event, title: "Old Fest", startDate: "2020-01-10", endDate: null } }]));
    show("/admin/events");
    expect(await screen.findByRole("link", { name: /Sample Hack/ })).toHaveAttribute("href", "/admin/events/21");
    expect(screen.getByRole("link", { name: /Old Fest/ })).toHaveTextContent("over");
    expect(screen.getByRole("link", { name: /Sample Hack/ })).not.toHaveTextContent("over");
  });

  it("saves a new event with empty fields left out and one day as its length", async () => {
    vi.mocked(admin.saveEvent).mockResolvedValue(event);
    vi.mocked(admin.getEvent).mockResolvedValue(event);
    const router = show("/admin/events/new");
    fireEvent.change(await screen.findByLabelText("Title"), { target: { value: "Sample Hack" } });
    type("Kind", "3");
    type("First day", "2027-01-10");
    fireEvent.click(screen.getByRole("button", { name: "Save as a draft" }));
    await waitFor(() => expect(router.state.location.pathname).toBe("/admin/events/21"));
    expect(admin.saveEvent).toHaveBeenCalledWith(null, expect.objectContaining({
      title: "Sample Hack", categoryId: 3, startDate: "2027-01-10", endDate: "2027-01-10", startTime: null, organizerUrl: null, mode: null, version: null,
    }));
  });

  it("changes an event with the version that was opened, and publishes it", async () => {
    vi.mocked(admin.getEvent).mockResolvedValue(event);
    vi.mocked(admin.saveEvent).mockResolvedValue({ ...event, version: 5 });
    vi.mocked(admin.changeEvent).mockResolvedValue({ ...event, status: "PUBLISHED" });
    show("/admin/events/21");
    expect(await screen.findByLabelText("Starts at")).toHaveValue("09:30");
    type("Who it is for", "College students");
    fireEvent.click(screen.getByRole("button", { name: "Save changes" }));
    expect(await screen.findByText("Saved.")).toBeInTheDocument();
    expect(admin.saveEvent).toHaveBeenCalledWith(21, expect.objectContaining({ audience: "College students", version: 4 }));
    fireEvent.click(screen.getByRole("button", { name: "Publish" }));
    await waitFor(() => expect(admin.changeEvent).toHaveBeenCalledWith(21, "publish"));
  });
});
