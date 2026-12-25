import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Bookmark } from "lucide-react";
import type { MouseEvent } from "react";
import { useLocation, useNavigate } from "react-router";
import { addFavourite, listFavouriteIds, removeFavourite } from "../api/endpoints";
import { useAuth } from "../auth/AuthContext";

const SAVED_IDS = ["me", "favourites", "ids"];
const SAVING = ["save-place"];

/** Is this place saved, and a function to change that. One list of IDs serves every button on the page. */
function useSaved(placeId: number) {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const ids = useQuery({ queryKey: SAVED_IDS, queryFn: listFavouriteIds, enabled: !!user });
  const change = useMutation({
    mutationKey: SAVING,
    mutationFn: (save: boolean) => (save ? addFavourite(placeId) : removeFavourite(placeId)),
    // Fill the bookmark at once; the answer of the server follows a moment later.
    onMutate: async (save) => {
      await queryClient.cancelQueries({ queryKey: SAVED_IDS });
      queryClient.setQueryData<number[]>(SAVED_IDS, (old) => old && (save ? [...old, placeId] : old.filter((id) => id !== placeId)));
    },
    // Ask the server for the truth, also after an error. While another place is still being saved
    // its answer would be too early, so only the last one asks.
    onSettled: () => {
      if (queryClient.isMutating({ mutationKey: SAVING }) === 1) {
        void queryClient.invalidateQueries({ queryKey: ["me", "picks"], refetchType: "none" });
        return queryClient.invalidateQueries({ queryKey: ["me", "favourites"] });
      }
    },
  });
  return { user, saved: !!user && !!ids.data?.includes(placeId), change };
}

/**
 * The bookmark: a round button on the photo of a card, or a button with a word on the place page.
 * A visitor who is not logged in is taken to the login page and comes back afterwards.
 */
export function SaveButton({ place, round, className = "" }: {
  place: { id: number; name: string };
  round?: boolean;
  className?: string;
}) {
  const { user, saved, change } = useSaved(place.id);
  const navigate = useNavigate();
  const location = useLocation();

  const press = (event: MouseEvent) => {
    event.stopPropagation();
    if (!user) {
      navigate(`/login?next=${encodeURIComponent(location.pathname + location.search)}`);
    } else if (!change.isPending) {
      change.mutate(!saved);
    }
  };

  const icon = <Bookmark aria-hidden className={`size-[18px] ${saved ? "fill-current" : ""}`} />;
  const failed = change.isError ? "Could not save. Try again" : null;
  return (
    <button
      type="button"
      // The word on the big button already changes from Save to Saved.
      aria-pressed={round ? saved : undefined}
      aria-label={round ? `Save ${place.name}` : undefined}
      title={failed ?? (saved ? "Saved. Press to remove" : "Save for later")}
      onClick={press}
      className={`${round
        ? `grid size-10 place-items-center rounded-full ${saved ? "bg-lime text-page" : "bg-page/75 text-ink hover:bg-page"}`
        : `inline-flex items-center gap-2 rounded-full border px-4 py-2 text-sm font-semibold ${saved ? "border-lime bg-lime text-page" : "border-line text-ink hover:border-lime"}`} transition-colors ${className}`}
    >
      {icon}
      {!round && (failed ?? (saved ? "Saved" : "Save"))}
      {round && failed && <span role="alert" className="sr-only">{failed}</span>}
    </button>
  );
}
