import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { toProblem } from "../api/client";
import { Button, ExternalLink, Notice, Spinner } from "../components/ui";
import { date, isWebAddress } from "../lib/format";
import { listMapChecks, startMapCheck, type MapCheck } from "./api";
import { adminKey, AdminTitle, number, plural, Problem, useChange } from "./parts";

function Check({ check }: { check: MapCheck }) {
  const numbers = [
    ["Seen on the map", check.elements], ["Added", check.added], ["Already here", check.alreadyListed],
    ["Doubles left out", check.duplicates], ["No fitting category", check.notSorted], ["Not saved", check.failed],
  ] as const;
  return (
    <li className="space-y-4 border-b border-line py-6">
      <p>
        <span className="font-semibold">{date(check.startedAt)}</span>
        <span className="text-sm text-muted">
          {check.trigger === "ADMIN" ? " · started by an administrator" : " · weekly check"}
          {check.mapDate && ` · map data from ${date(check.mapDate)}`}
        </span>
      </p>
      {check.status === "FAILED"
        ? <Notice tone="error">It did not work: {check.message ?? "no reason given"}. Nothing was changed, and the next check tries again.</Notice>
        : (
          <dl className="grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-6">
            {numbers.map(([label, value]) => (
              <div key={label} className="flex flex-col">
                <dt className="order-2 text-sm text-muted">{label}</dt>
                <dd className="font-board text-2xl leading-tight">{number(value)}</dd>
              </div>
            ))}
          </dl>
        )}
      {check.addedPlaces.length > 0 && (
        <details>
          <summary className="cursor-pointer text-sm font-semibold">{plural(check.addedPlaces.length, "new place")}</summary>
          <ul className="mt-2 columns-1 gap-8 text-sm sm:columns-2">
            {check.addedPlaces.map((place) => (
              <li key={place.id} className="break-inside-avoid py-1"><Link to={`/admin/places/${place.id}`} className="text-link hover:underline">{place.name}</Link></li>
            ))}
          </ul>
        </details>
      )}
      {check.missingPlaces.length > 0 && (
        <details>
          <summary className="cursor-pointer text-sm font-semibold">{plural(check.missingPlaces.length, "place")} no longer on the map</summary>
          <p className="mt-2 text-sm text-muted">Nothing was removed. Open each one, see whether it has really closed, and archive it if so.</p>
          <ul className="mt-2 text-sm">
            {check.missingPlaces.map((place) => (
              <li key={place.id} className="flex flex-wrap gap-x-4 py-1">
                <Link to={`/admin/places/${place.id}`} className="text-link hover:underline">{place.name}</Link>
                {isWebAddress(place.source) && <ExternalLink href={place.source} className="text-muted">where it was on the map</ExternalLink>}
              </li>
            ))}
          </ul>
        </details>
      )}
    </li>
  );
}

export function MapCheckPage() {
  const checks = useQuery({ queryKey: adminKey("map-checks"), queryFn: listMapChecks });
  const [asking, setAsking] = useState(false);
  const start = useChange(() => startMapCheck(), () => setAsking(false));
  return (
    <>
      <AdminTitle title="Map check"
        actions={!asking && !start.isSuccess && <Button variant="light" onClick={() => setAsking(true)}>Check now</Button>}>
        Once a week the site asks OpenStreetMap, the free world map, for places in and around Coimbatore and adds the ones we do not have.
      </AdminTitle>
      {asking && (
        <div className="space-y-4 border-l-[3px] border-warn bg-surface px-5 py-4">
          <p>This takes a few minutes and publishes every new place it finds straight away, marked "Needs verification". Start it?</p>
          <Problem error={start.error} />
          <div className="flex gap-2">
            <Button disabled={start.isPending} onClick={() => start.mutate(undefined)}>Start the check</Button>
            <Button variant="light" onClick={() => { setAsking(false); start.reset(); }}>Not now</Button>
          </div>
        </div>
      )}
      {start.isSuccess && (
        <Notice tone="success">
          The check is running. Its result appears here in a few minutes.{" "}
          <button type="button" className="font-semibold underline underline-offset-4" onClick={() => void checks.refetch()}>Look again</button>
        </Notice>
      )}
      {checks.isPending && <Spinner />}
      {checks.isError && <Notice tone="error">{toProblem(checks.error).message}</Notice>}
      {checks.data && (checks.data.length === 0
        ? <p className="border-t border-line pt-6 text-muted">No check has run yet.</p>
        : <ul className="border-t border-line">{checks.data.map((check) => <Check key={check.id} check={check} />)}</ul>)}
    </>
  );
}
