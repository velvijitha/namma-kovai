import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import * as endpoints from "../api/endpoints";
import type { EventCard, EventPage as Event, Page } from "../api/types";
import { EventPage, EventsPage } from "./EventPages";

vi.mock("../api/endpoints");

const event: Event = {
  id: 1, slug: "sample-hack", title: "Sample Hack", summary: "A hackathon for the tests", description: null,
  category: { id: 3, kind: "EVENT", section: "EVENTS", name: "Hackathon", slug: "hackathon", description: null },
  startDate: "2027-01-10", endDate: "2027-01-10", startTime: null, endTime: null, dateNote: null, venueName: null,
  venue: { slug: "sample-college", name: "Sample College" }, locality: null, mode: "IN_PERSON", priceNote: null, status: "CANCELLED",
  verification: "NEEDS_VERIFICATION", organizerName: "Sample Club", organizerUrl: null, registrationUrl: "https://example.test/register",
  registrationDeadline: null, audience: null, sourceUrl: "javascript:alert(1)", checkedOn: null,
};

const page = (items: EventCard[], over: Partial<Page<EventCard>> = {}): Page<EventCard> =>
  ({ items, page: 0, size: 12, totalItems: items.length, totalPages: 1, ...over });

function show(address: string) {
  const router = createMemoryRouter([{ path: "/events", element: <EventsPage /> }, { path: "/events/:slug", element: <EventPage /> }],
    { initialEntries: [address] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>);
  return router;
}

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(endpoints.listCategories).mockResolvedValue([{ ...event.category, count: 1 }]);
  vi.mocked(endpoints.getEvent).mockResolvedValue(event);
});

describe("the list of events", () => {
  it("shows upcoming events, and past ones on request", async () => {
    vi.mocked(endpoints.listEvents).mockResolvedValue(page([event]));
    const router = show("/events");
    expect(await screen.findByRole("link", { name: /Sample Hack/ })).toHaveAttribute("href", "/events/sample-hack");
    vi.mocked(endpoints.listEvents).mockResolvedValue(page([]));
    fireEvent.click(screen.getByRole("button", { name: "Past" }));
    expect(await screen.findByText("No past events here yet.")).toBeInTheDocument();
    expect(router.state.location.search).toBe("?when=past");
    expect(endpoints.listEvents).toHaveBeenLastCalledWith({ when: "PAST", category: undefined, page: 0, size: 12 });
  });

  it("loads the next page below the first one", async () => {
    vi.mocked(endpoints.listEvents).mockImplementation(async ({ page: index } = {}) =>
      page([{ ...event, id: index! + 1, slug: `hack-${index}`, title: `Hack ${index}` }], { page: index, totalPages: 2, totalItems: 2 }));
    show("/events");
    fireEvent.click(await screen.findByRole("button", { name: "Show more" }));
    expect(await screen.findByRole("link", { name: /Hack 1/ })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /Hack 0/ })).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole("button", { name: /Show more|Loading/ })).not.toBeInTheDocument());
  });
});

describe("the page of one event", () => {
  it("says what is not known, and that it was cancelled", async () => {
    show("/events/sample-hack");
    expect(await screen.findByRole("heading", { name: "Sample Hack" })).toBeInTheDocument();
    expect(screen.getByText("Cancelled")).toBeInTheDocument();
    expect(screen.getByText("Times not announced yet.")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Sample College" })).toHaveAttribute("href", "/p/sample-college");
  });

  it("makes no link from a source that is no web address", async () => {
    show("/events/sample-hack");
    expect(await screen.findByText(/javascript:alert/)).toBeInTheDocument();
    for (const link of screen.getAllByRole("link")) {
      expect(link.getAttribute("href")).not.toMatch(/^javascript:/i);
    }
  });
});
