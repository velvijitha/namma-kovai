import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, Navigate } from "react-router";
import { clearRecentlyViewed, listFavourites, listRecentlyViewed } from "../api/endpoints";
import { useAuth } from "../auth/AuthContext";
import { PlaceGrid, PlaceGridSkeleton } from "../components/PlaceCard";
import { Button, Notice, PageTitle, SectionHeading, Spinner } from "../components/ui";

const FOUR = "sm:grid-cols-2 lg:grid-cols-4";

function Saved() {
  const saved = useInfiniteQuery({
    queryKey: ["me", "favourites", "list"],
    queryFn: ({ pageParam }) => listFavourites(pageParam),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
  });
  if (saved.isPending) {
    return <PlaceGridSkeleton count={4} columns={FOUR} />;
  }
  if (saved.isError) {
    return <Notice tone="error">Your saved places could not be loaded. Please try again.</Notice>;
  }
  const places = saved.data.pages.flatMap((page) => page.items);
  if (places.length === 0) {
    return (
      <Notice>
        Nothing saved yet. Press the bookmark on a place you like, for example under{" "}
        <Link to="/food" className="font-semibold text-link underline underline-offset-4">Food</Link> or{" "}
        <Link to="/visit" className="font-semibold text-link underline underline-offset-4">Visit</Link>.
      </Notice>
    );
  }
  return (
    <>
      <PlaceGrid places={places} columns={FOUR} />
      {saved.hasNextPage && (
        <div className="mt-10 flex justify-center">
          <Button variant="light" onClick={() => saved.fetchNextPage()} disabled={saved.isFetchingNextPage}>
            {saved.isFetchingNextPage ? "Loading..." : "Show more"}
          </Button>
        </div>
      )}
    </>
  );
}

function RecentlyViewed() {
  const queryClient = useQueryClient();
  const viewed = useQuery({ queryKey: ["me", "viewed"], queryFn: listRecentlyViewed });
  const clear = useMutation({
    mutationFn: clearRecentlyViewed,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["me", "viewed"] }),
  });
  const places = viewed.data?.items ?? [];
  return (
    <section aria-labelledby="viewed">
      <SectionHeading id="viewed" title="Recently viewed" subtitle="The last places you opened while logged in. Only you can see this."
        extra={places.length > 0 && (
          <Button variant="light" disabled={clear.isPending}
            onClick={() => window.confirm("Clear the list of places you opened? Your saved places stay.") && clear.mutate()}>
            Clear
          </Button>
        )} />
      {(viewed.isError || clear.isError) && <Notice tone="error">That did not work. Please try again.</Notice>}
      {viewed.isPending && <PlaceGridSkeleton count={4} columns={FOUR} />}
      {viewed.isSuccess && places.length === 0 && <Notice>Nothing here yet.</Notice>}
      {places.length > 0 && <PlaceGrid places={places} columns={FOUR} />}
    </section>
  );
}

export function SavedPage() {
  const { user, checking } = useAuth();
  if (checking) {
    return <Spinner />;
  }
  if (!user) {
    return <Navigate to="/login?next=%2Fsaved" replace />;
  }
  return (
    <div className="page-width space-y-16 py-8 sm:py-12">
      <title>Saved places – namma kovai</title>
      <div className="space-y-8">
        <PageTitle title="Saved places" subtitle="Everything you bookmarked, the newest first." />
        <Saved />
      </div>
      <RecentlyViewed />
    </div>
  );
}
