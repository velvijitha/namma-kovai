import { useMutation, useQuery } from "@tanstack/react-query";
import { useState, type FormEvent } from "react";
import { Link, useLocation, useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import { getEvent, getPlace, listAreas, listCategories, sendSuggestion, type SuggestionInput } from "../api/endpoints";
import type { CategoryCount, Section } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { Button, ButtonLink, Chip, Notice, PageTitle, SelectField, Spinner, TextArea, TextField } from "../components/ui";
import { SECTIONS } from "../content/sections";

type Mode = "place" | "event" | "listing" | "new-event";

/** What the address asks for: ?place=slug, ?event=slug, ?add=event or ?add=listing&section=FOOD. */
function useMode(): { mode: Mode; slug?: string; section?: Section } {
  const [params] = useSearchParams();
  const place = params.get("place");
  const event = params.get("event");
  if (place) {
    return { mode: "place", slug: place };
  }
  if (event) {
    return { mode: "event", slug: event };
  }
  const section = SECTIONS.find((info) => info.section === params.get("section"))?.section;
  return { mode: params.get("add") === "event" ? "new-event" : "listing", section };
}

/** The listing or event a correction is about, so the visitor sees they are on the right one. */
function Target({ mode, slug }: { mode: "place" | "event"; slug: string }) {
  const target = useQuery({
    queryKey: [mode, slug],
    queryFn: async () => (mode === "place" ? (await getPlace(slug)).name : (await getEvent(slug)).title),
  });
  if (target.isPending) {
    return <Spinner />;
  }
  if (target.isError) {
    return <Notice tone="error">We could not find this {mode === "place" ? "listing" : "event"}. It may have been removed.</Notice>;
  }
  return (
    <p className="rounded-md border border-line bg-surface px-4 py-3 text-sm">
      Correcting: <Link to={mode === "place" ? `/p/${slug}` : `/events/${slug}`} className="font-semibold text-link hover:underline">{target.data}</Link>
    </p>
  );
}

function CategoryOptions({ categories, events }: { categories: CategoryCount[]; events: boolean }) {
  const wanted = categories.filter((category) => (category.kind === "EVENT") === events);
  const sections = [...new Set(wanted.map((category) => category.section))];
  return (
    <>
      <option value="">Choose one</option>
      {sections.map((section) => (
        <optgroup key={section} label={SECTIONS.find((info) => info.section === section)?.title ?? "Events"}>
          {wanted.filter((category) => category.section === section).map((category) => (
            <option key={category.id} value={category.id}>{category.name}</option>
          ))}
        </optgroup>
      ))}
    </>
  );
}

function SuggestForm({ mode, slug, section }: { mode: Mode; slug?: string; section?: Section }) {
  const isNew = mode === "listing" || mode === "new-event";
  const categories = useQuery({ queryKey: ["categories", "all"], queryFn: () => listCategories(), enabled: isNew });
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas, enabled: isNew });
  const [form, setForm] = useState({ name: "", categoryId: "", area: "", message: "", evidenceUrl: "" });
  const send = useMutation({
    mutationFn: () => {
      const input: SuggestionInput = {
        type: mode === "place" ? "PLACE_CORRECTION" : mode === "event" ? "EVENT_CORRECTION" : mode === "new-event" ? "NEW_EVENT" : "NEW_LISTING",
        message: form.message,
        evidenceUrl: form.evidenceUrl.trim(),
      };
      if (mode === "place") {
        input.placeSlug = slug;
      } else if (mode === "event") {
        input.eventSlug = slug;
      } else {
        input.name = form.name;
        input.categoryId = form.categoryId ? Number(form.categoryId) : undefined;
        input.area = form.area || undefined;
      }
      return sendSuggestion(input);
    },
    onSuccess: () => setForm({ name: "", categoryId: "", area: "", message: "", evidenceUrl: "" }),
  });
  const problem = send.isError ? toProblem(send.error) : null;
  const errors = problem?.fields ?? {};
  const change = (field: keyof typeof form) =>
    (event: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => setForm({ ...form, [field]: event.target.value });

  // Categories of the section the visitor came from come first.
  const sorted = [...(categories.data ?? [])].sort((a, b) => Number(b.section === section) - Number(a.section === section));

  const submit = (event: FormEvent) => {
    event.preventDefault();
    send.mutate();
  };

  if (send.isSuccess) {
    return (
      <div className="space-y-4">
        <Notice tone="success">
          Thank you! An editor will check your suggestion against the link you gave. You can follow it under{" "}
          <Link to="/account#suggestions" className="font-semibold underline underline-offset-4">My suggestions</Link>.
        </Notice>
        <Button variant="light" onClick={() => send.reset()}>Suggest something else</Button>
      </div>
    );
  }

  return (
    <form onSubmit={submit} className="space-y-5" noValidate>
      {slug && (mode === "place" || mode === "event") && <Target mode={mode} slug={slug} />}
      {isNew && (
        <>
          <TextField label={mode === "new-event" ? "Event name" : "Name of the place"} name="name" required maxLength={150}
            value={form.name} onChange={change("name")} error={errors.name} />
          <SelectField label="Kind" name="categoryId" required value={form.categoryId} onChange={change("categoryId")} error={errors.categoryId}>
            <CategoryOptions categories={sorted} events={mode === "new-event"} />
          </SelectField>
          <SelectField label="Area" name="area" value={form.area} onChange={change("area")} error={errors.area}
            hint="Leave it empty if the area is not in the list.">
            <option value="">Not sure / not in the list</option>
            {areas.data?.map((area) => <option key={area.id} value={area.name}>{area.name}</option>)}
          </SelectField>
        </>
      )}
      <TextArea label={isNew ? "Tell us about it" : "What is wrong or missing?"} errorName="Your message" name="message" required rows={5} maxLength={1000}
        value={form.message} onChange={change("message")} error={errors.message}
        placeholder={isNew ? "What is it, and where exactly is it?" : "For example: it has moved to Avinashi Road, or it closed in 2026."}
        hint={`${form.message.length} / 1000. At least 10 characters.`} />
      <TextField label="Link we can check" errorName="The link" name="evidenceUrl" type="url" required maxLength={500} inputMode="url"
        value={form.evidenceUrl} onChange={change("evidenceUrl")} error={errors.evidenceUrl}
        placeholder="https://" hint="The official website, an organiser page or a Google Maps link. We check every suggestion against it." />
      {problem && Object.keys(errors).length === 0 && <Notice tone="error">{problem.message}</Notice>}
      <Button type="submit" disabled={send.isPending}>{send.isPending ? "Sending..." : "Send suggestion"}</Button>
    </form>
  );
}

/** "Suggest an Edit / Add a Listing". Needs a login, so every suggestion has someone we can reply to. */
export function SuggestPage() {
  const { user, checking } = useAuth();
  const location = useLocation();
  const [, setParams] = useSearchParams();
  const { mode, slug, section } = useMode();
  const correction = mode === "place" || mode === "event";

  return (
    <div className="mx-auto w-full max-w-3xl space-y-8 px-4 py-8 sm:px-6 sm:py-12">
      <title>Suggest an edit or a new listing – namma kovai</title>
      <PageTitle title={correction ? "Suggest an edit" : "Add a listing"}
        subtitle="Help keep namma kovai right. Editors check every suggestion before anything changes on the site." />
      {!correction && (
        <div className="flex flex-wrap gap-2" role="group" aria-label="What do you want to add?">
          <Chip active={mode === "listing"} onClick={() => setParams(section ? { add: "listing", section } : { add: "listing" }, { replace: true })}>A place or business</Chip>
          <Chip active={mode === "new-event"} onClick={() => setParams({ add: "event" }, { replace: true })}>An event</Chip>
        </div>
      )}
      {!correction && (
        <p className="text-sm text-muted">
          To correct something already listed, open its page and press "Suggest an edit".
        </p>
      )}
      {checking && <Spinner />}
      {!checking && !user && (
        <div className="space-y-4 rounded-md border border-line bg-surface p-6">
          <p>Please log in first, so an editor can let you know what happened to your suggestion.</p>
          <ButtonLink to={`/login?next=${encodeURIComponent(location.pathname + location.search)}`} variant="dark">Log in</ButtonLink>
        </div>
      )}
      {!checking && user && (
        <div className="rounded-md border border-line bg-surface p-6">
          <SuggestForm key={`${mode}-${slug ?? ""}`} mode={mode} slug={slug} section={section} />
        </div>
      )}
    </div>
  );
}
