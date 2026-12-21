import { act, fireEvent, render, screen, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { useAuth } from "../auth/AuthContext";
import { SITEMAP } from "../content/sections";
import { Layout } from "./Layout";

vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));

function show() {
  vi.mocked(useAuth).mockReturnValue({ user: null, checking: false } as ReturnType<typeof useAuth>);
  const router = createMemoryRouter([{
    element: <Layout />,
    children: SITEMAP.map(({ to, title }) => ({ path: to, element: <h1>{title}</h1> })),
  }]);
  render(<RouterProvider router={router} />);
  return router;
}

const more = () => screen.getByRole("button", { name: "More" });
const menu = () => screen.queryByRole("navigation", { name: "All pages" });

describe("the More menu", () => {
  it("lists every page of the site map and moves focus into it", () => {
    show();
    expect(more()).toHaveAttribute("aria-expanded", "false");
    fireEvent.click(more());

    expect(more()).toHaveAttribute("aria-expanded", "true");
    const links = within(menu()!).getAllByRole("link");
    expect(links.map((link) => link.getAttribute("href"))).toEqual(SITEMAP.map((item) => item.to));
    expect(links).toHaveLength(16);
    expect(links[0]).toHaveFocus();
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
