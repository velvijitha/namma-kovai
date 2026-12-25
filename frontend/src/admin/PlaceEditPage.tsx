import { useQuery } from "@tanstack/react-query";
import { useState, type ChangeEvent, type FormEvent } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import { listAreas, listCategories, listCuisines } from "../api/endpoints";
import type { Area, CategoryCount, Closure, Cuisine, PlaceType, Scope, Verification, VegType } from "../api/types";
import { Button, ButtonLink, Chip, Notice, SelectField, Spinner, TextArea, TextField } from "../components/ui";
import { SECTIONS } from "../content/sections";
import { mapUrl } from "../lib/format";
import { changePlace, getPlace, getSubmission, savePlace, type AdminPlace, type AdminSubmission } from "./api";
import { HoursForm } from "./HoursForm";
import { adminKey, AdminTitle, orNull, Problem, safeVersion, Status, useChange, VERIFICATION } from "./parts";
import { PhotoManager } from "./PhotoManager";

/** Form fields hold text. An empty text means "not known" and is sent as null, never as a guess. */
interface Form {
  slug: string; categoryId: string; name: string; shortDescription: string; description: string; address: string; area: string;
  areaId: string; latitude: string; longitude: string; scope: Scope; phone: string; websiteUrl: string; source: string;
  verification: Verification; verifiedOn: string; closure: Closure | "";
  hiddenGem: boolean; entryFeeNote: string; priceLevel: string; vegType: VegType | ""; cuisineIds: number[];
}

const text = (value: string | number | null | undefined) => (value === null || value === undefined ? "" : String(value));

function fromPlace(place: AdminPlace): Form {
  const { details, destination, restaurant } = place;
  return {
    slug: place.slug, categoryId: String(details.categoryId), name: details.name, shortDescription: details.shortDescription,
    description: text(details.description), address: text(details.address), area: text(details.area), areaId: text(details.areaId),
    latitude: text(details.latitude), longitude: text(details.longitude), scope: details.scope, phone: text(details.phone),
    websiteUrl: text(details.websiteUrl), source: text(details.source), verification: details.verification,
    verifiedOn: text(details.verifiedOn), closure: details.closure ?? "",
    hiddenGem: destination?.hiddenGem ?? false, entryFeeNote: text(destination?.entryFeeNote),
    priceLevel: text(restaurant?.priceLevel), vegType: restaurant?.vegType ?? "", cuisineIds: restaurant?.cuisines.map((cuisine) => cuisine.id) ?? [],
  };
}

/** A new place starts empty, or with what a visitor suggested. Their message stays a message: the editor writes the text. */
function fromSuggestion(suggestion: AdminSubmission | undefined, areas: Area[]): Form {
  const details = suggestion?.details;
  return {
    slug: "", categoryId: text(details?.categoryId), name: text(details?.name), shortDescription: "", description: "", address: "",
    area: text(details?.area), areaId: text(areas.find((area) => area.name === details?.area)?.id), latitude: "", longitude: "",
    scope: "CITY", phone: "", websiteUrl: "", source: text(details?.evidenceUrl), verification: "NEEDS_VERIFICATION", verifiedOn: "", closure: "",
    hiddenGem: false, entryFeeNote: "", priceLevel: "", vegType: "", cuisineIds: [],
  };
}

/** The part of a place this form edits. */
const content = (place: AdminPlace) => [place.slug, place.details, place.destination, place.restaurant];

const asNumber = (value: string) => (value.trim() === "" ? null : Number(value));

function toInput(form: Form, type: PlaceType, version: number | null) {
  return {
    slug: orNull(form.slug),
    version,
    details: {
      categoryId: asNumber(form.categoryId), name: orNull(form.name), shortDescription: orNull(form.shortDescription),
      description: orNull(form.description), address: orNull(form.address), area: orNull(form.area), areaId: asNumber(form.areaId),
      latitude: asNumber(form.latitude), longitude: asNumber(form.longitude), scope: form.scope, phone: orNull(form.phone),
      websiteUrl: orNull(form.websiteUrl), source: orNull(form.source), verification: form.verification,
      verifiedOn: orNull(form.verifiedOn), closure: form.closure || null,
    },
    ...(type === "DESTINATION" && { hiddenGem: form.hiddenGem, entryFeeNote: orNull(form.entryFeeNote) }),
    ...(type === "RESTAURANT" && { priceLevel: asNumber(form.priceLevel), vegType: form.vegType || null, cuisineIds: form.cuisineIds }),
  };
}

function PlaceForm({ place, suggestion, categories, areas, cuisines }: {
  place?: AdminPlace; suggestion?: AdminSubmission; categories: CategoryCount[]; areas: Area[]; cuisines: Cuisine[];
}) {
  const navigate = useNavigate();
  const [form, setForm] = useState<Form>(() => (place ? fromPlace(place) : fromSuggestion(suggestion, areas)));
  const [opened, setOpened] = useState(place);
  const category = categories.find(({ id }) => String(id) === form.categoryId);
  // A saved place keeps its kind: a hotel cannot become a restaurant, so only fitting categories are offered.
  const type: PlaceType = place?.type ?? ((category?.kind as PlaceType | undefined) ?? "LISTING");
  const offered = categories.filter(({ kind }) => (place ? kind === place.type : kind !== "EVENT"));
  const save = useChange(() => savePlace(type, place?.id ?? null, toInput(form, type, place && opened ? safeVersion(opened, place, content) : null)), (saved) => {
    if (place) {
      setOpened(saved);
      setForm(fromPlace(saved));
    } else {
      navigate(`/admin/places/${saved.id}${suggestion ? `?suggestion=${suggestion.id}` : ""}`, { replace: true });
    }
  });
  const errors = save.isError ? toProblem(save.error).fields : {};
  const field = (name: Exclude<keyof Form, "hiddenGem" | "cuisineIds">, errorKey = `details.${name}`) => ({
    name,
    value: form[name],
    error: errors[errorKey],
    onChange: (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
      const { value } = event.target;
      if (save.isSuccess) {
        save.reset();
      }
      setForm((old) => ({ ...old, [name]: value }));
    },
  });
  const submit = (event: FormEvent) => {
    event.preventDefault();
    save.mutate(undefined);
  };
  const pin = form.latitude && form.longitude ? mapUrl(Number(form.latitude), Number(form.longitude)) : null;

  return (
    <form onSubmit={submit} noValidate className="space-y-10">
      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">What it is</legend>
        <TextField label="Name" required maxLength={120} {...field("name")} />
        <SelectField label="Category" required {...field("categoryId")}
          hint={place ? undefined : "Food places and sights get a few fields of their own, so choose this first."}>
          <option value="">Choose one</option>
          {SECTIONS.map((info) => {
            const inSection = offered.filter(({ section }) => section === info.section);
            return inSection.length > 0 && (
              <optgroup key={info.section} label={info.title}>
                {inSection.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
              </optgroup>
            );
          })}
        </SelectField>
        <TextArea label="Short description" required rows={2} maxLength={200} {...field("shortDescription")}
          hint={`${form.shortDescription.length} / 200. The line on the card, at least 10 characters.`} />
        <TextArea label="Longer text" rows={7} maxLength={5000} {...field("description")} hint="Optional. Only facts you have checked, in your own words." />
      </fieldset>

      {type === "RESTAURANT" && (
        <fieldset className="space-y-5">
          <legend className="mb-4 font-board text-2xl">Food</legend>
          <div className="grid gap-5 sm:grid-cols-2">
            <SelectField label="Kitchen" {...field("vegType", "vegType")}>
              <option value="">Not known</option>
              <option value="PURE_VEG">Pure veg</option>
              <option value="VEG_AND_NON_VEG">Veg and non-veg</option>
            </SelectField>
            <SelectField label="Price" {...field("priceLevel", "priceLevel")}>
              <option value="">Not known</option>
              <option value="1">₹ Budget</option>
              <option value="2">₹₹ Moderate</option>
              <option value="3">₹₹₹ Pricey</option>
              <option value="4">₹₹₹₹ Expensive</option>
            </SelectField>
          </div>
          <div role="group" aria-label="Cuisines">
            <p className="mb-2 text-sm font-semibold">Cuisines</p>
            <div className="flex flex-wrap gap-2">
              {cuisines.map(({ id, name }) => (
                <Chip key={id} active={form.cuisineIds.includes(id)} onClick={() => setForm((old) => ({
                  ...old, cuisineIds: old.cuisineIds.includes(id) ? old.cuisineIds.filter((other) => other !== id) : [...old.cuisineIds, id],
                }))}>{name}</Chip>
              ))}
            </div>
            {errors.cuisineIds && <p className="mt-1.5 text-sm text-danger">Cuisines {errors.cuisineIds}</p>}
          </div>
        </fieldset>
      )}

      {type === "DESTINATION" && (
        <fieldset className="space-y-5">
          <legend className="mb-4 font-board text-2xl">For visitors</legend>
          <label className="flex items-center gap-3">
            <input type="checkbox" className="size-5 accent-link" checked={form.hiddenGem}
              onChange={(event) => { const { checked } = event.target; setForm((old) => ({ ...old, hiddenGem: checked })); }} />
            A hidden gem: worth a visit, and few people know it
          </label>
          <TextField label="Entry fee" maxLength={200} {...field("entryFeeNote", "entryFeeNote")} hint="Optional, and only from an official source." />
        </fieldset>
      )}

      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">Where it is</legend>
        <div className="grid gap-5 sm:grid-cols-2">
          <SelectField label="Area page" {...field("areaId")} hint="The place is listed on this area's page.">
            <option value="">None</option>
            {areas.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
          </SelectField>
          <TextField label="Area on the card" maxLength={80} {...field("area")} hint="For example: R.S. Puram and other branches" />
        </div>
        <TextField label="Address" maxLength={300} {...field("address")} />
        <div className="grid gap-5 sm:grid-cols-3">
          <TextField label="Latitude" type="number" step="any" {...field("latitude")} hint="About 11" />
          <TextField label="Longitude" type="number" step="any" {...field("longitude")} hint="About 77" />
          <SelectField label="City or trip" {...field("scope")}>
            <option value="CITY">In Coimbatore</option>
            <option value="DISTRICT">District trip</option>
          </SelectField>
        </div>
        {pin && <p className="text-sm"><a href={pin} target="_blank" rel="noreferrer" className="text-link hover:underline">See this pin on the map</a></p>}
      </fieldset>

      <fieldset className="space-y-5">
        <legend className="mb-4 font-board text-2xl">Contact and proof</legend>
        <TextField label="Official website" type="url" maxLength={500} placeholder="https://" {...field("websiteUrl")} />
        <TextField label="Phone" type="tel" maxLength={20} {...field("phone")} hint="Only from the official website, and only if you are sure." />
        <TextField label="Source" maxLength={500} {...field("source")} hint="A web address, or: Checked in person. Needed before publishing." />
        <div className="grid gap-5 sm:grid-cols-3">
          <SelectField label="How sure we are" {...field("verification")}>
            {VERIFICATION.map(({ value, label }) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
          <TextField label="Checked on" type="date" {...field("verifiedOn")} hint="Leave empty while it needs verification." />
          <SelectField label="Closed?" {...field("closure")}>
            <option value="">Not that we know</option>
            <option value="TEMPORARILY_CLOSED">Temporarily</option>
            <option value="PERMANENTLY_CLOSED">Permanently</option>
          </SelectField>
        </div>
        <TextField label="Web address" maxLength={140} {...field("slug", "slug")}
          hint={place ? "Changing it breaks links people already have." : "Optional. It is made from the name."} />
      </fieldset>

      <div className="space-y-4">
        <Problem error={save.error} />
        {save.isSuccess && <Notice tone="success">Saved.</Notice>}
        <Button type="submit" disabled={save.isPending}>{save.isPending ? "Saving..." : place ? "Save changes" : "Save as a draft"}</Button>
      </div>
    </form>
  );
}

/** Publish, archive or bring back. Nothing here deletes: an archived place can always return. */
function PlaceActions({ place }: { place: AdminPlace }) {
  const act = useChange((action: "publish" | "archive" | "restore") => changePlace(place.id, action));
  return (
    <div className="space-y-3 border-y border-line py-5">
      <div className="flex flex-wrap items-center gap-3">
        <Status status={place.status} />
        {place.status === "DRAFT" && <Button disabled={act.isPending} onClick={() => act.mutate("publish")}>Publish</Button>}
        {place.status === "ACTIVE" && <ButtonLink to={`/p/${place.slug}`}>See the page</ButtonLink>}
        {place.status !== "ARCHIVED" && <Button variant="light" disabled={act.isPending} onClick={() => act.mutate("archive")}>Archive</Button>}
        {place.status === "ARCHIVED" && <Button variant="light" disabled={act.isPending} onClick={() => act.mutate("restore")}>Bring back as a draft</Button>}
        <span className="text-sm text-muted">
          {place.status === "DRAFT" ? "Visitors cannot see it yet." : place.status === "ACTIVE" ? "Archiving hides it from visitors. You can bring it back." : "Hidden from visitors."}
        </span>
      </div>
      {act.isError && <Notice tone="error">{toProblem(act.error).fields["details.source"] ? "Add a source below and save it before publishing." : toProblem(act.error).message}</Notice>}
    </div>
  );
}

/** What the visitor wrote stays in view while the editor works on it. */
export function SuggestionBox({ suggestion }: { suggestion: AdminSubmission }) {
  return (
    <aside className="space-y-2 border-l-[3px] border-lime bg-surface px-5 py-4 text-sm">
      <p className="font-semibold">A visitor suggested this</p>
      <p className="whitespace-pre-line break-words">{suggestion.details.message}</p>
      <p className="text-muted">When it is published, <Link to="/admin/suggestions" className="text-link underline underline-offset-4">answer the suggestion</Link>.</p>
    </aside>
  );
}

export function PlaceEditPage() {
  const { id } = useParams();
  const [params] = useSearchParams();
  const placeId = id === undefined ? null : Number(id);
  const suggestionId = Number(params.get("suggestion")) || null;
  const place = useQuery({ queryKey: adminKey("place", placeId), queryFn: () => getPlace(placeId!), enabled: placeId !== null });
  const suggestion = useQuery({ queryKey: adminKey("suggestion", suggestionId), queryFn: () => getSubmission(suggestionId!), enabled: suggestionId !== null });
  const categories = useQuery({ queryKey: ["categories", "all"], queryFn: () => listCategories() });
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas });
  const cuisines = useQuery({ queryKey: ["cuisines"], queryFn: listCuisines });
  const failed = [place, categories, areas, cuisines].find((query) => query.isError);
  const ready = categories.data && areas.data && cuisines.data && (placeId === null || place.data) && (suggestionId === null || !suggestion.isPending);

  return (
    <>
      <p className="text-sm"><Link to="/admin/places" className="text-link hover:underline">All places</Link></p>
      <AdminTitle title={placeId === null ? "Add a place" : (place.data?.details.name ?? "Place")} />
      {failed && <Notice tone="error">{toProblem(failed.error).message}</Notice>}
      {!failed && !ready && <Spinner />}
      {!failed && ready && (
        <>
          {suggestion.data && <SuggestionBox suggestion={suggestion.data} />}
          {place.data && <PlaceActions place={place.data} />}
          <div className="max-w-3xl space-y-14">
            <PlaceForm key={place.data?.id ?? "new"} place={place.data} suggestion={suggestion.data}
              categories={categories.data!} areas={areas.data!} cuisines={cuisines.data!} />
            {place.data && <HoursForm key={`hours-${place.data.id}`} place={place.data} />}
            {place.data && <PhotoManager placeId={place.data.id} name={place.data.details.name} />}
          </div>
        </>
      )}
    </>
  );
}
