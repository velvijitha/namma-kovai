import { useQuery } from "@tanstack/react-query";
import { ArrowRight } from "lucide-react";
import { Link } from "react-router";
import { Notice, Spinner } from "../components/ui";
import { SECTIONS } from "../content/sections";
import { date } from "../lib/format";
import { getOverview, listMapChecks, type Overview, type PopularPlace, type SectionHealth } from "./api";
import { adminKey, AdminTitle, number, plural } from "./parts";

/** The to-do list. A line only appears when there is something to do. */
function Waiting({ waiting }: { waiting: Overview["waiting"] }) {
  const checks = useQuery({ queryKey: adminKey("map-checks"), queryFn: listMapChecks });
  const last = checks.data?.[0];
  const jobs = [
    waiting.suggestions > 0 && {
      to: "/admin/suggestions", text: `${plural(waiting.suggestions, "suggestion")} to answer`,
      note: waiting.oldestSuggestion && `The oldest is from ${date(waiting.oldestSuggestion)}`,
    },
    waiting.draftPlaces > 0 && { to: "/admin/places?status=DRAFT", text: `${plural(waiting.draftPlaces, "place")} not published yet`, note: null },
    waiting.draftEvents > 0 && { to: "/admin/events?status=DRAFT", text: `${plural(waiting.draftEvents, "event")} not published yet`, note: null },
    last?.status === "FAILED" && { to: "/admin/map-check", text: "The last map check did not work", note: last.message },
    last && last.missingPlaces.length > 0 && {
      to: "/admin/map-check", text: `${plural(last.missingPlaces.length, "place")} gone from OpenStreetMap`, note: "Closed, or only renamed. Worth a look",
    },
  ].filter((job) => !!job);
  return (
    <section aria-labelledby="waiting">
      <h2 id="waiting" className="mb-3 font-board text-2xl">Waiting for you</h2>
      {jobs.length === 0 ? <p className="border-t border-line pt-4 text-muted">Nothing. Everything is answered and published.</p> : (
        <ul className="border-t border-line">
          {jobs.map((job) => (
            <li key={job.text} className="border-b border-line">
              <Link to={job.to} className="group flex items-center justify-between gap-4 py-3.5">
                <span>
                  <span className="font-semibold group-hover:underline">{job.text}</span>
                  {job.note && <span className="block text-sm text-muted">{job.note}</span>}
                </span>
                <ArrowRight aria-hidden className="size-4 shrink-0 text-muted group-hover:text-lime" />
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function Numbers({ totals }: { totals: Overview["totals"] }) {
  const numbers = [
    { label: "Published places", value: totals.places, note: `${number(totals.archivedPlaces)} archived` },
    { label: "Coming events", value: totals.upcomingEvents, note: "not over yet" },
    { label: "Members", value: totals.users, note: `${number(totals.newUsers)} new in 30 days` },
    { label: "Reviews", value: totals.reviews, note: totals.hiddenReviews ? `${number(totals.newReviews)} new, ${number(totals.hiddenReviews)} hidden` : `${number(totals.newReviews)} new in 30 days` },
    { label: "Saved places", value: totals.saves, note: "by all members" },
  ];
  return (
    <dl className="grid grid-cols-2 gap-x-6 gap-y-6 sm:grid-cols-3 lg:grid-cols-5">
      {numbers.map(({ label, value, note }) => (
        <div key={label} className="flex flex-col">
          <dt className="order-2 mt-1 text-sm font-semibold">{label}</dt>
          <dd className="order-1 font-board text-4xl leading-none">{number(value)}</dd>
          <dd className="order-3 text-sm text-muted">{note}</dd>
        </div>
      ))}
    </dl>
  );
}

const share = (part: number, all: number) => (all === 0 ? "0%" : part > 0 && part / all < 0.01 ? "under 1%" : `${Math.floor((part / all) * 100)}%`);

/** One bar per section, all in one colour, because there is only one thing to compare: the number of listings. */
function Sections({ sections }: { sections: SectionHealth[] }) {
  const most = Math.max(1, ...sections.map((row) => row.listings));
  return (
    <section aria-labelledby="sections">
      <h2 id="sections" className="font-board text-2xl">How complete the sections are</h2>
      <p className="mb-4 mt-1 text-sm text-muted">Published places, and how many of them have a photo of their own, a longer text and checked details.</p>
      <div className="overflow-x-auto">
        <table className="w-full min-w-[600px] text-left text-sm tabular-nums">
          <thead className="text-muted">
            <tr className="border-b border-line">
              <th scope="col" className="py-2 pr-4 font-medium">Section</th>
              <th scope="col" className="w-2/5 py-2 pr-4 font-medium">Places</th>
              <th scope="col" className="py-2 pr-4 text-right font-medium">Own photo</th>
              <th scope="col" className="py-2 pr-4 text-right font-medium">Longer text</th>
              <th scope="col" className="py-2 text-right font-medium">Checked</th>
            </tr>
          </thead>
          <tbody>
            {sections.map((row) => (
              <tr key={row.section} className="border-b border-line">
                <th scope="row" className="py-2.5 pr-4 font-semibold">
                  <Link to={`/admin/places?section=${row.section}&status=ACTIVE`} className="hover:underline">
                    {SECTIONS.find((info) => info.section === row.section)?.title ?? row.section}
                  </Link>
                </th>
                <td className="py-2.5 pr-4">
                  <span className="flex items-center gap-2.5">
                    <span aria-hidden className="h-3 rounded-r-[4px] bg-link" style={{ width: `${(row.listings / most) * 82}%`, minWidth: 2 }} />
                    {number(row.listings)}
                  </span>
                </td>
                {[row.withPhoto, row.withDetails, row.checked].map((part, index) => (
                  <td key={index} className="py-2.5 pr-4 text-right last:pr-0" title={`${number(part)} of ${number(row.listings)}`}>{share(part, row.listings)}</td>
                ))}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function Popular({ title, places, empty }: { title: string; places: PopularPlace[]; empty: string }) {
  return (
    <section>
      <h2 className="mb-3 font-board text-2xl">{title}</h2>
      {places.length === 0 ? <p className="border-t border-line pt-4 text-sm text-muted">{empty}</p> : (
        <ol className="border-t border-line text-sm">
          {places.map((place) => (
            <li key={place.id} className="flex justify-between gap-4 border-b border-line py-2.5">
              <Link to={`/admin/places/${place.id}`} className="min-w-0 truncate font-semibold hover:underline">{place.name}</Link>
              <span className="shrink-0 text-muted">{plural(place.people, "person", "people")}</span>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

export function OverviewPage() {
  const overview = useQuery({ queryKey: adminKey("overview"), queryFn: getOverview });
  return (
    <>
      <AdminTitle title="Overview" />
      {overview.isPending && <Spinner />}
      {overview.isError && <Notice tone="error">The numbers could not be loaded. Please try again in a minute.</Notice>}
      {overview.data && (
        <div className="space-y-12">
          <Waiting waiting={overview.data.waiting} />
          <Numbers totals={overview.data.totals} />
          <Sections sections={overview.data.sections} />
          <div className="grid gap-10 md:grid-cols-2">
            <Popular title="Opened by the most members" places={overview.data.mostOpened} empty="Nobody has opened a place while logged in yet." />
            <Popular title="Saved by the most members" places={overview.data.mostSaved} empty="Nobody has saved a place yet." />
          </div>
          <p className="text-sm text-muted">
            Openings count logged-in members only, and only until they clear their history. We never see who opened or saved a place.
          </p>
        </div>
      )}
    </>
  );
}
