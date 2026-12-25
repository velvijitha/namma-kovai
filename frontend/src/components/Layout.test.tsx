import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { clearSearches, listCategories, listFavouriteIds, listSearches } from "../api/endpoints";
import type { CategoryCount, User } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { MAIN_TABS, SITEMAP } from "../content/sections";
import { Layout } from "./Layout";

// A pretend login and a pretend server, so these tests need no backend.
vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));
vi.mock("../api/endpoints", () => ({ listCategories: vi.fn(), listSearches: vi.fn(), clearSearches: vi.fn(), listFavouriteIds: vi.fn() }));

const kind = (section: CategoryCount["section"], slug: string, name: string, count: number): CategoryCount =>
  ({ id: count, kind: "LISTING", section, slug, name, description: null, count });

function show(user: User | null = null) {
  vi.mocked(useAuth).mockReturnValue({ user, checking: false } as ReturnType<typeof useAuth>);
  vi.mocked(listCategories).mockResolvedValue([
    kind("EDUCATION", "engineering-colleges", "Engineering & technology colleges", 38),
    kind("EDUCATION", "schools", "Schools", 202),
    kind("EDUCATION", "nursing-colleges", "Nursing colleges", 0),
  ]);
  const router = createMemoryRouter([{
    element: <Layout />,
    children: SITEMAP.map(({ to, title }) => ({ path: to, element: <h1>{title}</h1> })),
  }]);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>);
  return router;
}

describe("opening a page", () => {
  it("starts at the top, not where the page opened before it was left", () => {
    const scrollTo = vi.spyOn(window, "scrollTo");
    // React Router saves every freshly opened page under the same name, "default".
    sessionStorage.setItem("react-router-scroll-positions", JSON.stringify({ default: 900 }));
    show();
    expect(scrollTo).not.toHaveBeenCalledWith(0, 900);
    scrollTo.mockRestore();
    sessionStorage.clear();
  });
});

describe("the tab row", () => {
  it("has every section, with colleges and schools among the first", () => {
    show();
    const tabs = within(screen.getByRole("navigation", { name: "Main" })).getAllByRole("link");
    expect(tabs.map((tab) => tab.getAttribute("href"))).toEqual(MAIN_TABS);
    expect(tabs.slice(0, 3).map((tab) => tab.textContent)).toContain("Colleges & Schools");
    // Every page that lists places or events is one click away, without opening More.
    for (const path of ["/food", "/stays", "/visit", "/shopping", "/education", "/training", "/health",
      "/entertainment", "/sports", "/events", "/services", "/transport", "/areas"]) {
      expect(MAIN_TABS).toContain(path);
    }
  });
});

const more = () => screen.getByRole("button", { name: "More" });
const menu = () => screen.queryByRole("navigation", { name: "All pages" });

describe("the More menu", () => {
  it("lists every page of the site map and moves focus into it", () => {
    show();
    expect(more()).toHaveAttribute("aria-expanded", "false");
    fireEvent.click(more());

    expect(more()).toHaveAttribute("aria-expanded", "true");
    const pages = within(menu()!).getAllByRole("link").filter((link) => !link.getAttribute("href")!.includes("?"));
    expect(pages.map((link) => link.getAttribute("href"))).toEqual(SITEMAP.map((item) => item.to));
    expect(pages).toHaveLength(16);
    expect(pages[0]).toHaveFocus();
  });

  it("lists the kinds of places under their section, leaving out empty ones", async () => {
    const router = show();
    fireEvent.click(more());

    const schools = await within(menu()!).findByRole("link", { name: "Schools" });
    expect(schools).toHaveAttribute("href", "/education?category=schools");
    expect(within(menu()!).getByRole("link", { name: "Engineering & technology colleges" }))
      .toHaveAttribute("href", "/education?category=engineering-colleges");
    expect(within(menu()!).queryByRole("link", { name: "Nursing colleges" })).not.toBeInTheDocument();

    fireEvent.click(schools);
    expect(await screen.findByRole("heading", { level: 1, name: "Colleges & Schools" })).toBeInTheDocument();
    expect(router.state.location.search).toBe("?category=schools");
    expect(menu()).not.toBeInTheDocument();
  });

  it("closes on Escape and gives focus back to the More button", () => {
    show();
    fireEvent.click(more());
    fireEvent.keyDown(window, { key: "Escape" });

    expect(menu()).not.toBeInTheDocument();
    expect(more()).toHaveAttribute("aria-expanded", "false");
    expect(more()).toHaveFocus();
  });

  it("closes when a page is chosen", async () => {
    const router = show();
    fireEvent.click(more());
    fireEvent.click(within(menu()!).getByRole("link", { name: /Healthcare/ }));

    expect(await screen.findByRole("heading", { level: 1, name: "Healthcare" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/health");
    expect(menu()).not.toBeInTheDocument();
  });

  it("keeps the emergency number in the footer of every page", async () => {
    const router = show();
    await act(() => router.navigate("/transport"));
    expect(screen.getByRole("link", { name: /Call 112/ })).toHaveAttribute("href", "tel:112");
  });
});

describe("the last searches", () => {
  const reader = { id: 1, displayName: "Reader", roles: ["CITIZEN"] } as User;

  it("are offered to a logged-in reader while the box is empty, and can be cleared", async () => {
    vi.mocked(listSearches).mockResolvedValue(["biryani", "psg tech"]);
    vi.mocked(listFavouriteIds).mockResolvedValue([]);
    vi.mocked(clearSearches).mockResolvedValue();
    show(reader);
    const box = screen.getByRole("searchbox");
    expect(screen.queryByText("Your last searches")).not.toBeInTheDocument();

    act(() => box.focus());
    expect(await screen.findByRole("link", { name: "psg tech" })).toHaveAttribute("href", "/search?q=psg%20tech");
    fireEvent.change(box, { target: { value: "coffee" } });
    expect(screen.queryByText("Your last searches")).not.toBeInTheDocument();
    fireEvent.change(box, { target: { value: "" } });
    fireEvent.keyDown(box, { key: "Escape" });
    expect(screen.queryByText("Your last searches")).not.toBeInTheDocument();

    fireEvent.focus(box);
    fireEvent.click(await screen.findByRole("button", { name: "Clear" }));
    await waitFor(() => expect(screen.queryByText("Your last searches")).not.toBeInTheDocument());
    expect(clearSearches).toHaveBeenCalledTimes(1);
  });

  it("are not asked for visitors", () => {
    vi.mocked(listSearches).mockClear();
    show();
    act(() => screen.getByRole("searchbox").focus());
    expect(listSearches).not.toHaveBeenCalled();
  });
});
