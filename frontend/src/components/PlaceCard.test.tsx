import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import type { PlaceCard as Card } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { listPictures } from "../content/pictures";
import { PlaceCard } from "./PlaceCard";

vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn(() => ({ user: null, checking: false }) as ReturnType<typeof useAuth>) }));

const lake: Card = {
  id: 9, type: "DESTINATION", name: "Singanallur Lake", slug: "singanallur-lake",
  shortDescription: "One of the nine large lakes of the city.",
  category: { id: 3, kind: "DESTINATION", section: "VISIT", name: "Parks & nature", slug: "parks-nature", description: null },
  area: "Singanallur", locality: { slug: "singanallur", name: "Singanallur" }, scope: "CITY",
  latitude: 10.98905, longitude: 77.02274, coverImage: null,
  averageRating: null, reviewCount: 0, verification: "VERIFIED", closure: null,
  destination: { hiddenGem: true, entryFeeNote: null }, restaurant: null,
};

const mess: Card = {
  ...lake, id: 31, type: "RESTAURANT", name: "Test Biryani Mess", slug: "test-biryani-mess", verification: "NEEDS_VERIFICATION",
  category: { id: 6, kind: "RESTAURANT", section: "FOOD", name: "Restaurant", slug: "restaurant", description: null },
  destination: null, restaurant: { priceLevel: null, vegType: "VEG_AND_NON_VEG", cuisines: [{ id: 4, name: "Biryani", slug: "biryani" }] },
};

const show = (place: Card) => render(
  <QueryClientProvider client={new QueryClient()}>
    <MemoryRouter><PlaceCard place={place} picture={listPictures([place]).get(place.id) ?? null} /></MemoryRouter>
  </QueryClientProvider>,
);

describe("PlaceCard", () => {
  it("links to the place page and shows the kind of place and where it is", () => {
    show(lake);
    expect(screen.getByRole("link")).toHaveAttribute("href", "/p/singanallur-lake");
    expect(screen.getByText("Singanallur Lake")).toBeInTheDocument();
    expect(screen.getByText("Parks & nature")).toBeInTheDocument();
    expect(screen.getByText("Singanallur, Coimbatore")).toBeInTheDocument();
    expect(screen.getByText("Verified · Hidden gem")).toBeInTheDocument();
  });

  it("never invents a rating", () => {
    show(lake);
    expect(screen.queryByLabelText(/Rated/)).not.toBeInTheDocument();
    expect(screen.queryByText(/stars?/)).not.toBeInTheDocument();
  });

  it("does not repeat 'Needs verification' on every card; the list and the place page say it", () => {
    show({ ...lake, verification: "NEEDS_VERIFICATION", destination: null });
    expect(screen.queryByText(/verif/i)).not.toBeInTheDocument();
  });

  it("shows a known closure instead of anything else", () => {
    show({ ...lake, closure: "TEMPORARILY_CLOSED" });
    expect(screen.getByText("Temporarily closed")).toBeInTheDocument();
    expect(screen.queryByText(/Verified/)).not.toBeInTheDocument();
  });

  it("marks places outside the city as district trips", () => {
    show({ ...lake, scope: "DISTRICT", locality: null, area: "Valparai" });
    expect(screen.getByText("Valparai · District trip")).toBeInTheDocument();
  });

  it("labels an example photo as one, and marks non-veg food", () => {
    show(mess);
    expect(screen.getByRole("img", { name: /^Example photo: .*biryani/i })).toBeInTheDocument();
    expect(screen.getByText("Example photo")).toBeInTheDocument();
    expect(screen.getByRole("img", { name: "Serves non-veg" })).toBeInTheDocument();
  });

  it("never shows meat on a pure vegetarian place", () => {
    const veg: Card = { ...mess, name: "Test Veg Hotel", restaurant: { priceLevel: null, vegType: "PURE_VEG", cuisines: [{ id: 4, name: "Biryani", slug: "biryani" }] } };
    for (let id = 1; id < 60; id++) {
      const alt = listPictures([{ ...veg, id }]).get(id)?.alt ?? "";
      expect(alt).not.toMatch(/chicken|mutton|fish|prawn|biryani|egg|steak|shawarma/i);
    }
  });

  it("shows the real rating and the place's own photo when there are some", () => {
    show({
      ...lake,
      averageRating: 4.5,
      reviewCount: 12,
      destination: { hiddenGem: false, entryFeeNote: null },
      coverImage: {
        id: 1, url: "/media/a.jpg", thumbnailUrl: "/media/a-small.jpg", altText: "Egrets on the lake",
        credit: "K. Mohan Raj", license: "CC BY-SA 3.0", sourceUrl: null, sortOrder: 0, cover: true,
      },
    });
    expect(screen.getByLabelText("Rated 4.5 out of 5")).toBeInTheDocument();
    expect(screen.getByRole("img", { name: "Egrets on the lake" })).toHaveAttribute("src", "/media/a-small.jpg");
    expect(screen.queryByText("Example photo")).not.toBeInTheDocument();
  });
});
