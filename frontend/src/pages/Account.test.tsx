import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from "axios";
import { createMemoryRouter, RouterProvider } from "react-router";
import * as client from "../api/client";
import * as endpoints from "../api/endpoints";
import type { AuthResponse, OwnReview, Submission, User } from "../api/types";
import { AuthProvider } from "../auth/AuthContext";
import { AccountPage } from "./AccountPage";
import { LoginPage, RegisterPage } from "./AuthPages";

vi.mock("../api/endpoints");
vi.mock("../api/client", async (original) => ({
  ...(await original<typeof client>()), refreshSession: vi.fn(), setAccessToken: vi.fn(), onSessionEnded: vi.fn(),
}));

const user: User = { id: 1, email: "asha@example.test", displayName: "Asha", roles: ["CITIZEN"], createdAt: "2026-12-01T10:00:00Z" };
const session = (over: Partial<User> = {}): AuthResponse => ({ accessToken: "token-1", expiresInSeconds: 900, user: { ...user, ...over } });

function refused(status: number, data: object) {
  const config = { headers: new AxiosHeaders() } as InternalAxiosRequestConfig;
  return new AxiosError("refused", undefined, config, null, { status, data, statusText: "", headers: {}, config });
}

function show(address: string) {
  const router = createMemoryRouter([
    { path: "/", element: <h1>Home</h1> }, { path: "/saved", element: <h1>Saved places</h1> },
    { path: "/login", element: <LoginPage /> }, { path: "/register", element: <RegisterPage /> }, { path: "/account", element: <AccountPage /> },
  ], { initialEntries: [address] });
  const queries = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={queries}><AuthProvider><RouterProvider router={router} /></AuthProvider></QueryClientProvider>);
  return { router, queries };
}

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(client.refreshSession).mockResolvedValue(null);
  vi.mocked(endpoints.listMyReviews).mockResolvedValue({ items: [], page: 0, size: 50, totalItems: 0, totalPages: 0 });
  vi.mocked(endpoints.listMySuggestions).mockResolvedValue([]);
});

describe("logging in", () => {
  it("goes on to the page the visitor wanted", async () => {
    vi.mocked(endpoints.login).mockResolvedValue(session());
    show("/login?next=%2Fsaved");
    type("E-mail", "asha@example.test");
    type("Password", "correct horse battery");
    press("Log in");
    expect(await screen.findByRole("heading", { name: "Saved places" })).toBeInTheDocument();
    expect(endpoints.login).toHaveBeenCalledWith("asha@example.test", "correct horse battery");
    expect(client.setAccessToken).toHaveBeenLastCalledWith("token-1");
  });

  it("never leads to another website, however the link was written", async () => {
    vi.mocked(endpoints.login).mockResolvedValue(session());
    const { router } = show("/login?next=%2F%2Fevil.example%2Flogin");
    press("Log in");
    expect(await screen.findByRole("heading", { name: "Home" })).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/");
  });

  it("says how long to wait after too many attempts, and lets the visitor try again", async () => {
    vi.mocked(endpoints.login).mockRejectedValue(refused(429, { detail: "Too many attempts. Please try again in 15 minutes." }));
    show("/login");
    press("Log in");
    expect(await screen.findByText("Too many attempts. Please try again in 15 minutes.")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Log in" })).toBeEnabled();
  });

  it("keeps the password out of the browser's storage", async () => {
    vi.mocked(endpoints.login).mockResolvedValue(session());
    show("/login");
    type("Password", "correct horse battery");
    press("Log in");
    await screen.findByRole("heading", { name: "Home" });
    expect({ ...localStorage, ...sessionStorage }).toEqual({});
  });
});

describe("creating an account", () => {
  it("shows what is wrong next to the field", async () => {
    vi.mocked(endpoints.register).mockRejectedValue(refused(400, { errors: [{ field: "password", message: "is too easy to guess" }] }));
    show("/register");
    type("Password", "password123");
    press("Create account");
    expect(await screen.findByText(/is too easy to guess/)).toBeInTheDocument();
    expect(screen.getByLabelText("Password")).toHaveAttribute("aria-invalid", "true");
  });

  it("logs the new member in", async () => {
    vi.mocked(endpoints.register).mockResolvedValue(session());
    show("/register");
    type("Your name", "Asha");
    type("E-mail", "asha@example.test");
    type("Password", "correct horse battery");
    press("Create account");
    expect(await screen.findByRole("heading", { name: "Home" })).toBeInTheDocument();
    expect(endpoints.register).toHaveBeenCalledWith("asha@example.test", "correct horse battery", "Asha");
  });
});

describe("the account page", () => {
  it("asks visitors to log in first", async () => {
    show("/account");
    expect(await screen.findByRole("heading", { name: "Welcome back" })).toBeInTheDocument();
    expect(endpoints.listMyReviews).not.toHaveBeenCalled();
  });

  it("knows a member again after a reload and shows what became of their reviews and suggestions", async () => {
    vi.mocked(client.refreshSession).mockResolvedValue(session());
    const review = { id: 3, placeName: "Sample Cafe", placeSlug: "sample-cafe", rating: 4, status: "HIDDEN", createdAt: "2026-12-02T10:00:00Z" } as OwnReview;
    const details = { message: "m", evidenceUrl: "https://example.test", name: "New Clinic", categoryId: 2, categoryName: "Hospitals", area: null };
    const suggestion: Submission = {
      id: 1, type: "NEW_LISTING", status: "REJECTED", place: null, eventSlug: null, eventTitle: null, details,
      reviewerNote: "It is already listed.", createdAt: "2026-12-02T10:00:00Z", reviewedAt: "2026-12-03T10:00:00Z",
    };
    vi.mocked(endpoints.listMyReviews).mockResolvedValue({ items: [review], page: 0, size: 50, totalItems: 1, totalPages: 1 });
    vi.mocked(endpoints.listMySuggestions).mockResolvedValue([
      suggestion, { ...suggestion, id: 2, type: "PLACE_CORRECTION", status: "PENDING", place: { slug: "ukkadam-lake", name: "Ukkadam Lake" }, reviewerNote: null },
    ]);
    show("/account");
    expect(await screen.findByRole("heading", { name: "Asha" })).toBeInTheDocument();
    expect(await screen.findByRole("link", { name: "Sample Cafe" })).toHaveAttribute("href", "/p/sample-cafe");
    expect(screen.getByText(/Hidden by a moderator/)).toBeInTheDocument();
    expect(await screen.findByText(/It is already listed/)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Ukkadam Lake" })).toHaveAttribute("href", "/p/ukkadam-lake");
    expect(screen.queryByRole("link", { name: "Open the admin pages" })).not.toBeInTheDocument();
  });

  it("changes the name", async () => {
    vi.mocked(client.refreshSession).mockResolvedValue(session());
    vi.mocked(endpoints.updateProfile).mockResolvedValue({ ...user, displayName: "Asha K" });
    show("/account");
    await screen.findByRole("heading", { name: "Asha" });
    expect(screen.getByRole("button", { name: "Save name" })).toBeDisabled();
    type("Your name", "Asha K");
    press("Save name");
    expect(await screen.findByRole("heading", { name: "Asha K" })).toBeInTheDocument();
    expect(endpoints.updateProfile).toHaveBeenCalledWith("Asha K");
  });

  it("changes the password, takes the new token and empties the fields", async () => {
    vi.mocked(client.refreshSession).mockResolvedValue(session());
    vi.mocked(endpoints.changePassword).mockRejectedValueOnce(refused(400, { errors: [{ field: "currentPassword", message: "is not correct" }] }))
      .mockResolvedValueOnce({ ...session(), accessToken: "token-2" });
    show("/account");
    await screen.findByRole("heading", { name: "Asha" });
    type("Current password", "a guess");
    type("New password", "my brand new secret");
    press("Change password");
    expect(await screen.findByText(/is not correct/)).toBeInTheDocument();
    press("Change password");
    expect(await screen.findByText(/Password changed/)).toBeInTheDocument();
    expect(client.setAccessToken).toHaveBeenLastCalledWith("token-2");
    expect(screen.getByLabelText("New password")).toHaveValue("");
  });

  it("does not pretend to log out when the backend cannot be reached", async () => {
    vi.mocked(client.refreshSession).mockResolvedValue(session());
    vi.mocked(endpoints.logout).mockRejectedValue(new AxiosError("Network Error"));
    show("/account");
    await screen.findByRole("heading", { name: "Asha" });
    press("Log out");
    expect(await screen.findByText(/You are still logged in/)).toBeInTheDocument();
    expect(screen.getByRole("heading", { name: "Asha" })).toBeInTheDocument();
  });

  it("forgets everything personal at log-out", async () => {
    vi.mocked(client.refreshSession).mockResolvedValue(session());
    vi.mocked(endpoints.logout).mockResolvedValue(undefined);
    const { queries } = show("/account");
    await screen.findByText(/You have not reviewed any place yet/);
    expect(queries.getQueryData(["me", "reviews", "all"])).toBeDefined();
    press("Log out");
    expect(await screen.findByRole("heading", { name: "Home" })).toBeInTheDocument();
    await waitFor(() => expect(queries.getQueryData(["me", "reviews", "all"])).toBeUndefined());
    expect(client.setAccessToken).toHaveBeenLastCalledWith(null);
  });
});
