import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { createBrowserRouter, Navigate, RouterProvider, useLocation } from "react-router";
import { AuthProvider } from "./auth/AuthContext";
import { Layout } from "./components/Layout";
import { SECTIONS } from "./content/sections";
import "./index.css";

/** Old addresses from the first version of the site, e.g. /places?category=temples, keep working. */
function MovedTo({ path }: { path: string }) {
  const location = useLocation();
  return <Navigate to={path + location.search} replace />;
}

/*
 * Every page except the home page is its own file, downloaded the first time someone opens it.
 * Most visitors see a few pages, so they do not download the code of all the others.
 */
const router = createBrowserRouter([
  {
    element: <Layout />,
    hydrateFallbackElement: <div className="min-h-dvh bg-page" />,
    children: [
      { path: "/", lazy: async () => ({ Component: (await import("./pages/HomePage")).HomePage }) },
      // One page per section of the sitemap; the key gives each its own state.
      ...SECTIONS.map((info) => ({
        path: info.path,
        lazy: async () => {
          const { SectionPage } = await import("./pages/SectionPage");
          return { Component: () => <SectionPage key={info.path} info={info} /> };
        },
      })),
      { path: "/places", element: <MovedTo path="/visit" /> },
      { path: "/areas", lazy: async () => ({ Component: (await import("./pages/AreaPages")).AreasPage }) },
      { path: "/areas/:slug", lazy: async () => ({ Component: (await import("./pages/AreaPages")).AreaPage }) },
      { path: "/events", lazy: async () => ({ Component: (await import("./pages/EventPages")).EventsPage }) },
      { path: "/events/:slug", lazy: async () => ({ Component: (await import("./pages/EventPages")).EventPage }) },
      { path: "/p/:slug", lazy: async () => ({ Component: (await import("./pages/PlacePage")).PlacePage }) },
      { path: "/about", lazy: async () => ({ Component: (await import("./pages/AboutPage")).AboutPage }) },
      { path: "/credits", lazy: async () => ({ Component: (await import("./pages/CreditsPage")).CreditsPage }) },
      { path: "/suggest", lazy: async () => ({ Component: (await import("./pages/SuggestPage")).SuggestPage }) },
      { path: "/search", lazy: async () => ({ Component: (await import("./pages/SearchPage")).SearchPage }) },
      { path: "/login", lazy: async () => ({ Component: (await import("./pages/AuthPages")).LoginPage }) },
      { path: "/register", lazy: async () => ({ Component: (await import("./pages/AuthPages")).RegisterPage }) },
      { path: "/account", lazy: async () => ({ Component: (await import("./pages/AccountPage")).AccountPage }) },
      { path: "*", lazy: async () => ({ Component: (await import("./pages/NotFoundPage")).NotFoundPage }) },
    ],
  },
]);

// Lists change rarely, so a minute without asking the backend again is fine.
const queryClient = new QueryClient({
  defaultOptions: { queries: { staleTime: 60_000, retry: 1, refetchOnWindowFocus: false } },
});

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <RouterProvider router={router} />
      </AuthProvider>
    </QueryClientProvider>
  </StrictMode>,
);
