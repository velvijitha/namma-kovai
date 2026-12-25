import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import * as endpoints from "../api/endpoints";
import type { Page, PlaceCard, User } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { sectionInfo } from "../content/sections";
import { HomePage } from "./HomePage";
import { SearchPage } from "./SearchPage";
import { SectionPage } from "./SectionPage";

vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));
vi.mock("../api/endpoints");

const card = (id: number, name: string): PlaceCard => ({
  id, type: "DESTINATION", name, slug: `place-${id}`, shortDescription: "Only used by the tests",
  category: { id: 3, kind: "DESTINATION", section: "VISIT", name: "Parks & nature", slug: "parks-nature", description: null },
  area: null, locality: null, scope: "CITY", latitude: 11.0, longitude: 76.95, coverImage: null, averageRating: null,
  reviewCount: 0, verification: "VERIFIED", closure: null, destination: { hiddenGem: false, entryFeeNote: null }, restaurant: null,
});
const page = <T,>(items: T[]): Page<T> => ({ items, page: 0, size: 24, totalItems: items.length, totalPages: 1 });

function show(address: string, loggedIn = false) {
  vi.mocked(useAuth).mockReturnValue({ user: loggedIn ? ({ id: 1 } as User) : null, checking: false } as ReturnType<typeof useAuth>);
  const router = createMemoryRouter([
    { path: "/", element: <HomePage /> },
    { path: "/search", element: <SearchPage /> },
    { path: "/food", element: <SectionPage info={sectionInfo("FOOD")!} /> },
  ], { initialEntries: [address] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>);
  return router;
}

/** Picks the option with this text, as a reader would. */
function choose(menu: HTMLElement, label: string) {
  const option = [...(menu as HTMLSelectElement).options].find((one) => one.text === label);
  fireEvent.change(menu, { target: { value: option!.value } });
}

/** Lets the pretend browser answer the question for the location. */
function answerLocation(answer: { latitude: number; longitude: number } | "denied") {
  vi.stubGlobal("navigator", Object.assign(Object.create(navigator), {
    geolocation: {
      getCurrentPosition: (found: PositionCallback, failed: PositionErrorCallback) =>
        answer === "denied" ? failed({ code: 1 } as GeolocationPositionError) : found({ coords: answer } as GeolocationPosition),
    },
  }));
}

beforeEach(() => {
  vi.resetAllMocks();
  vi.unstubAllGlobals();
  vi.mocked(endpoints.listPlaces).mockImplementation(async (filter) =>
    page(filter?.q === undefined || filter.q === "annapoorna" ? [card(1, "Sree Annapoorna"), card(2, "Annapoorna Hotel"), card(3, "Third")] : []));
  vi.mocked(endpoints.listEvents).mockResolvedValue(page([]));
  vi.mocked(endpoints.listCategories).mockResolvedValue([]);
  vi.mocked(endpoints.listAreas).mockResolvedValue([]);
  vi.mocked(endpoints.listCuisines).mockResolvedValue([]);
  vi.mocked(endpoints.listFavouriteIds).mockResolvedValue([]);
  vi.mocked(endpoints.listRecentlyViewed).mockResolvedValue(page([]));
  vi.mocked(endpoints.listRecommendations).mockResolvedValue([]);
  vi.mocked(endpoints.didYouMean).mockResolvedValue(null);
  vi.mocked(endpoints.recordSearch).mockResolvedValue();
  vi.mocked(endpoints.getFilterOptions).mockResolvedValue({ priceLevels: [], reviewed: 0 });
});

describe("the search page", () => {
  it("shows the results of the corrected spelling when nothing was found", async () => {
    vi.mocked(endpoints.didYouMean).mockResolvedValue("annapoorna");
    show("/search?q=anapoorna", true);

    expect(await screen.findByText(/Nothing found for “anapoorna”/)).toHaveTextContent("“annapoorna”");
    expect(await screen.findByRole("heading", { name: "Sree Annapoorna" })).toBeInTheDocument();
    // The misspelt search is not worth remembering, the one that worked is.
    await waitFor(() => expect(endpoints.recordSearch).toHaveBeenCalledWith("annapoorna"));
    expect(endpoints.recordSearch).toHaveBeenCalledTimes(1);
  });

  it("says so when there is no better idea, and remembers nothing", async () => {
    show("/search?q=xyzzy", true);
    expect(await screen.findByText(/Nothing found for “xyzzy”/)).toHaveTextContent("Try fewer words");
    expect(endpoints.recordSearch).not.toHaveBeenCalled();
  });

  it("only asks, and does not decide, when there are a few results", async () => {
    vi.mocked(endpoints.listPlaces).mockResolvedValue(page([card(5, "Briyani Corner")]));
    vi.mocked(endpoints.didYouMean).mockResolvedValue("biryani");
    show("/search?q=briyanii");

    expect(await screen.findByRole("heading", { name: "Briyani Corner" })).toBeInTheDocument();
    expect(await screen.findByRole("link", { name: "biryani" })).toHaveAttribute("href", "/search?q=biryani");
  });

  it("does not store the searches of visitors", async () => {
    show("/search?q=annapoorna");
    expect(await screen.findByRole("heading", { name: "Sree Annapoorna" })).toBeInTheDocument();
    expect(endpoints.didYouMean).not.toHaveBeenCalled();
    expect(endpoints.recordSearch).not.toHaveBeenCalled();
  });
});

describe("sorting", () => {
  it("explains what to do when the location is not shared, and keeps the usual order", async () => {
    answerLocation("denied");
    show("/food");
    choose(await screen.findByLabelText("Sort by"), "Nearest to me");

    expect(await screen.findByRole("alert")).toHaveTextContent("did not share your location");
    expect(screen.getByLabelText("Sort by")).toHaveValue("");
    expect(vi.mocked(endpoints.listPlaces).mock.calls.every(([filter]) => filter?.lat === undefined)).toBe(true);
  });

  it("sorts by the distance from a rounded location and shows it on the cards", async () => {
    answerLocation({ latitude: 11.012345, longitude: 76.95 });
    const router = show("/food?veg=PURE_VEG");
    choose(await screen.findByLabelText("Sort by"), "Nearest to me");

    await waitFor(() => expect(endpoints.listPlaces).toHaveBeenLastCalledWith(
      expect.objectContaining({ sort: "NEAREST", lat: 11.012, lng: 76.95, veg: "PURE_VEG" })));
    expect((await screen.findAllByText("1.3 km")).length).toBe(3);
    expect(screen.getByText(/3 listings with a map pin match your filters/)).toBeInTheDocument();
    // The address can be shared, so the location is not in it.
    expect(router.state.location.search).toBe("?veg=PURE_VEG&sort=NEAREST");
  });

  it("offers price and reviews only when some place has them", async () => {
    show("/food");
    expect(await screen.findByLabelText("Sort by")).not.toHaveTextContent("Best reviewed");
    expect(screen.queryByLabelText("Price")).not.toBeInTheDocument();
    expect(screen.queryByLabelText("Reviews")).not.toBeInTheDocument();
  });

  it("filters by price and reviews", async () => {
    vi.mocked(endpoints.getFilterOptions).mockResolvedValue({ priceLevels: [1, 3], reviewed: 2 });
    show("/food");
    choose(await screen.findByLabelText("Price"), "Up to ₹₹₹");
    choose(screen.getByLabelText("Reviews"), "4 stars and up");
    choose(screen.getByLabelText("Sort by"), "Best reviewed");

    await waitFor(() => expect(endpoints.listPlaces).toHaveBeenLastCalledWith(
      expect.objectContaining({ maxPrice: 3, minRating: 4, sort: "RATING" })));
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    await waitFor(() => expect(screen.getByLabelText("Price")).toHaveValue(""));
    expect(screen.getByLabelText("Sort by")).toHaveValue("RATING");
  });
});

describe("picked for you", () => {
  const picks = [11, 12, 13, 14].map((id) => ({ place: card(id, `Pick ${id}`), because: ["Biryani", "Peelamedu"] }));

  it("shows a logged-in reader places and why they were picked", async () => {
    vi.mocked(endpoints.listRecommendations).mockResolvedValue(picks);
    show("/", true);
    expect(await screen.findByRole("heading", { name: "Picked for you" })).toBeInTheDocument();
    expect(screen.getAllByText("You like Biryani and Peelamedu")).toHaveLength(4);
  });

  it("asks nothing for visitors", async () => {
    show("/");
    expect(await screen.findByRole("heading", { name: "Where to eat" })).toBeInTheDocument();
    expect(endpoints.listRecommendations).not.toHaveBeenCalled();
    expect(screen.queryByRole("heading", { name: "Picked for you" })).not.toBeInTheDocument();
  });
});
