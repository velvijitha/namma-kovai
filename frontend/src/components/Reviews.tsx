import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Star } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Link, useLocation } from "react-router";
import { toProblem } from "../api/client";
import { createReview, deleteReview, listMyReviews, listReviews, updateReview } from "../api/endpoints";
import type { OwnReview } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { date } from "../lib/format";
import { Button, Notice, SectionHeading } from "./ui";

const LABELS = ["", "Poor", "Below average", "Good", "Very good", "Excellent"];

function StarPicker({ value, onChange }: { value: number; onChange: (rating: number) => void }) {
  return (
    <fieldset>
      <legend className="mb-1.5 text-sm font-semibold">Your rating</legend>
      <div className="flex items-center gap-1">
        {[1, 2, 3, 4, 5].map((rating) => (
          <label key={rating} className="cursor-pointer">
            <input type="radio" name="rating" value={rating} checked={value === rating}
              onChange={() => onChange(rating)} className="peer sr-only" />
            <Star
              aria-hidden
              className={`size-9 rounded transition-colors peer-focus-visible:outline-2 peer-focus-visible:outline-link ${rating <= value ? "fill-link text-link" : "text-line"}`}
            />
            <span className="sr-only">{rating} {rating === 1 ? "star" : "stars"}, {LABELS[rating]}</span>
          </label>
        ))}
        <span className="ml-2 text-sm text-muted">{LABELS[value] || "Tap a star"}</span>
      </div>
    </fieldset>
  );
}

function ReviewForm({ placeId, existing, onDone }: { placeId: number; existing?: OwnReview; onDone: () => void }) {
  const queryClient = useQueryClient();
  const [rating, setRating] = useState(existing?.rating ?? 0);
  const [title, setTitle] = useState(existing?.title ?? "");
  const [body, setBody] = useState(existing?.body ?? "");
  const save = useMutation({
    mutationFn: () => {
      const review = { rating, title: title.trim() || undefined, body: body.trim() || undefined };
      return existing ? updateReview(existing.id, review) : createReview(placeId, review);
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries();
      onDone();
    },
  });
  const problem = save.isError ? toProblem(save.error) : null;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (rating > 0) {
      save.mutate();
    }
  };

  return (
    <form onSubmit={submit} className="space-y-4 rounded-md border border-line bg-surface p-5">
      <StarPicker value={rating} onChange={setRating} />
      <div>
        <label htmlFor="review-title" className="mb-1.5 block text-sm font-semibold">Title <span className="font-normal text-muted">(optional)</span></label>
        <input id="review-title" value={title} onChange={(event) => setTitle(event.target.value)} maxLength={100}
          className="w-full rounded-md border border-line bg-page px-4 py-2.5 text-ink outline-none focus:border-link" />
      </div>
      <div>
        <label htmlFor="review-body" className="mb-1.5 block text-sm font-semibold">Your experience <span className="font-normal text-muted">(optional)</span></label>
        <textarea id="review-body" value={body} onChange={(event) => setBody(event.target.value)} maxLength={2000} rows={4}
          placeholder="What did you like? What should others know before they go?"
          className="w-full rounded-md border border-line bg-page px-4 py-2.5 text-ink outline-none focus:border-link" />
        <p className="mt-1 text-right text-xs text-muted">{body.length} / 2000</p>
      </div>
      {problem && <Notice tone="error">{Object.values(problem.fields)[0] ? `${Object.keys(problem.fields)[0]} ${Object.values(problem.fields)[0]}` : problem.message}</Notice>}
      <div className="flex gap-3">
        <Button type="submit" disabled={rating === 0 || save.isPending}>
          {save.isPending ? "Saving..." : existing ? "Save changes" : "Post review"}
        </Button>
        {existing && <Button type="button" variant="light" onClick={onDone}>Cancel</Button>}
      </div>
    </form>
  );
}

function MyReview({ placeId }: { placeId: number }) {
  const { user } = useAuth();
  const location = useLocation();
  const queryClient = useQueryClient();
  const [editing, setEditing] = useState(false);
  const mine = useQuery({
    queryKey: ["me", "reviews", placeId],
    queryFn: () => listMyReviews(placeId),
    enabled: !!user,
  });
  const remove = useMutation({
    mutationFn: (id: number) => deleteReview(id),
    onSuccess: () => queryClient.invalidateQueries(),
  });

  if (!user) {
    return (
      <Notice>
        <Link to={`/login?next=${encodeURIComponent(location.pathname)}`} className="font-semibold text-link underline underline-offset-4">Log in</Link>{" "}
        to rate this place and share your experience.
      </Notice>
    );
  }
  if (mine.isPending) {
    return null;
  }
  const review = mine.data?.items[0];
  if (!review) {
    return <ReviewForm placeId={placeId} onDone={() => setEditing(false)} />;
  }
  if (review.status === "HIDDEN") {
    return (
      <Notice tone="error">
        A moderator has hidden your review. Reason: {review.moderationReason}
      </Notice>
    );
  }
  if (editing) {
    return <ReviewForm placeId={placeId} existing={review} onDone={() => setEditing(false)} />;
  }
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 rounded-md border border-accent bg-tint px-5 py-4">
      <p className="text-sm">
        <span className="font-semibold">You rated this place {review.rating} {review.rating === 1 ? "star" : "stars"}.</span> Thank you!
      </p>
      <div className="flex gap-2">
        <Button variant="light" onClick={() => setEditing(true)}>Edit</Button>
        <Button variant="danger" disabled={remove.isPending}
          onClick={() => window.confirm("Delete your review?") && remove.mutate(review.id)}>
          Delete
        </Button>
      </div>
    </div>
  );
}

export function Reviews({ placeId, count }: { placeId: number; count: number }) {
  const reviews = useQuery({ queryKey: ["reviews", placeId], queryFn: () => listReviews(placeId) });
  return (
    <section aria-labelledby="reviews" className="space-y-6">
      <div id="reviews">
        <SectionHeading title="Reviews" subtitle={count ? `${count} from namma kovai members` : "No reviews yet. Be the first!"} />
      </div>
      <MyReview placeId={placeId} />
      <ul className="divide-y divide-line">
        {reviews.data?.items.map((review) => (
          <li key={review.id} className="py-5">
            <div className="flex items-center gap-3">
              <span className="grid size-9 place-items-center rounded-full bg-tint font-bold uppercase">{review.authorName.charAt(0)}</span>
              <div>
                <p className="font-semibold leading-tight">{review.authorName}</p>
                <p className="text-xs text-muted">{date(review.createdAt)}</p>
              </div>
              <span className="ml-auto inline-flex items-center gap-0.5 rounded-md bg-accent px-1.5 py-0.5 text-xs font-semibold text-ink">
                {review.rating}<Star aria-hidden className="size-3 fill-current" /><span className="sr-only"> out of 5</span>
              </span>
            </div>
            {review.title && <p className="mt-3 font-semibold">{review.title}</p>}
            {review.body && <p className="mt-1 whitespace-pre-line text-[15px] leading-relaxed text-ink/90">{review.body}</p>}
          </li>
        ))}
      </ul>
    </section>
  );
}
