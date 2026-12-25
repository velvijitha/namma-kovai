import { useState } from "react";
import { toProblem } from "../api/client";
import type { Weekday } from "../api/types";
import { Button, Notice, TextField } from "../components/ui";
import { dayName, WEEK } from "../lib/format";
import { saveHours, type AdminPlace } from "./api";
import { Problem, useChange } from "./parts";

interface Slot { opensAt: string; closesAt: string }
type Days = Record<Weekday, Slot[]>;

const TIME = "rounded-md border border-line bg-surface px-3 py-2 text-sm outline-none focus:border-link";

/** A day without times is a closed day. Without checked hours the website says nothing at all. */
export function HoursForm({ place }: { place: AdminPlace }) {
  const hours = place.openingHours;
  const [days, setDays] = useState<Days>(() => Object.fromEntries(WEEK.map((day) => [day,
    hours?.slots.filter((slot) => slot.day === day).map(({ opensAt, closesAt }) => ({ opensAt, closesAt })) ?? []])) as Days);
  const [verifiedOn, setVerifiedOn] = useState(hours?.verifiedOn ?? "");
  const [source, setSource] = useState(hours?.source ?? "");
  const save = useChange((remove: boolean) => saveHours(place.id, remove ? null : {
    verifiedOn: verifiedOn || (null as unknown as string),
    source: source.trim() || (null as unknown as string),
    slots: WEEK.flatMap((day) => days[day].map((slot) => ({ day, ...slot }))),
  }), (saved) => {
    if (!saved.openingHours) {
      setDays(Object.fromEntries(WEEK.map((day) => [day, []])) as unknown as Days);
      setVerifiedOn("");
      setSource("");
    }
  });
  const errors = save.isError ? toProblem(save.error).fields : {};
  const slotError = Object.entries(errors).find(([name]) => name.startsWith("slots"))?.[1];
  const change = (day: Weekday, slots: Slot[]) => setDays((old) => ({ ...old, [day]: slots }));
  const monday = days.MONDAY;

  return (
    <section aria-labelledby="hours" className="border-t border-line pt-8">
      <h2 id="hours" className="font-board text-2xl">Opening hours</h2>
      <p className="mb-5 mt-1 text-sm text-muted">Only from the official website or a board you have seen. Leave everything empty when you are not sure.</p>
      <form noValidate className="space-y-5" onSubmit={(event) => { event.preventDefault(); save.mutate(false); }}>
        <ul className="border-t border-line">
          {WEEK.map((day) => (
            <li key={day} className="flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-line py-2.5">
              <span className="w-28 text-sm font-semibold">{dayName(day)}</span>
              {days[day].length === 0 && <span className="text-sm text-muted">Closed</span>}
              {days[day].map((slot, index) => (
                <span key={index} className="flex items-center gap-2 text-sm">
                  <input type="time" aria-label={`${dayName(day)} opens`} className={TIME} value={slot.opensAt}
                    onChange={(event) => change(day, days[day].map((other, at) => (at === index ? { ...other, opensAt: event.target.value } : other)))} />
                  to
                  <input type="time" aria-label={`${dayName(day)} closes`} className={TIME} value={slot.closesAt}
                    onChange={(event) => change(day, days[day].map((other, at) => (at === index ? { ...other, closesAt: event.target.value } : other)))} />
                  <button type="button" className="text-link hover:underline" onClick={() => change(day, days[day].filter((_, at) => at !== index))}>
                    Remove<span className="sr-only"> these {dayName(day)} times</span>
                  </button>
                </span>
              ))}
              <button type="button" className="ml-auto text-sm text-link hover:underline" onClick={() => change(day, [...days[day], { opensAt: "09:00", closesAt: "18:00" }])}>
                Add times<span className="sr-only"> on {dayName(day)}</span>
              </button>
            </li>
          ))}
        </ul>
        {monday.length > 0 && (
          <Button type="button" variant="light" onClick={() => setDays(Object.fromEntries(WEEK.map((day) => [day, monday.map((slot) => ({ ...slot }))])) as Days)}>
            Same times as Monday on every day
          </Button>
        )}
        <div className="grid gap-5 sm:grid-cols-2">
          <TextField label="Hours checked on" name="hoursVerifiedOn" type="date" value={verifiedOn} error={errors.verifiedOn} onChange={(event) => setVerifiedOn(event.target.value)} />
          <TextField label="Where from" name="hoursSource" maxLength={500} value={source} error={errors.source} onChange={(event) => setSource(event.target.value)} hint="A web address, or: Board at the entrance" />
        </div>
        {slotError && <Notice tone="error">The times: {slotError}. Add at least one day, or remove the hours.</Notice>}
        {!slotError && <Problem error={save.error} />}
        {save.isSuccess && <Notice tone="success">Saved.</Notice>}
        <div className="flex flex-wrap gap-2">
          <Button type="submit" disabled={save.isPending}>Save the hours</Button>
          {hours && <Button type="button" variant="light" disabled={save.isPending} onClick={() => save.mutate(true)}>Remove the hours</Button>}
        </div>
      </form>
    </section>
  );
}
