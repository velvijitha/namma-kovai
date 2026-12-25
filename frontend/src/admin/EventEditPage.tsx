import { useQuery } from "@tanstack/react-query";
import { useState, type ChangeEvent } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import { listAreas, listCategories } from "../api/endpoints";
import type { Area, CategoryCount, EventMode, Verification } from "../api/types";
import { Button, ButtonLink, Notice, SelectField, Spinner, TextArea, TextField } from "../components/ui";
import { changeEvent, getEvent, getSubmission, saveEvent, type AdminEvent, type AdminEventStatus, type AdminSubmission, type EventAction, type EventInput } from "./api";
import { adminKey, AdminTitle, orNull, Problem, safeVersion, Status, useChange, VERIFICATION } from "./parts";
import { SuggestionBox } from "./PlaceEditPage";

type TextName = Exclude<keyof EventInput, "version" | "categoryId" | "venuePlaceId" | "areaId">;
type Form = Record<TextName | "categoryId" | "areaId", string>;

const TEXTS: TextName[] = ["slug", "title", "summary", "description", "organizerName", "organizerUrl", "mode", "venueName", "startDate", "endDate",
  "startTime", "endTime", "dateNote", "registrationUrl", "registrationDeadline", "priceNote", "audience", "sourceUrl", "verification", "checkedOn"];

function start(event: AdminEvent | undefined, suggestion: AdminSubmission | undefined, areas: Area[]): Form {
  const form = Object.fromEntries(TEXTS.map((name) => [name, event?.event[name] ?? ""])) as Form;
  if (event) {
    // Seconds are of no use in a time field: "18:30:00" becomes "18:30".
    return {
      ...form, startTime: form.startTime.slice(0, 5), endTime: form.endTime.slice(0, 5), endDate: form.endDate || form.startDate,
      categoryId: String(event.categoryId), areaId: event.areaId === null ? "" : String(event.areaId),
    };
  }
  const details = suggestion?.details;
  return {
    ...form, verification: "NEEDS_VERIFICATION", title: details?.name ?? "", sourceUrl: details?.evidenceUrl ?? "",
    categoryId: details?.categoryId ? String(details.categoryId) : "", areaId: String(areas.find((area) => area.name === details?.area)?.id ?? ""),
  };
}

/** The part of an event this form edits; its status has buttons of its own. */
const content = ({ event, categoryId, venuePlaceId, areaId }: AdminEvent) => [{ ...event, status: null }, categoryId, venuePlaceId, areaId];

function EventForm({ event, suggestion, categories, areas }: { event?: AdminEvent; suggestion?: AdminSubmission; categories: CategoryCount[]; areas: Area[] }) {
  const navigate = useNavigate();
  const [form, setForm] = useState(() => start(event, suggestion, areas));
  const [opened, setOpened] = useState(event);
  const save = useChange(() => saveEvent(event?.id ?? null, {
    ...(Object.fromEntries(TEXTS.map((name) => [name, orNull(form[name])])) as Record<TextName, string | null>),
    mode: (form.mode || null) as EventMode | null,
    verification: form.verification as Verification,
    // Most events last one day, so an empty last day means the first day.
    endDate: orNull(form.endDate) ?? orNull(form.startDate),
    categoryId: form.categoryId ? Number(form.categoryId) : null,
    areaId: form.areaId ? Number(form.areaId) : null,
    venuePlaceId: event?.venuePlaceId ?? null,
    version: event && opened ? safeVersion(opened, event, content) : null,
  }), (saved) => {
    if (event) {
      setOpened(saved);
      setForm(start(saved, undefined, areas));
    } else {
      navigate(`/admin/events/${saved.id}${suggestion ? `?suggestion=${suggestion.id}` : ""}`, { replace: true });
    }
  });
  const errors = save.isError ? toProblem(save.error).fields : {};
  const field = (name: keyof Form) => ({
    name, value: form[name], error: errors[name],
    onChange: (change: ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
      const { value } = change.target;
      if (save.isSuccess) {
        save.reset();
      }
      setForm((old) => ({ ...old, [name]: value }));
    },
  });

  return (
    <form noValidate className="max-w-3xl space-y-10" onSubmit={(submit) => { submit.preventDefault(); save.mutate(undefined); }}>
      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">What it is</legend>
        <TextField label="Title" required maxLength={150} {...field("title")} />
        <SelectField label="Kind" errorName="The kind" required {...field("categoryId")}>
          <option value="">Choose one</option>
          {categories.filter(({ kind }) => kind === "EVENT").map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </SelectField>
        <TextArea label="Summary" required rows={2} maxLength={250} {...field("summary")} hint={`${form.summary.length} / 250. The text on the card, at least 10 characters.`} />
        <TextArea label="Longer text" rows={6} maxLength={5000} {...field("description")} />
        <TextField label="Who it is for" maxLength={200} {...field("audience")} placeholder="For example: college students" />
      </fieldset>

      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">When</legend>
        <div className="grid gap-5 sm:grid-cols-2">
          <TextField label="First day" type="date" required {...field("startDate")} />
          <TextField label="Last day" type="date" {...field("endDate")} hint="Empty means the same day." />
          <TextField label="Starts at" type="time" {...field("startTime")} hint="Leave empty if it was not announced." />
          <TextField label="Ends at" type="time" {...field("endTime")} />
        </div>
        <TextField label="Note about the date" maxLength={200} {...field("dateNote")} hint="For example: two listings give different days." />
      </fieldset>

      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">Where</legend>
        <div className="grid gap-5 sm:grid-cols-2">
          <SelectField label="How" {...field("mode")}>
            <option value="">Not announced</option>
            <option value="IN_PERSON">In person</option>
            <option value="ONLINE">Online</option>
            <option value="HYBRID">In person and online</option>
          </SelectField>
          <SelectField label="Area" {...field("areaId")}>
            <option value="">None</option>
            {areas.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
          </SelectField>
        </div>
        <TextField label="Venue" maxLength={150} {...field("venueName")}
          hint={event?.event.venue ? `Linked to the page of ${event.event.venue.name}.` : undefined} />
        {errors.venuePlaceId && <Notice tone="error">The linked venue {errors.venuePlaceId}.</Notice>}
      </fieldset>

      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">Organiser and registration</legend>
        <div className="grid gap-5 sm:grid-cols-2">
          <TextField label="Organiser" maxLength={150} {...field("organizerName")} />
          <TextField label="Organiser's website" type="url" placeholder="https://" maxLength={500} {...field("organizerUrl")} />
          <TextField label="Registration link" type="url" placeholder="https://" maxLength={500} {...field("registrationUrl")} />
          <TextField label="Register until" type="date" {...field("registrationDeadline")} />
        </div>
        <TextField label="Price" maxLength={100} {...field("priceNote")} hint="Only what the organiser announced, for example: Free entry" />
      </fieldset>

      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">Proof</legend>
        <TextField label="Source" type="url" required placeholder="https://" maxLength={500} {...field("sourceUrl")} hint="The page where you saw the event." />
        <div className="grid gap-5 sm:grid-cols-2">
          <SelectField label="How sure we are" {...field("verification")}>
            {VERIFICATION.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
          <TextField label="Checked on" type="date" {...field("checkedOn")} hint="Leave empty while it needs verification." />
        </div>
        <TextField label="Web address" maxLength={170} {...field("slug")} hint={event ? "Changing it breaks links people already have." : "Optional. It is made from the title."} />
      </fieldset>

      <div className="space-y-4">
        <Problem error={save.error} />
        {save.isSuccess && <Notice tone="success">Saved.</Notice>}
        <Button type="submit" disabled={save.isPending}>{save.isPending ? "Saving..." : event ? "Save changes" : "Save as a draft"}</Button>
      </div>
    </form>
  );
}

/** What can be done next in each state, the same rules as in the backend (AdminEventService). */
const NEXT: Record<AdminEventStatus, { action: EventAction; label: string }[]> = {
  DRAFT: [{ action: "publish", label: "Publish" }, { action: "archive", label: "Archive" }],
  PUBLISHED: [{ action: "postpone", label: "Mark as postponed" }, { action: "cancel", label: "Mark as cancelled" }, { action: "archive", label: "Archive" }],
  POSTPONED: [{ action: "publish", label: "It is on again" }, { action: "cancel", label: "Mark as cancelled" }, { action: "archive", label: "Archive" }],
  CANCELLED: [{ action: "archive", label: "Archive" }],
  ARCHIVED: [{ action: "restore", label: "Bring back as a draft" }],
};

function EventActions({ event }: { event: AdminEvent }) {
  const act = useChange((action: EventAction) => changeEvent(event.id, action));
  const visible = event.status !== "DRAFT" && event.status !== "ARCHIVED";
  return (
    <div className="space-y-3 border-y border-line py-5">
      <div className="flex flex-wrap items-center gap-3">
        <Status status={event.status} />
        {visible && <ButtonLink to={`/events/${event.event.slug}`}>See the page</ButtonLink>}
        {NEXT[event.status].map(({ action, label }) => (
          <Button key={action} variant={action === "publish" ? "dark" : "light"} disabled={act.isPending} onClick={() => act.mutate(action)}>{label}</Button>
        ))}
      </div>
      <Problem error={act.error} />
    </div>
  );
}

export function EventEditPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const eventId = id === undefined ? null : Number(id);
  const suggestionId = Number(params.get("suggestion")) || null;
  const event = useQuery({ queryKey: adminKey("event", eventId), queryFn: () => getEvent(eventId!), enabled: eventId !== null });
  const suggestion = useQuery({ queryKey: adminKey("suggestion", suggestionId), queryFn: () => getSubmission(suggestionId!), enabled: suggestionId !== null });
  const categories = useQuery({ queryKey: ["categories", "all"], queryFn: () => listCategories() });
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas });
  const failed = [event, categories, areas].find((query) => query.isError);
  const ready = categories.data && areas.data && (eventId === null || event.data) && (suggestionId === null || !suggestion.isPending);

  return (
    <>
      <p className="text-sm"><Link to="/admin/events" className="text-link hover:underline">All events</Link></p>
      <AdminTitle title={eventId === null ? "Add an event" : (event.data?.event.title ?? "Event")} />
      {failed && <Notice tone="error">{toProblem(failed.error).message}</Notice>}
      {!failed && !ready && <Spinner />}
      {!failed && ready && (
        <>
          {suggestion.data && <SuggestionBox suggestion={suggestion.data} />}
          {event.data && <EventActions event={event.data} />}
          <EventForm key={event.data?.id ?? "new"} event={event.data} suggestion={suggestion.data} categories={categories.data!} areas={areas.data!} />
        </>
      )}
    </>
  );
}
