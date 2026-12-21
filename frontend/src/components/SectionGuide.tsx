import { ArrowRight, Phone, Search } from "lucide-react";
import { Link } from "react-router";
import type { Section } from "../api/types";
import {
  CAREER_PATHS, FOOD_CULTURE, FOOD_SITES, HEALTH_NOTE, HELPLINE_SOURCES, HELPLINES, HELPLINES_CHECKED, ITINERARIES, METRO_NOTE,
  OTHER_ENTERTAINMENT,
  SCHOOL_BOARDS, SERVICE_GROUPS, SHOPPING_FOR, STAY_SITES, STAY_TYPES, TRAINING_SEGMENTS, TRANSPORT_MODES,
  type Fact, type GuideLink,
} from "../content/guide";
import { mapSearchUrl } from "../lib/format";
import { ExternalLink, InfoCard, Notice } from "./ui";

function FactList({ facts }: { facts: Fact[] }) {
  return (
    <dl className="grid gap-x-8 gap-y-3 sm:grid-cols-2">
      {facts.map((fact) => (
        <div key={fact.title}>
          <dt className="font-semibold text-ink">{fact.title}</dt>
          <dd>{fact.text}</dd>
        </div>
      ))}
    </dl>
  );
}

function Bullets({ items }: { items: string[] }) {
  return (
    <ul className="list-disc space-y-1 pl-5 marker:text-accent">
      {items.map((item) => <li key={item}>{item}</li>)}
    </ul>
  );
}

/** Things we have not listed one by one: each opens a Google Maps search instead. */
export function MapSearchChips({ links }: { links: GuideLink[] }) {
  return (
    <ul className="flex flex-wrap gap-2">
      {links.map((link) => (
        <li key={link.label}>
          {link.to ? (
            <Link to={link.to} className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-page px-3 py-1.5 text-sm text-ink hover:border-accent">
              {link.label}
            </Link>
          ) : (
            <a href={mapSearchUrl(link.mapSearch ?? link.label)} target="_blank" rel="noreferrer"
              className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-page px-3 py-1.5 text-sm text-ink hover:border-accent">
              <Search aria-hidden className="size-3.5 text-muted" />
              {link.label}
              <span className="sr-only">(Google Maps search, opens in a new tab)</span>
            </a>
          )}
        </li>
      ))}
    </ul>
  );
}

/** The emergency and helpline numbers from the research, as tap-to-call links. */
export function Helplines() {
  return (
    <InfoCard title="Emergency and helpline numbers">
      <ul className="grid gap-2 sm:grid-cols-2">
        {HELPLINES.map((line) => (
          <li key={line.number}>
            <a href={`tel:${line.number}`} className="flex items-center gap-3 rounded-md border border-line bg-page px-3 py-2 hover:border-accent">
              <Phone aria-hidden className="size-4 shrink-0 text-link" />
              <span className="text-lg font-bold text-ink">{line.number}</span>
              <span>{line.name}</span>
            </a>
          </li>
        ))}
      </ul>
      <p className="text-xs">
        In an emergency, call 112. Numbers checked on {HELPLINES_CHECKED} against the official pages:{" "}
        {HELPLINE_SOURCES.map((source, index) => (
          <span key={source.href}>{index > 0 && ", "}<ExternalLink href={source.href}>{source.label}</ExternalLink></span>
        ))}.
      </p>
    </InfoCard>
  );
}

function Itineraries() {
  return (
    <section aria-labelledby="ideas">
      <h2 id="ideas" className="mb-5 font-board text-[28px] leading-none sm:text-[34px]">Ideas for a day out</h2>
      <div className="grid gap-x-6 gap-y-8 sm:grid-cols-2 lg:grid-cols-3">
        {ITINERARIES.map((plan) => (
          <div key={plan.title} className="border-t-2 border-ink pt-3">
            <h3 className="font-board text-xl leading-tight">{plan.title}</h3>
            <ol className="mt-3 flex flex-wrap items-center gap-x-1.5 gap-y-2 text-sm">
              {plan.stops.map((stop, index) => (
                <li key={stop.label} className="flex items-center gap-1.5">
                  {index > 0 && <ArrowRight aria-hidden className="size-3.5 text-muted" />}
                  <Link to={stop.to!} className="text-link underline-offset-4 hover:underline">{stop.label}</Link>
                </li>
              ))}
            </ol>
            {plan.note && <p className="mt-3 text-xs text-muted">{plan.note}</p>}
          </div>
        ))}
      </div>
    </section>
  );
}

/** Guide text shown with the listings of one section, from the city guide research. */
export function SectionGuide({ section }: { section: Section }) {
  switch (section) {
    case "FOOD":
      return (
        <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
          <InfoCard title="What to eat in Coimbatore">
            <Bullets items={FOOD_CULTURE} />
            <Link to="/about#food" className="inline-block font-semibold text-link hover:underline">More about Kongu food</Link>
          </InfoCard>
          <InfoCard title="Order online or book a table">
            <p>Each restaurant page has buttons that look the place up on Zomato, Swiggy and District. The city pages:</p>
            <ul className="space-y-1">
              {FOOD_SITES.map((site) => <li key={site.href}><ExternalLink href={site.href}>{site.label}</ExternalLink></li>)}
            </ul>
            <p className="text-xs">We never copy their menus, prices or ratings: they change too often.</p>
          </InfoCard>
        </div>
      );
    case "STAYS":
      return (
        <div className="grid gap-4 lg:grid-cols-2">
          <InfoCard title="Kinds of stay">
            <Bullets items={STAY_TYPES} />
          </InfoCard>
          <InfoCard title="Room prices and availability">
            <p>Rates change every day, so we do not show them. Check live prices with the hotel or a booking site:</p>
            <ul className="space-y-1">
              {STAY_SITES.map((site) => <li key={site.href}><ExternalLink href={site.href}>{site.label}</ExternalLink></li>)}
            </ul>
          </InfoCard>
        </div>
      );
    case "VISIT":
      return <Itineraries />;
    case "SHOPPING":
      return (
        <InfoCard title="What to shop for">
          <p>Not every shop is listed here yet. These open a Google Maps search:</p>
          <MapSearchChips links={SHOPPING_FOR} />
        </InfoCard>
      );
    case "EDUCATION":
      return <InfoCard title="Schools and boards"><p>{SCHOOL_BOARDS}</p></InfoCard>;
    case "CAREERS":
      return (
        <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
          <InfoCard title="What you can learn in Coimbatore">
            <FactList facts={TRAINING_SEGMENTS} />
          </InfoCard>
          <InfoCard title="Careers and opportunities">
            <Bullets items={CAREER_PATHS} />
            <Link to="/events" className="inline-block font-semibold text-link hover:underline">Hackathons, meetups and job fairs</Link>
          </InfoCard>
        </div>
      );
    case "HEALTH":
      return (
        <div className="space-y-4">
          <Notice tone="warning">{HEALTH_NOTE}</Notice>
          <Helplines />
        </div>
      );
    case "ENTERTAINMENT":
      return (
        <div className="grid gap-4 lg:grid-cols-2">
          <InfoCard title="Films and tickets">
            <p>
              Films, showtimes and seats change every day, so we do not copy them. Each cinema page has buttons that look
              the cinema up on BookMyShow and District. Cinema names and operators also change: tell us when one does.
            </p>
          </InfoCard>
          <InfoCard title="More to do">
            <MapSearchChips links={OTHER_ENTERTAINMENT} />
          </InfoCard>
        </div>
      );
    case "SERVICES":
      return (
        <div className="space-y-4">
          <Helplines />
          <InfoCard title="What this section will cover"><FactList facts={SERVICE_GROUPS} /></InfoCard>
        </div>
      );
    case "TRANSPORT":
      return (
        <div className="space-y-4">
          <InfoCard title="Getting around"><FactList facts={TRANSPORT_MODES} /></InfoCard>
          <Notice tone="warning"><span className="font-semibold">Metro: </span>{METRO_NOTE}</Notice>
        </div>
      );
    default:
      return null;
  }
}
