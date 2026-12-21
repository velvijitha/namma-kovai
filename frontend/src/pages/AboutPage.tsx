import { Link } from "react-router";
import { Photo, PhotoCredit } from "../components/Photo";
import { SectionGuide } from "../components/SectionGuide";
import { PageTitle } from "../components/ui";
import { CITY_THEMES, FOOD_CULTURE, OVERVIEW, RESEARCH } from "../content/guide";
import { examplePicture } from "../content/pictures";
import { SECTIONS } from "../content/sections";
import { verificationLabel } from "../lib/format";

const TOWN_HALL = examplePicture("area-town-hall");
const MEALS = examplePicture("meals-3");

/** "About Coimbatore": the city in a few lines, its food, ideas for a day out, and how we check listings. */
export function AboutPage() {
  return (
    <div className="page-width space-y-16 py-8 sm:py-12">
      <title>About Coimbatore – namma kovai</title>
      <div className="grid gap-8 lg:grid-cols-[1.1fr_1fr] lg:items-end">
        <PageTitle title="About Coimbatore" subtitle={OVERVIEW} />
        {TOWN_HALL && (
          <figure>
            <Photo picture={TOWN_HALL} label={false} className="aspect-[4/3] rounded-2xl" />
            <figcaption className="mt-2 text-xs text-muted">{TOWN_HALL.alt}. <PhotoCredit picture={{ ...TOWN_HALL, example: false }} /></figcaption>
          </figure>
        )}
      </div>

      <section aria-labelledby="themes">
        <h2 id="themes" className="mb-4 font-board text-[34px] leading-none">The city at a glance</h2>
        <dl className="grid gap-x-10 border-t border-line sm:grid-cols-2">
          {CITY_THEMES.map((theme) => (
            <div key={theme.title} className="border-b border-line py-4">
              <dt className="font-semibold">{theme.title}</dt>
              <dd className="mt-1 text-[15px] leading-relaxed text-muted">{theme.text}</dd>
            </div>
          ))}
        </dl>
      </section>

      <section id="food" aria-labelledby="food-title" className="grid scroll-mt-28 gap-8 lg:grid-cols-[1fr_1.4fr]">
        <div>
          <h2 id="food-title" className="font-board text-[34px] leading-none">Kongu food, and what to eat</h2>
          {MEALS && (
            <figure className="mt-5">
              <Photo picture={MEALS} label={false} className="aspect-[4/3] rounded-2xl" />
              <figcaption className="mt-2 text-xs text-muted">{MEALS.alt}. <PhotoCredit picture={{ ...MEALS, example: false }} /></figcaption>
            </figure>
          )}
        </div>
        <div>
          <ol className="space-y-4">
            {FOOD_CULTURE.map((line, index) => (
              <li key={line} className="flex gap-4 text-[15px] leading-relaxed">
                <span aria-hidden className="w-6 shrink-0 pt-0.5 font-board text-xl leading-none text-kovai">{index + 1}</span>
                <span>{line}</span>
              </li>
            ))}
          </ol>
          <p className="mt-6">
            <Link to="/food" className="font-semibold underline decoration-kovai decoration-2 underline-offset-4">Find places to eat</Link>
            <span className="text-muted"> · </span>
            <Link to="/food?veg=VEG_AND_NON_VEG" className="font-semibold underline decoration-line decoration-2 underline-offset-4 hover:decoration-kovai">Non-veg</Link>
            <span className="text-muted"> · </span>
            <Link to="/food?veg=PURE_VEG" className="font-semibold underline decoration-line decoration-2 underline-offset-4 hover:decoration-kovai">Pure veg</Link>
          </p>
        </div>
      </section>

      <SectionGuide section="VISIT" />

      <div className="grid gap-10 lg:grid-cols-2">
        <section aria-labelledby="checks" className="space-y-3 border-t border-line pt-4 text-[15px] text-muted">
          <h2 id="checks" className="font-board text-2xl text-ink">How we check listings</h2>
          <p>Every listing says how sure we are:</p>
          <dl className="space-y-2">
            {(["VERIFIED", "PLATFORM_CONFIRMED", "NEEDS_VERIFICATION"] as const).map((state) => (
              <div key={state}>
                <dt className="font-semibold text-ink">{verificationLabel(state).text}</dt>
                <dd>{verificationLabel(state).explanation}</dd>
              </div>
            ))}
          </dl>
          <p>
            A place we know has closed says "Temporarily closed" or "Permanently closed". We only say that when a reliable
            source does, never because a map search found nothing.
          </p>
        </section>
        <section aria-labelledby="sources" className="space-y-3 border-t border-line pt-4 text-[15px] text-muted">
          <h2 id="sources" className="font-board text-2xl text-ink">Where the listings and photos come from</h2>
          <p>
            Most listings start from the {RESEARCH}, which collected names from official sites, booking and delivery
            platforms, and local guides. Hundreds more come from OpenStreetMap, the map that volunteers draw (© OpenStreetMap
            contributors). Map pins were added only after checking them by hand.
          </p>
          <p>
            Photos come from Wikimedia Commons under free licences. When we have no photo of a place, it shows an example
            photo of the same kind of place and says so. <Link to="/credits" className="font-semibold text-ink underline underline-offset-4">Photo credits</Link>
          </p>
          <p>
            Spotted a mistake or a missing place? <Link to="/suggest" className="font-semibold text-ink underline underline-offset-4">Suggest an edit</Link>.
          </p>
        </section>
      </div>

      <nav aria-labelledby="explore" className="border-t border-line pt-4">
        <h2 id="explore" className="mb-3 font-board text-2xl">Everything on the site</h2>
        <ul className="columns-2 gap-8 sm:columns-3 lg:columns-4">
          {SECTIONS.map(({ path, title }) => (
            <li key={path}>
              <Link to={path} className="block py-1.5 text-[15px] hover:text-link hover:underline">{title}</Link>
            </li>
          ))}
        </ul>
      </nav>
    </div>
  );
}
