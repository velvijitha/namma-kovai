import { Photo } from "../components/Photo";
import { ButtonLink } from "../components/ui";
import { examplePicture } from "../content/pictures";

export function NotFoundPage() {
  return (
    <div className="page-width grid items-center gap-8 py-10 sm:py-16 md:grid-cols-[1fr_1.1fr]">
      <title>Not found – namma kovai</title>
      <div>
        <p lang="ta" className="font-board text-3xl text-kovai">வழி தவறிட்டீங்களா?</p>
        <h1 className="mt-1 font-board text-5xl leading-none">We could not find this page</h1>
        <p className="mt-4 max-w-md text-muted">It may have moved, or the listing is no longer shown. Every road here leads back to Gandhipuram eventually; this button is quicker.</p>
        <div className="mt-6 flex gap-3">
          <ButtonLink to="/" variant="dark">Back to the start</ButtonLink>
          <ButtonLink to="/areas">Explore areas</ButtonLink>
        </div>
      </div>
      <Photo picture={examplePicture("city-flyover")} label={false} className="aspect-[4/3] rounded-2xl" />
    </div>
  );
}
