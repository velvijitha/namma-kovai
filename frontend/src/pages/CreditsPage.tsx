import { PageTitle } from "../components/ui";
import { allExamplePictures } from "../content/pictures";

/** Where each licence's full text lives. */
const LICENCES: Record<string, string> = {
  CC0: "https://creativecommons.org/publicdomain/zero/1.0/",
  "CC BY 2.0": "https://creativecommons.org/licenses/by/2.0/",
  "CC BY 2.5": "https://creativecommons.org/licenses/by/2.5/",
  "CC BY 3.0": "https://creativecommons.org/licenses/by/3.0/",
  "CC BY 4.0": "https://creativecommons.org/licenses/by/4.0/",
  "CC BY-SA 2.0": "https://creativecommons.org/licenses/by-sa/2.0/",
  "CC BY-SA 3.0": "https://creativecommons.org/licenses/by-sa/3.0/",
  "CC BY-SA 4.0": "https://creativecommons.org/licenses/by-sa/4.0/",
};

/**
 * "Photo credits": everyone whose photo appears on the site as an example or a background.
 * Photos of a particular place are credited under the photo on that place's page.
 */
export function CreditsPage() {
  const pictures = allExamplePictures().sort((a, b) => a.alt.localeCompare(b.alt));
  return (
    <div className="page-width space-y-8 py-8 sm:py-12">
      <title>Photo credits – namma kovai</title>
      <PageTitle title="Photo credits"
        subtitle="Thank you to everyone who shares their photos on Wikimedia Commons. These are the example and background photos on this site; a photo of a particular place is credited under it on that place's page." />
      <p className="max-w-2xl text-[15px] text-muted">
        All {pictures.length} photos were resized and saved as WebP for the web, and some are cropped on screen. Nothing else
        was changed. Each line links to the original photo and to its licence.
      </p>
      <ul className="grid gap-x-10 border-t border-line text-sm sm:grid-cols-2 lg:grid-cols-3">
        {pictures.map((picture) => (
          <li key={picture.id} className="flex gap-3 border-b border-line py-3">
            <img src={picture.src} alt="" loading="lazy" className="size-14 shrink-0 rounded-sm object-cover" />
            <span className="min-w-0">
              <a href={picture.source ?? undefined} target="_blank" rel="noreferrer" className="block font-medium hover:underline">{picture.alt}</a>
              <span className="block text-muted">
                {picture.credit} ·{" "}
                {LICENCES[picture.licence]
                  ? <a href={LICENCES[picture.licence]} target="_blank" rel="noreferrer" className="underline underline-offset-2">{picture.licence}</a>
                  : picture.licence}
              </span>
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
