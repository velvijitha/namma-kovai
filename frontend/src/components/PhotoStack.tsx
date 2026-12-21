import { examplePicture } from "../content/pictures";
import { Photo } from "./Photo";

/** How each photo in a stack leans and where it sits, so the stack looks pinned up by hand. */
const LEAN = [
  "z-10 -rotate-6 translate-y-2",
  "z-20 rotate-3 -translate-y-1",
  "z-10 -rotate-2 translate-y-3",
];

/**
 * Three example photos in an overlapping, slightly tilted stack, like prints on a notice board.
 * Our photos are 800 px wide, so they are shown small and sharp rather than stretched into a banner.
 */
export function PhotoStack({ ids, className = "" }: { ids: string[]; className?: string }) {
  const pictures = ids.map(examplePicture).filter((picture) => picture !== null).slice(0, 3);
  if (pictures.length === 0) {
    return null;
  }
  return (
    <div aria-hidden className={`flex items-center justify-center ${className}`}>
      {pictures.map((picture, index) => (
        <div key={picture.id}
          className={`${LEAN[index]} ${index > 0 ? "-ml-8 sm:-ml-10" : ""} w-[34%] max-w-52 shrink-0 rounded-xl bg-page p-1.5 shadow-[0_12px_30px_rgba(0,0,0,0.55)] transition-transform duration-300 hover:z-30 hover:rotate-0 motion-reduce:transition-none`}>
          <Photo picture={picture} label={false} eager className="aspect-[4/5] rounded-lg" />
        </div>
      ))}
    </div>
  );
}
