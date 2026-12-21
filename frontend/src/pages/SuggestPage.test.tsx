import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen } from "@testing-library/react";
import { AxiosError, type AxiosResponse } from "axios";
import { MemoryRouter } from "react-router";
import { getPlace, listAreas, listCategories, sendSuggestion } from "../api/endpoints";
import type { CategoryCount, Submission, User } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { SuggestPage } from "./SuggestPage";

// A pretend login and a pretend server, so these tests need no backend.
vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));
vi.mock("../api/endpoints", () => ({
  getPlace: vi.fn(), getEvent: vi.fn(), listCategories: vi.fn(), listAreas: vi.fn(), sendSuggestion: vi.fn(),
}));

const tester: User = { id: 7, email: "tester@example.test", displayName: "Tester", roles: ["CITIZEN"], createdAt: "2026-12-17T10:00:00Z" };

function logIn(user: User | null) {
  vi.mocked(useAuth).mockReturnValue({ user, checking: false } as ReturnType<typeof useAuth>);
}

function show(address: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[address]}><SuggestPage /></MemoryRouter>
    </QueryClientProvider>,
  );
}

/** How Spring answers a form with problems: a 400 with one entry per field. */
function rejected(errors: { field: string; message: string }[]) {
  const response = { status: 400, data: { detail: "Some fields are not valid.", errors }, statusText: "", headers: {}, config: {} };
  return new AxiosError("failed", "ERR_BAD_REQUEST", undefined, null, response as AxiosResponse);
}

const type = (label: RegExp | string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

afterEach(() => vi.resetAllMocks());

describe("SuggestPage", () => {
  it("asks visitors to log in first, and brings them back to the same form", () => {
    logIn(null);
    show("/suggest?place=sree-annapoorna");
    expect(screen.getByText(/Please log in first/)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Log in" }))
      .toHaveAttribute("href", "/login?next=%2Fsuggest%3Fplace%3Dsree-annapoorna");
    expect(screen.queryByRole("button", { name: "Send suggestion" })).not.toBeInTheDocument();
  });

  it("shows the server's problems next to the fields, in plain words", async () => {
    logIn(tester);
    vi.mocked(getPlace).mockResolvedValue({ name: "Sree Annapoorna" } as Awaited<ReturnType<typeof getPlace>>);
    vi.mocked(sendSuggestion).mockRejectedValue(rejected([
      { field: "message", message: "must not be null" },
      { field: "evidenceUrl", message: "must start with http:// or https://" },
    ]));
    show("/suggest?place=sree-annapoorna");

    expect(await screen.findByRole("link", { name: "Sree Annapoorna" })).toHaveAttribute("href", "/p/sree-annapoorna");
    fireEvent.click(screen.getByRole("button", { name: "Send suggestion" }));

    expect(await screen.findByText("Your message is needed")).toBeInTheDocument();
    expect(screen.getByText("The link must start with http:// or https://")).toBeInTheDocument();
    expect(screen.getByLabelText("What is wrong or missing?")).toHaveAttribute("aria-invalid", "true");
    expect(screen.getByLabelText("What is wrong or missing?")).toHaveAccessibleDescription("Your message is needed");
  });

  it("sends a correction for the listing named in the address", async () => {
    logIn(tester);
    vi.mocked(getPlace).mockResolvedValue({ name: "Sree Annapoorna" } as Awaited<ReturnType<typeof getPlace>>);
    vi.mocked(sendSuggestion).mockResolvedValue({} as Submission);
    show("/suggest?place=sree-annapoorna");

    type("What is wrong or missing?", "It has moved to a new address.");
    type("Link we can check", "https://example.com/new-address");
    fireEvent.click(screen.getByRole("button", { name: "Send suggestion" }));

    expect(await screen.findByText(/An editor will check your suggestion/)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "My suggestions" })).toHaveAttribute("href", "/account#suggestions");
    expect(sendSuggestion).toHaveBeenCalledWith({
      type: "PLACE_CORRECTION", placeSlug: "sree-annapoorna",
      message: "It has moved to a new address.", evidenceUrl: "https://example.com/new-address",
    });
  });

  it("offers the kinds of the section the visitor came from first, and no event kinds for a place", async () => {
    logIn(tester);
    const kind = (id: number, section: CategoryCount["section"], name: string, eventKind = false): CategoryCount =>
      ({ id, kind: eventKind ? "EVENT" : "LISTING", section, name, slug: name, description: null, count: 0 });
    vi.mocked(listCategories).mockResolvedValue([
      kind(1, "FOOD", "Restaurants"), kind(2, "HEALTH", "Dental clinics"), kind(3, "EVENTS", "Hackathons", true),
    ]);
    vi.mocked(listAreas).mockResolvedValue([]);
    vi.mocked(sendSuggestion).mockResolvedValue({} as Submission);
    show("/suggest?add=listing&section=HEALTH");

    await screen.findByRole("option", { name: "Dental clinics" });
    const groups = [...document.querySelectorAll("optgroup")].map((group) => group.label);
    expect(groups).toEqual(["Healthcare", "Food & Dining"]);
    expect(screen.queryByRole("option", { name: "Hackathons" })).not.toBeInTheDocument();

    type("Name of the place", "A new clinic");
    type("Kind", "2");
    type("Tell us about it", "A dental clinic that opened this month.");
    type("Link we can check", "https://example.com/clinic");
    fireEvent.click(screen.getByRole("button", { name: "Send suggestion" }));

    await screen.findByText(/An editor will check your suggestion/);
    expect(sendSuggestion).toHaveBeenCalledWith({
      type: "NEW_LISTING", name: "A new clinic", categoryId: 2, area: undefined,
      message: "A dental clinic that opened this month.", evidenceUrl: "https://example.com/clinic",
    });
  });
});
