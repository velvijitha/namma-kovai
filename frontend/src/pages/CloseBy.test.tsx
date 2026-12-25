import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { beforeEach, describe, expect, it, vi } from "vitest";
import * as endpoints from "../api/endpoints";
import type { Page, PlaceCard, Section } from "../api/types";
import { PlacePage } from "./PlacePage";

vi.mock("../auth/AuthContext", () => ({ useAuth: () => ({ user: null, checking: false }) }));
vi.mock("../api/endpoints");

const card = (id: number, name: string, slug: string, section: Section, latitude: number | null): PlaceCard => ({
  id, type: "DESTINATION", name, slug: `place-${id}`, shortDescription: "Only used by the tests",
  category: { id: 1, kind: "DESTINATION", section, name: slug, slug, description: null },
  area: null, locality: null, scope: "CITY", latitude, longitude: latitude && 76.95, coverImage: null, averageRating: null,
  reviewCount: 0, verification: "VERIFIED", closure: null, destination: null, restaurant: null,
});
const page = <T,>(items: T[]): Page<T> => ({ items, page: 0, size: 12, totalItems: items.length, totalPages: 1 });

function show(place: PlaceCard) {
  vi.mocked(endpoints.getPlace).mockResolvedValue({
    ...place, description: null, address: null, phone: null, websiteUrl: null, source: null, verifiedOn: null,
    openingHours: null, images: [],
  });
  const router = createMemoryRouter([{ path: "/p/:slug", element: <PlacePage /> }], { initialEntries: [`/p/${place.slug}`] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>);
}

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(endpoints.listReviews).mockResolvedValue(page([]));
  vi.mocked(endpoints.listPlaces).mockImplementation(async (filter) => page(filter?.sort !== "NEAREST" ? [] : [
    card(2, "Lounge", "restobar", "FOOD", 11.001),
    card(3, "Tiffin room", "mess", "FOOD", 11.01),
    card(4, "Bakery", "bakery", "FOOD", 11.02),
  ]));
});

describe("close by", () => {
  it("shows where to eat near a temple, with the distance and without bars", async () => {
    show(card(1, "Temple", "temples", "VISIT", 11.0));
    const row = (await screen.findByRole("heading", { name: "Eat close by" })).closest("section")!;
    expect(within(row).getByText("1.1 km from here")).toBeInTheDocument();
    expect(within(row).getByText("2.2 km from here")).toBeInTheDocument();
    expect(within(row).queryByText("Lounge")).not.toBeInTheDocument();
    expect(endpoints.listPlaces).toHaveBeenCalledWith(expect.objectContaining({ section: "FOOD", lat: 11.0, lng: 76.95, sort: "NEAREST" }));
  });

  it("is left out for a place without a map pin", async () => {
    show(card(1, "Temple", "temples", "VISIT", null));
    expect(await screen.findByRole("heading", { level: 1, name: "Temple" })).toBeInTheDocument();
    await waitFor(() => expect(endpoints.listReviews).toHaveBeenCalled());
    expect(screen.queryByRole("heading", { name: "Eat close by" })).not.toBeInTheDocument();
    expect(vi.mocked(endpoints.listPlaces).mock.calls.every(([filter]) => filter?.sort !== "NEAREST")).toBe(true);
  });
});
