import { useQuery } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { Link, NavLink, Navigate, Outlet, ScrollRestoration, useLocation } from "react-router";
import { useAuth } from "../auth/AuthContext";
import { Logo } from "../components/Logo";
import { Spinner } from "../components/ui";
import { NotFoundPage } from "../pages/NotFoundPage";
import { getOverview } from "./api";
import { adminKey } from "./parts";

const PAGES = [
  { to: "/admin", label: "Overview" },
  { to: "/admin/suggestions", label: "Suggestions" },
  { to: "/admin/reviews", label: "Reviews" },
  { to: "/admin/places", label: "Places" },
  { to: "/admin/events", label: "Events" },
  { to: "/admin/map-check", label: "Map check" },
  { to: "/admin/log", label: "Change log" },
];

/**
 * The frame around the admin pages: a side menu on a laptop, a row to swipe on a phone. Visitors get
 * the login page, and members who are not administrators the normal "not found" page.
 */
export function AdminLayout() {
  const { user, checking } = useAuth();
  const location = useLocation();
  const isAdmin = !!user?.roles.includes("ADMIN");
  const overview = useQuery({ queryKey: adminKey("overview"), queryFn: getOverview, enabled: isAdmin });

  // Search engines have no business here.
  useEffect(() => {
    const tag = document.createElement("meta");
    tag.name = "robots";
    tag.content = "noindex";
    document.head.append(tag);
    return () => tag.remove();
  }, []);

  // On a phone the menu is a row to swipe, so bring the current page's name into view.
  const menu = useRef<HTMLElement>(null);
  useEffect(() => {
    const current = menu.current?.querySelector<HTMLElement>("[aria-current=page]");
    if (menu.current && current) {
      menu.current.scrollLeft = current.offsetLeft - (menu.current.clientWidth - current.offsetWidth) / 2;
    }
  }, [location.pathname, isAdmin]);

  if (checking) {
    return <Spinner />;
  }
  if (!user) {
    return <Navigate to={`/login?next=${encodeURIComponent(location.pathname + location.search)}`} replace />;
  }
  if (!isAdmin) {
    return <NotFoundPage />;
  }
  const waiting = overview.data?.waiting.suggestions ?? 0;

  return (
    <div className="min-h-dvh lg:grid lg:grid-cols-[230px_minmax(0,1fr)]">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded-md focus:bg-surface focus:px-4 focus:py-2">
        Skip to content
      </a>
      <header className="sticky top-0 z-30 border-b border-line bg-surface lg:h-dvh lg:border-b-0 lg:border-r">
        <div className="flex items-center justify-between gap-4 px-4 pt-3 sm:px-6 lg:block lg:pt-6">
          <Link to="/" aria-label="namma kovai home"><Logo className="h-9 w-auto" /></Link>
          <p className="text-sm text-muted lg:mt-3">Admin · {user.displayName}</p>
        </div>
        <nav ref={menu} aria-label="Admin" className="no-scrollbar relative flex gap-1 overflow-x-auto px-3 py-2 lg:mt-5 lg:flex-col lg:px-3">
          {PAGES.map(({ to, label }) => (
            <NavLink key={to} to={to} end={to === "/admin"}
              className={({ isActive }) => `flex shrink-0 items-center justify-between gap-2 rounded-md px-3 py-2 text-[15px] font-medium ${isActive ? "bg-ink text-page" : "text-muted hover:bg-raised hover:text-ink"}`}>
              {label}
              {label === "Suggestions" && waiting > 0 && (
                <span className="rounded-full bg-lime px-2 text-xs font-bold leading-5 text-page">{waiting}<span className="sr-only"> waiting</span></span>
              )}
            </NavLink>
          ))}
          <Link to="/" className="shrink-0 rounded-md px-3 py-2 text-[15px] text-link hover:underline lg:mt-6">Back to the site</Link>
        </nav>
      </header>
      <main id="main" className="mx-auto w-full min-w-0 max-w-[1080px] space-y-8 px-4 py-8 sm:px-8 sm:py-10">
        <Outlet />
      </main>
      <ScrollRestoration />
    </div>
  );
}
