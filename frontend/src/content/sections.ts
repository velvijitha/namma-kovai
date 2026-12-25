import type { Section } from "../api/types";

/** One part of the site that lists places of one section, e.g. "Hotels & Stays". */
export interface SectionInfo {
  section: Exclude<Section, "EVENTS">;
  path: string;
  /** Short name for the menu. */
  label: string;
  title: string;
  intro: string;
}

/** In the order of the research document's sitemap (section 16.1). */
export const SECTIONS: SectionInfo[] = [
  {
    section: "FOOD", path: "/food", label: "Food", title: "Food & Dining",
    intro: "Kongu meals, tiffin institutions, biryani houses, bakeries, cafes and restobars.",
  },
  {
    section: "STAYS", path: "/stays", label: "Stays", title: "Hotels & Stays",
    intro: "Premium, business and mid-range hotels across the city and near the airport.",
  },
  {
    section: "VISIT", path: "/visit", label: "Visit", title: "Places to Visit",
    intro: "Museums, temples, parks and lakes in the city, and waterfalls, hills and wildlife across the district.",
  },
  {
    section: "SHOPPING", path: "/shopping", label: "Shopping", title: "Shopping",
    intro: "Malls and the old shopping streets for textiles, jewellery and everyday buys.",
  },
  {
    section: "EDUCATION", path: "/education", label: "Colleges & Schools", title: "Colleges & Schools",
    intro: "Universities, engineering, arts and science, medical and law colleges, and schools.",
  },
  {
    section: "CAREERS", path: "/training", label: "Training", title: "Training & Careers",
    intro: "Coaching centres, tech parks and startup incubators.",
  },
  {
    section: "HEALTH", path: "/health", label: "Health", title: "Healthcare",
    intro: "Multispeciality, government, specialty and eye hospitals. In an emergency, call 112.",
  },
  {
    section: "ENTERTAINMENT", path: "/entertainment", label: "Movies", title: "Movies & Entertainment", intro: "Cinemas across the city. Films, showtimes and tickets change daily.",
  },
  {
    section: "SPORTS", path: "/sports", label: "Sports", title: "Sports & Fitness",
    intro: "Stadiums, sports academies, turfs and athletics.",
  },
  {
    section: "SERVICES", path: "/services", label: "Services", title: "Businesses & Services",
    intro: "Government offices, banks, home services and other everyday needs.",
  },
  {
    section: "TRANSPORT", path: "/transport", label: "Transport", title: "Transport",
    intro: "Getting to and around Coimbatore: airport, trains, buses, taxis and parking.",
  },
];

export function sectionInfo(section: Section): SectionInfo | undefined {
  return SECTIONS.find((info) => info.section === section);
}

/** A link in the menu or the footer. */
export interface NavItem {
  to: string;
  label: string;
  title: string;
}

const bySection = (section: SectionInfo["section"]): NavItem => {
  const info = sectionInfo(section)!;
  return { to: info.path, label: info.label, title: info.title };
};

/** The whole sitemap, in the order of the research document. */
export const SITEMAP: NavItem[] = [
  { to: "/", label: "Home", title: "Home" },
  { to: "/areas", label: "Areas", title: "Explore Areas" },
  bySection("FOOD"),
  bySection("STAYS"),
  bySection("VISIT"),
  bySection("SHOPPING"),
  bySection("EDUCATION"),
  bySection("CAREERS"),
  bySection("HEALTH"),
  bySection("ENTERTAINMENT"),
  bySection("SPORTS"),
  { to: "/events", label: "Events", title: "Events & Hackathons" },
  bySection("SERVICES"),
  bySection("TRANSPORT"),
  { to: "/about", label: "About", title: "About Coimbatore" },
  { to: "/suggest", label: "Suggest", title: "Suggest an Edit / Add a Listing" },
];

/**
 * The tab row in the header: every section, the most used first (the logo is the way home). It
 * scrolls sideways where it does not fit; "More" also lists every kind of place in each section.
 */
export const MAIN_TABS = [
  "/food", "/events", "/education", "/visit", "/stays", "/entertainment", "/shopping",
  "/health", "/training", "/sports", "/services", "/transport", "/areas",
];

/** The section behind a page of the sitemap, if it lists places or events. */
export function sectionOfPath(path: string): Section | undefined {
  return path === "/events" ? "EVENTS" : SECTIONS.find((info) => info.path === path)?.section;
}
