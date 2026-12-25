import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Bookmark, ChevronDown, History, Search, X } from "lucide-react";
import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { Link, NavLink, Outlet, ScrollRestoration, useLocation, useNavigate, useSearchParams } from "react-router";
import { clearSearches, listCategories, listSearches } from "../api/endpoints";
import { useAuth } from "../auth/AuthContext";
import { MAIN_TABS, sectionOfPath, SITEMAP } from "../content/sections";
import { Logo } from "./Logo";

/** The last searches of a logged-in reader, under the search box while it is empty. */
function LastSearches({ onChoose }: { onChoose: () => void }) {
  const queryClient = useQueryClient();
  const searches = useQuery({ queryKey: ["me", "searches"], queryFn: listSearches });
  const clear = useMutation({
    mutationFn: clearSearches,
    onSuccess: () => queryClient.setQueryData(["me", "searches"], []),
  });
  if (!searches.data || searches.data.length === 0) {
    return null;
  }
  return (
    // Pressing the mouse here must not take the focus from the box, or the list would close before the click.
    <div onMouseDown={(event) => event.preventDefault()}
      className="absolute inset-x-0 top-full z-40 mt-1.5 overflow-hidden rounded-xl border border-line bg-surface py-1.5 shadow-xl">
      <div className="flex items-center justify-between px-4 py-1.5 text-xs text-muted">
        <span>Your last searches</span>
        <button type="button" disabled={clear.isPending} onClick={() => clear.mutate()} className="font-semibold text-link underline-offset-4 hover:underline">
          Clear
        </button>
      </div>
      <ul>
        {searches.data.map((search) => (
          <li key={search}>
            <Link to={`/search?q=${encodeURIComponent(search)}`} onClick={onChoose}
              className="flex items-center gap-3 px-4 py-2 text-[15px] outline-none hover:bg-page focus-visible:bg-page">
              <History aria-hidden className="size-4 shrink-0 text-muted" />
              <span className="truncate">{search}</span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** The search box: small in the header, large at the top of the home page. */
export function SearchBox({ className = "", large = false, label = "Search namma kovai" }: { className?: string; large?: boolean; label?: string }) {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const location = useLocation();
  const [text, setText] = useState("");
  const [open, setOpen] = useState(false);
  const { user } = useAuth();

  // Show the current search in the box, and empty it on other pages.
  useEffect(() => {
    setText(location.pathname === "/search" ? (params.get("q") ?? "") : "");
  }, [location.pathname, params]);

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const query = text.trim();
    if (query) {
      setOpen(false);
      navigate(`/search?q=${encodeURIComponent(query)}`);
    }
  };

  return (
    <form role="search" onSubmit={submit} className={`relative ${className}`}
      onFocus={() => setOpen(true)}
      onBlur={(event) => !event.currentTarget.contains(event.relatedTarget) && setOpen(false)}
      onKeyDown={(event) => event.key === "Escape" && setOpen(false)}>
      <Search aria-hidden className={`pointer-events-none absolute top-1/2 -translate-y-1/2 text-muted ${large ? "left-4 size-5" : "left-3 size-[18px]"}`} />
      <input
        type="search"
        value={text}
        onChange={(event) => setText(event.target.value)}
        maxLength={60}
        placeholder={large ? "Biryani, Peelamedu, PSG..." : "Search Kovai"}
        aria-label={label}
        className={`w-full border border-line bg-surface text-ink outline-none transition-colors placeholder:text-muted focus:border-lime ${large
          ? "rounded-xl py-3.5 pl-12 pr-4 text-base"
          : "rounded-md py-2 pl-10 pr-3 text-[15px]"}`}
      />
      {open && user && !text && <LastSearches onChoose={() => setOpen(false)} />}
    </form>
  );
}

function Account() {
  const { user, checking } = useAuth();
  const location = useLocation();
  if (checking) {
    return <span className="size-9 shrink-0" />;
  }
  if (!user) {
    const next = encodeURIComponent(location.pathname + location.search);
    return (
      <Link to={`/login?next=${next}`} className="shrink-0 whitespace-nowrap rounded-md bg-green px-4 py-2 text-sm font-semibold text-ink hover:bg-accent">
        Log in
      </Link>
    );
  }
  return (
    <span className="flex items-center gap-2">
      {user.roles.includes("ADMIN") && (
        <Link to="/admin" className="hidden shrink-0 rounded-md border border-line px-3 py-1.5 text-sm font-semibold hover:bg-surface sm:block">Admin</Link>
      )}
      <NavLink to="/saved" aria-label="Saved places" title="Saved places"
        className={({ isActive }) => `grid size-9 shrink-0 place-items-center rounded-full hover:bg-surface ${isActive ? "text-lime" : "text-ink"}`}>
        <Bookmark aria-hidden className="size-5" />
      </NavLink>
      <Link
        to="/account"
        aria-label={`Your account, ${user.displayName}`}
        className="grid size-9 shrink-0 place-items-center rounded-full bg-green text-sm font-bold uppercase hover:bg-accent"
      >
        {user.displayName.trim().charAt(0)}
      </Link>
    </span>
  );
}

/** The red line under the current page is the only place the header uses colour. */
const TAB = "shrink-0 whitespace-nowrap border-b-[3px] py-3 text-[15px] font-medium transition-colors lg:text-sm xl:text-[15px]";
const tabColour = (active: boolean) => (active ? "border-kovai text-ink" : "border-transparent text-muted hover:text-ink");

/**
 * The panel behind "More": every page of the sitemap, and under each section the kinds of places
 * it has (Engineering colleges, Schools, Banks...), each opening that section already filtered.
 */
function SiteMenu({ onClose, onEscape }: { onClose: () => void; onEscape: () => void }) {
  const first = useRef<HTMLAnchorElement>(null);
  // The same list (and cache) as the home page. Until it arrives, the menu shows the sections only.
  const categories = useQuery({ queryKey: ["categories", "all"], queryFn: () => listCategories(), staleTime: 5 * 60_000 });
  // Focus the first link once, when the menu opens.
  useEffect(() => first.current?.focus(), []);
  useEffect(() => {
    const onKey = (event: KeyboardEvent) => event.key === "Escape" && onEscape();
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [onEscape]);

  return (
    <div id="site-menu" className="max-h-[75dvh] overflow-y-auto border-t border-line bg-surface">
      <nav aria-label="All pages" className="page-width columns-2 gap-8 py-6 sm:columns-3 lg:columns-4">
        {SITEMAP.map(({ to, title }, index) => {
          const section = sectionOfPath(to);
          const kinds = section ? (categories.data ?? []).filter((kind) => kind.section === section && kind.count > 0) : [];
          return (
            <div key={to} className="break-inside-avoid pb-4">
              <Link to={to} ref={index === 0 ? first : undefined} onClick={onClose}
                className="block py-1 font-board text-xl text-ink hover:text-link">
                {title}
              </Link>
              {kinds.length > 0 && (
                <ul className="space-y-1 text-sm leading-snug">
                  {kinds.map((kind) => (
                    <li key={kind.slug}>
                      <Link to={`${to}?category=${kind.slug}`} onClick={onClose} className="text-muted hover:text-ink">
                        {kind.name}
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          );
        })}
      </nav>
    </div>
  );
}

export function Layout() {
  const [menuOpen, setMenuOpen] = useState(false);
  const moreButton = useRef<HTMLButtonElement>(null);
  const escapeMenu = useCallback(() => {
    setMenuOpen(false);
    moreButton.current?.focus();
  }, []);
  const location = useLocation();
  // A new page closes the menu.
  useEffect(() => setMenuOpen(false), [location.pathname]);
  const tabs = MAIN_TABS.map((to) => SITEMAP.find((item) => item.to === to)!);

  return (
    <div className="flex min-h-dvh flex-col">
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded-md focus:bg-surface focus:px-4 focus:py-2">
        Skip to content
      </a>
      <header className="sticky top-0 z-30 border-b border-line bg-page">
        {/* Phone: logo and account, then search, then the tabs. Wider: logo, search and account on
            one line and every section in a row under them. */}
        <div className="page-width flex flex-wrap items-center gap-x-5 xl:gap-x-8">
          <Link to="/" className="shrink-0 py-3" aria-label="namma kovai home">
            <Logo className="h-10 w-auto" />
          </Link>
          <span className="order-2 ml-auto lg:order-3 lg:ml-0"><Account /></span>
          <SearchBox className="order-3 w-full lg:order-2 lg:ml-auto lg:w-80" />
          <div className="order-4 flex w-full min-w-0 items-end gap-5">
            {/* On small screens the row fades out on the right, so it reads as "swipe for more". */}
            <nav aria-label="Main" className="no-scrollbar flex min-w-0 gap-5 overflow-x-auto pr-6 max-lg:[mask-image:linear-gradient(to_right,black_85%,transparent)] lg:gap-4 lg:pr-0 xl:gap-6">
              {tabs.map(({ to, label }) => (
                <NavLink key={to} to={to} className={({ isActive }) => `${TAB} ${tabColour(isActive)}`}>
                  {label}
                </NavLink>
              ))}
            </nav>
            <button ref={moreButton} type="button" aria-expanded={menuOpen} aria-controls="site-menu" onClick={() => setMenuOpen(!menuOpen)}
              className={`${TAB} ml-auto flex items-center gap-1 lg:ml-0 ${tabColour(menuOpen)}`}>
              More
              {menuOpen ? <X aria-hidden className="size-4" /> : <ChevronDown aria-hidden className="size-4" />}
            </button>
          </div>
        </div>
        {menuOpen && <SiteMenu onClose={() => setMenuOpen(false)} onEscape={escapeMenu} />}
      </header>

      <main id="main" className="w-full flex-1">
        <Outlet />
      </main>

      <footer className="mt-20 bg-surface">
        <div className="page-width grid gap-10 py-12 md:grid-cols-[1fr_1.4fr]">
          <div className="max-w-sm">
            <Logo className="h-12 w-auto" />
            <p className="mt-5 text-sm leading-relaxed text-muted">
              Kovai is this city, and also the small red gourd that climbs the hedges here. That is the fruit in our name.
            </p>
            <p className="mt-6 text-sm">
              <a href="tel:112" className="font-semibold text-ink underline decoration-kovai decoration-2 underline-offset-4">Emergency? Call 112</a>
              <span className="mt-1.5 block text-muted">Police, fire and ambulance. Other numbers are on the <Link to="/services" className="text-link hover:underline">Services</Link> page.</span>
            </p>
          </div>
          <nav aria-label="Sitemap">
            <ul className="columns-2 gap-8 text-[15px] sm:columns-3">
              {SITEMAP.map(({ to, title }) => (
                <li key={to} className="break-inside-avoid py-1"><Link to={to} className="text-muted hover:text-ink">{title}</Link></li>
              ))}
            </ul>
          </nav>
        </div>
        <div className="border-t border-line">
          <p className="page-width py-5 text-[13px] leading-relaxed text-muted">
            Listings come from our own December 2026 research and from{" "}
            <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer" className="underline underline-offset-2 hover:text-ink">© OpenStreetMap contributors</a>.
            Places move and close, so check before you travel. Photos are by people who shared them on Wikimedia Commons;{" "}
            <Link to="/credits" className="underline underline-offset-2 hover:text-ink">see who took them</Link>.
          </p>
        </div>
      </footer>
      {/* A page opened from the address bar has the key "default", whichever page it is. Without its own
          address as the key it would start where the last opened page was scrolled to. */}
      <ScrollRestoration getKey={({ key, pathname, search }) => (key === "default" ? pathname + search : key)} />
    </div>
  );
}
