import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Search } from "lucide-react";
import { useState } from "react";
import { Link } from "react-router";
import { toProblem } from "../api/client";
import { ButtonLink, Notice, Spinner } from "../components/ui";
import { SECTIONS } from "../content/sections";
import { listPlaces } from "./api";
import { adminKey, AdminTitle, Choice, Pager, plural, Status, useFilters, VERIFICATION } from "./parts";

const SELECT = "rounded-md border border-line bg-surface px-3 py-2 text-sm outline-none focus:border-link";

export function PlacesPage() {
  const { read, change, page, goTo } = useFilters();
  const q = read("q");
  const search = { q, status: read("status"), section: read("section"), verification: read("verification"), page };
  const [text, setText] = useState(q ?? "");
  const places = useQuery({ queryKey: adminKey("places", search), queryFn: () => listPlaces(search), placeholderData: keepPreviousData });

  return (
    <>
      <AdminTitle title="Places" actions={<ButtonLink to="/admin/places/new" variant="dark">Add a place</ButtonLink>}>
        Everything on the site, plus drafts and archived places that visitors cannot see.
      </AdminTitle>
      <div className="space-y-4">
        <form role="search" className="relative max-w-xl" onSubmit={(event) => { event.preventDefault(); change("q", text.trim() || undefined); }}>
          <Search aria-hidden className="pointer-events-none absolute left-3.5 top-1/2 size-4 -translate-y-1/2 text-muted" />
          <input type="search" aria-label="Search places" placeholder="Name or area, then Enter" maxLength={60} value={text}
            onChange={(event) => { setText(event.target.value); if (!event.target.value) { change("q", undefined); } }}
            className="w-full rounded-md border border-line bg-surface py-2.5 pl-10 pr-3 outline-none placeholder:text-muted focus:border-link" />
        </form>
        <div className="flex flex-wrap items-center gap-3">
          <Choice label="Status" value={search.status} onChange={(value) => change("status", value)} options={[
            { value: undefined, label: "All" }, { value: "DRAFT", label: "Drafts" }, { value: "ACTIVE", label: "Published" }, { value: "ARCHIVED", label: "Archived" },
          ]} />
          <select aria-label="Section" className={SELECT} value={search.section ?? ""} onChange={(event) => change("section", event.target.value || undefined)}>
            <option value="">Every section</option>
            {SECTIONS.map((info) => <option key={info.section} value={info.section}>{info.title}</option>)}
          </select>
          <select aria-label="How sure we are" className={SELECT} value={search.verification ?? ""} onChange={(event) => change("verification", event.target.value || undefined)}>
            <option value="">Checked or not</option>
            {VERIFICATION.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </select>
        </div>
      </div>
      {places.isPending && <Spinner />}
      {places.isError && <Notice tone="error">{toProblem(places.error).message}</Notice>}
      {places.data && (places.data.items.length === 0 ? <p className="border-t border-line pt-6 text-muted">No place fits. Try fewer filters.</p> : (
        <section className={places.isPlaceholderData ? "opacity-60" : ""}>
          <p className="mb-2 text-sm text-muted">{plural(places.data.totalItems, "place")}, newest first</p>
          <ul className="border-t border-line">
            {places.data.items.map((place) => (
              <li key={place.id} className="border-b border-line">
                <Link to={`/admin/places/${place.id}`} className="group flex items-center justify-between gap-4 py-3">
                  <span className="min-w-0">
                    <span className="block truncate font-semibold group-hover:underline">{place.name}</span>
                    <span className="block truncate text-sm text-muted">{[place.categoryName, place.area].filter(Boolean).join(" · ")}</span>
                  </span>
                  <span className="flex shrink-0 flex-col items-end gap-1 sm:flex-row sm:items-center sm:gap-3">
                    {place.reviewCount > 0 && <span className="text-sm text-muted">{plural(place.reviewCount, "review")}</span>}
                    <span className="hidden text-sm text-muted md:block">{VERIFICATION.find(({ value }) => value === place.verification)?.label}</span>
                    <Status status={place.status} />
                  </span>
                </Link>
              </li>
            ))}
          </ul>
          <Pager data={places.data} goTo={goTo} />
        </section>
      ))}
    </>
  );
}
