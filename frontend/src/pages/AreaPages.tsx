import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import { Search } from "lucide-react";
import { Link, useParams, useSearchParams } from "react-router";
import { toProblem } from "../api/client";
import { getArea, listAreas, listPlaces } from "../api/endpoints";
import type { Section } from "../api/types";
import { Photo, PhotoCredit } from "../components/Photo";
import { PlaceGrid, PlaceGridSkeleton } from "../components/PlaceCard";
import { Button, Chip, ExternalLink, Notice, PageTitle, Spinner } from "../components/ui";
import { areaPicture, isAreaPhoto } from "../content/pictures";
import { SECTIONS } from "../content/sections";
import { mapSearchUrl } from "../lib/format";
import { NotFoundPage } from "./NotFoundPage";

/**
 * "Explore Areas": neighbourhoods we have a photo of get a picture; the rest are a plain list
 * underneath, so no area is shown with a photo taken somewhere else.
 */
export function AreasPage() {
  const areas = useQuery({ queryKey: ["areas"], queryFn: listAreas });
  const all = [...(areas.data ?? [])].sort((a, b) => b.placeCount - a.placeCount);
  const pictured = all.filter((area) => isAreaPhoto(areaPicture(area), area));
  const others = all.filter((area) => !pictured.includes(area));
  return (
    <div className="page-width space-y-10 py-8 sm:py-12">
      <title>Explore areas of Coimbatore – namma kovai</title>
      <PageTitle title="Explore Areas"
        subtitle="Coimbatore neighbourhood by neighbourhood. Places outside the city, like Valparai or Anaikatti, are under District trips on Places to Visit."
        photos={["area-town-hall", "area-ukkadam", "area-rs-puram"]} />
      {areas.isPending && <Spinner />}
      {areas.isError && <Notice tone="error">The areas could not be loaded. Please try again in a minute.</Notice>}
      <ul className="grid grid-cols-2 gap-x-4 gap-y-8 lg:grid-cols-4">
        {pictured.map((area) => {
          const picture = areaPicture(area);
          return (
            <li key={area.id}>
              <Link to={`/areas/${area.slug}`} className="group block">
                <Photo picture={picture} label={false} zoom className="aspect-[4/3] rounded-2xl" />
                <span className="mt-2 block font-board text-2xl leading-tight decoration-kovai decoration-2 underline-offset-4 group-hover:underline">{area.name}</span>
                <span className="block text-sm text-muted">{area.placeCount} {area.placeCount === 1 ? "listing" : "listings"}</span>
                {picture && <span className="mt-0.5 block text-xs text-muted/90">{picture.alt}</span>}
              </Link>
            </li>
          );
        })}
      </ul>
      {others.length > 0 && (
        <section aria-labelledby="more-areas" className="border-t border-line pt-4">
          <h2 id="more-areas" className="mb-3 font-board text-2xl">More areas</h2>
          <ul className="grid gap-x-8 sm:grid-cols-2 lg:grid-cols-3">
            {others.map((area) => (
              <li key={area.id} className="border-b border-line">
                <Link to={`/areas/${area.slug}`} className="flex items-baseline justify-between gap-3 py-2.5 hover:text-link">
                  <span className="text-[17px]">{area.name}</span>
                  <span className="text-sm tabular-nums text-muted">{area.placeCount}</span>
                </Link>
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}

const PAGE_SIZE = 12;

/** One neighbourhood: its listings, split by section. */
export function AreaPage() {
  const { slug = "" } = useParams();
  const [params, setParams] = useSearchParams();
  const chosen = SECTIONS.find((info) => info.section === params.get("section"))?.section;
  const area = useQuery({ queryKey: ["area", slug], queryFn: () => getArea(slug) });
  const places = useInfiniteQuery({
    queryKey: ["places", { area: slug, section: chosen }],
    queryFn: ({ pageParam }) => listPlaces({ area: slug, section: chosen, page: pageParam, size: PAGE_SIZE }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.page + 1 < last.totalPages ? last.page + 1 : undefined),
    enabled: area.isSuccess,
  });

  if (area.isPending) {
    return <div className="page-width py-10"><Spinner /></div>;
  }
  if (area.isError) {
    return toProblem(area.error).status === 404
      ? <NotFoundPage />
      : <div className="page-width py-10"><Notice tone="error">This area could not be loaded. Please try again.</Notice></div>;
  }
  const data = area.data;
  const counts = data.placesBySection ?? {};
  const sections = SECTIONS.filter((info) => (counts[info.section as Section] ?? 0) > 0);
  const items = places.data?.pages.flatMap((page) => page.items) ?? [];
  const choose = (section?: Section) => setParams(section ? { section } : {}, { replace: true });
  const picture = areaPicture(data);
  const ownPhoto = isAreaPhoto(picture, data);

  return (
    <div className="page-width space-y-8 py-6 sm:py-8">
      <title>{`${data.name}, Coimbatore – namma kovai`}</title>
      <nav aria-label="Breadcrumb" className="text-sm text-muted">
        <Link to="/areas" className="hover:text-ink hover:underline">Explore Areas</Link>
      </nav>
      {/* Title on the left, the photo on the right; on a phone the photo comes first. */}
      <div className="grid items-center gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,520px)] lg:gap-12">
        {picture && (
          <figure className="lg:order-2">
            <Photo picture={{ ...picture, example: false }} large eager className="aspect-[16/10] rounded-3xl lg:aspect-[4/3]" />
            <figcaption className="mt-2 text-xs text-muted">
              {ownPhoto ? picture.alt : `No photo of ${data.name} yet. This is elsewhere in Coimbatore: ${picture.alt.charAt(0).toLowerCase()}${picture.alt.slice(1)}`}.{" "}
              <PhotoCredit picture={{ ...picture, example: false }} />
            </figcaption>
          </figure>
        )}
        <PageTitle title={data.name} subtitle={data.description ?? undefined}>
          <p className="text-sm text-muted">{data.placeCount} {data.placeCount === 1 ? "listing" : "listings"} in {data.name} so far.</p>
        </PageTitle>
      </div>
      {sections.length > 0 && (
        <div className="no-scrollbar -mx-4 flex gap-2 overflow-x-auto px-4 pb-1" role="group" aria-label="Section">
          <Chip active={!chosen} onClick={() => choose()}>All</Chip>
          {sections.map((info) => (
            <Chip key={info.section} active={chosen === info.section} count={counts[info.section]}
              onClick={() => choose(chosen === info.section ? undefined : info.section)}>
              {info.title}
            </Chip>
          ))}
        </div>
      )}
      {data.placeCount === 0 && <Notice>We have no listings in {data.name} yet.</Notice>}
      {places.isError && <Notice tone="error">The listings could not be loaded. Please try again.</Notice>}
      {places.isSuccess && items.length === 0 && data.placeCount > 0 && (
        <Notice>
          Nothing of this kind in {data.name} yet.{" "}
          <button type="button" onClick={() => choose()} className="font-semibold underline">Show everything</button>
        </Notice>
      )}
      {places.isPending && data.placeCount > 0 ? <PlaceGridSkeleton /> : <PlaceGrid places={items} />}
      {places.hasNextPage && (
        <div className="flex justify-center">
          <Button variant="light" onClick={() => places.fetchNextPage()} disabled={places.isFetchingNextPage}>
            {places.isFetchingNextPage ? "Loading..." : "Show more"}
          </Button>
        </div>
      )}
      <p className="flex items-center gap-2 text-sm text-muted">
        <Search aria-hidden className="size-4" />
        Looking for something we have not listed?{" "}
        <ExternalLink href={mapSearchUrl(`${data.name}, Coimbatore`)}>Search {data.name} on Google Maps</ExternalLink>
      </p>
    </div>
  );
}
