import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { StrictMode } from "react";
import { createMemoryRouter, RouterProvider } from "react-router";
import * as endpoints from "../api/endpoints";
import type { Page, PlaceCard, PlacePage as Place, User } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { PlacePage } from "./PlacePage";
import { SavedPage } from "./SavedPage";

vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));
vi.mock("../api/endpoints");

const card = (id: number, name: string): PlaceCard => ({
  id, type: "DESTINATION", name, slug: `place-${id}`, shortDescription: "Only used by the tests",
  category: { id: 3, kind: "DESTINATION", section: "VISIT", name: "Parks & nature", slug: "parks-nature", description: null },
  area: null, locality: null, scope: "CITY", latitude: null, longitude: null, coverImage: null, averageRating: null,
  reviewCount: 0, verification: "VERIFIED", closure: null, destination: { hiddenGem: false, entryFeeNote: null }, restaurant: null,
});
const page = <T,>(items: T[]): Page<T> => ({ items, page: 0, size: 12, totalItems: items.length, totalPages: items.length ? 1 : 0 });

function show(path: string, loggedIn = true) {
  vi.mocked(useAuth).mockReturnValue({ user: loggedIn ? ({ id: 1 } as User) : null, checking: false } as ReturnType<typeof useAuth>);
  const router = createMemoryRouter([
    { path: "/saved", element: <SavedPage /> },
    { path: "/p/:slug", element: <PlacePage /> },
    { path: "/login", element: <h1>Log in</h1> },
  ], { initialEntries: [path] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<StrictMode><QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider></StrictMode>);
}

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(endpoints.listFavourites).mockResolvedValue(page([]));
  vi.mocked(endpoints.listFavouriteIds).mockResolvedValue([]);
  vi.mocked(endpoints.listRecentlyViewed).mockResolvedValue(page([]));
  vi.mocked(endpoints.recordView).mockResolvedValue();
  vi.mocked(endpoints.listPlaces).mockResolvedValue(page([]));
  vi.mocked(endpoints.listReviews).mockResolvedValue(page([]));
  vi.mocked(endpoints.listMyReviews).mockResolvedValue(page([]));
  vi.mocked(endpoints.getPlace).mockResolvedValue({ ...card(9, "Singanallur Lake"), description: null, address: null, phone: null,
    websiteUrl: null, source: null, verifiedOn: null, openingHours: null, images: [] } as unknown as Place);
});

describe("the saved places page", () => {
  it("asks visitors to log in", async () => {
    show("/saved", false);
    expect(await screen.findByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(endpoints.listFavourites).not.toHaveBeenCalled();
  });

  it("explains the bookmark while nothing is saved", async () => {
    show("/saved");
    expect(await screen.findByText(/Nothing saved yet/)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Clear" })).not.toBeInTheDocument();
  });

  it("shows both lists, and clears the history only after asking", async () => {
    vi.mocked(endpoints.listFavourites).mockResolvedValue(page([card(1, "Saved Lake")]));
    vi.mocked(endpoints.listRecentlyViewed).mockResolvedValue(page([card(2, "Opened Temple")]));
    vi.mocked(endpoints.clearRecentlyViewed).mockImplementation(async () => {
      vi.mocked(endpoints.listRecentlyViewed).mockResolvedValue(page([]));
    });
    show("/saved");
    expect(await screen.findByRole("heading", { name: "Saved Lake" })).toBeInTheDocument();
    const history = screen.getByRole("region", { name: "Recently viewed" });
    expect(await within(history).findByRole("heading", { name: "Opened Temple" })).toBeInTheDocument();

    const confirm = vi.spyOn(window, "confirm").mockReturnValue(false);
    fireEvent.click(screen.getByRole("button", { name: "Clear" }));
    expect(endpoints.clearRecentlyViewed).not.toHaveBeenCalled();

    confirm.mockReturnValue(true);
    fireEvent.click(screen.getByRole("button", { name: "Clear" }));
    await waitFor(() => expect(within(history).queryByText("Opened Temple")).not.toBeInTheDocument());
    expect(screen.getByRole("heading", { name: "Saved Lake" })).toBeInTheDocument();
    confirm.mockRestore();
  });
});

describe("opening a place", () => {
  it("is remembered once for a logged-in reader", async () => {
    show("/p/singanallur-lake");
    await screen.findByRole("heading", { level: 1, name: "Singanallur Lake" });
    await waitFor(() => expect(endpoints.recordView).toHaveBeenCalledExactlyOnceWith(9));
  });

  it("is not remembered for a visitor", async () => {
    show("/p/singanallur-lake", false);
    await screen.findByRole("heading", { level: 1, name: "Singanallur Lake" });
    expect(endpoints.recordView).not.toHaveBeenCalled();
  });
});
