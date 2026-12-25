import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { addFavourite, listFavouriteIds, removeFavourite } from "../api/endpoints";
import type { User } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { SaveButton } from "./SaveButton";

vi.mock("../auth/AuthContext", () => ({ useAuth: vi.fn() }));
vi.mock("../api/endpoints", () => ({ addFavourite: vi.fn(), listFavouriteIds: vi.fn(), removeFavourite: vi.fn() }));

const lake = { id: 9, name: "Singanallur Lake" };
const temple = { id: 4, name: "Marudamalai Temple" };

/** Two buttons and a pretend server that remembers what was saved. */
function show({ loggedIn, saved = [] }: { loggedIn: boolean; saved?: number[] }) {
  const server = new Set(saved);
  vi.mocked(useAuth).mockReturnValue({ user: loggedIn ? ({ id: 1 } as User) : null, checking: false } as ReturnType<typeof useAuth>);
  vi.mocked(listFavouriteIds).mockReset().mockImplementation(async () => [...server]);
  vi.mocked(addFavourite).mockReset().mockImplementation(async (id) => void server.add(id));
  vi.mocked(removeFavourite).mockReset().mockImplementation(async (id) => void server.delete(id));
  const router = createMemoryRouter([
    { path: "/visit", element: <><SaveButton place={lake} round /><SaveButton place={temple} round /></> },
    { path: "/login", element: <h1>Log in</h1> },
  ], { initialEntries: ["/visit?scope=CITY"] });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>);
  return router;
}

const button = (name: string) => screen.getByRole("button", { name: `Save ${name}` });
const pressed = (name: string) => button(name).getAttribute("aria-pressed") === "true";

describe("SaveButton", () => {
  it("sends a visitor to the login page, and back to the same list afterwards", async () => {
    const router = show({ loggedIn: false });
    fireEvent.click(button(lake.name));
    await screen.findByRole("heading", { name: "Log in" });
    expect(router.state.location.pathname + router.state.location.search).toBe("/login?next=%2Fvisit%3Fscope%3DCITY");
    expect(listFavouriteIds).not.toHaveBeenCalled();
    expect(addFavourite).not.toHaveBeenCalled();
  });

  it("marks what is saved, and saves and removes with one press", async () => {
    show({ loggedIn: true, saved: [temple.id] });
    await waitFor(() => expect(pressed(temple.name)).toBe(true));
    expect(pressed(lake.name)).toBe(false);

    fireEvent.click(button(lake.name));
    await waitFor(() => expect(pressed(lake.name)).toBe(true));
    expect(addFavourite).toHaveBeenCalledExactlyOnceWith(lake.id);
    expect(pressed(temple.name)).toBe(true);

    fireEvent.click(button(temple.name));
    await waitFor(() => expect(pressed(temple.name)).toBe(false));
    expect(removeFavourite).toHaveBeenCalledExactlyOnceWith(temple.id);
    expect(pressed(lake.name)).toBe(true);
  });

  it("does not pretend: when saving fails the bookmark is empty again", async () => {
    show({ loggedIn: true });
    await waitFor(() => expect(listFavouriteIds).toHaveBeenCalledOnce());
    vi.mocked(addFavourite).mockRejectedValue(new Error("offline"));
    fireEvent.click(button(lake.name));
    await waitFor(() => expect(button(lake.name)).toHaveAttribute("title", "Could not save. Try again"));
    await waitFor(() => expect(pressed(lake.name)).toBe(false));
  });
});
