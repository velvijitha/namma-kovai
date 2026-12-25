import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link } from "react-router";
import { toProblem } from "../api/client";
import { Button, Notice, RatingBadge, Spinner, TextField } from "../components/ui";
import { date } from "../lib/format";
import { hideReview, listReviews, unhideReview, type AdminReview } from "./api";
import { adminKey, AdminTitle, Choice, Pager, plural, Problem, Status, useChange, useFilters } from "./parts";

function Review({ review }: { review: AdminReview }) {
  const [reason, setReason] = useState<string | null>(null);
  const hide = useChange((text: string) => hideReview(review.id, text), () => setReason(null));
  const unhide = useChange(() => unhideReview(review.id));
  const fields = hide.isError ? toProblem(hide.error).fields : {};

  return (
    <li className="space-y-3 border-b border-line py-6">
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1.5">
        <RatingBadge rating={review.rating} />
        <Link to={`/admin/places/${review.placeId}`} className="font-semibold hover:underline">{review.placeName}</Link>
        {review.status === "HIDDEN" && <Status status="HIDDEN" />}
        <span className="text-sm text-muted">{review.authorName} · {date(review.createdAt)}</span>
      </div>
      {review.title && <p className="font-semibold">{review.title}</p>}
      <p className={`whitespace-pre-line break-words ${review.body ? "" : "text-muted"}`}>{review.body ?? "Stars only, no text."}</p>
      {review.status === "HIDDEN" && <p className="text-sm text-muted">Hidden because: {review.moderationReason}</p>}

      {review.status === "HIDDEN" && (
        <Button variant="light" disabled={unhide.isPending} onClick={() => unhide.mutate(undefined)}>Show it again</Button>
      )}
      {review.status === "VISIBLE" && reason === null && <Button variant="light" onClick={() => setReason("")}>Hide this review</Button>}
      {review.status === "VISIBLE" && reason !== null && (
        <form className="max-w-xl space-y-3" noValidate onSubmit={(event) => { event.preventDefault(); hide.mutate(reason); }}>
          <TextField label="Why?" errorName="The reason" id={`reason-${review.id}`} name="reason" autoFocus required maxLength={300} value={reason}
            onChange={(event) => setReason(event.target.value)} error={fields.reason}
            hint="The author can read this, for example: it names a private person." />
          <Problem error={hide.error} />
          <div className="flex gap-2">
            <Button type="submit" disabled={hide.isPending}>Hide it</Button>
            <Button type="button" variant="light" onClick={() => { setReason(null); hide.reset(); }}>Cancel</Button>
          </div>
        </form>
      )}
      <Problem error={unhide.error} />
    </li>
  );
}

export function ReviewsPage() {
  const { read, change, page, goTo } = useFilters();
  const status = ["VISIBLE", "HIDDEN"].find((value) => value === read("status")) as AdminReview["status"] | undefined;
  const reviews = useQuery({ queryKey: adminKey("reviews", status, page), queryFn: () => listReviews(status, page) });
  return (
    <>
      <AdminTitle title="Reviews">
        A bad rating is no reason to hide a review. Insults, adverts, private details and reviews of the wrong place are.
      </AdminTitle>
      <Choice label="Which reviews" value={status} onChange={(value) => change("status", value)} options={[
        { value: undefined, label: "All" }, { value: "VISIBLE", label: "Visible" }, { value: "HIDDEN", label: "Hidden" },
      ]} />
      {reviews.isPending && <Spinner />}
      {reviews.isError && <Notice tone="error">{toProblem(reviews.error).message}</Notice>}
      {reviews.data && (reviews.data.items.length === 0
        ? <p className="border-t border-line pt-6 text-muted">{status === "HIDDEN" ? "No review is hidden." : "Nobody has written a review yet."}</p>
        : (
          <section>
            <p className="text-sm text-muted">{plural(reviews.data.totalItems, "review")}, newest first</p>
            <ul>{reviews.data.items.map((review) => <Review key={review.id} review={review} />)}</ul>
            <Pager data={reviews.data} goTo={goTo} />
          </section>
        ))}
    </>
  );
}
