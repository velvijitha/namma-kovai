import { useMutation, useQuery } from "@tanstack/react-query";
import { Star } from "lucide-react";
import { useState, type FormEvent } from "react";
import { Link, Navigate } from "react-router";
import { toProblem } from "../api/client";
import { changePassword, listMyReviews, listMySuggestions, updateProfile } from "../api/endpoints";
import type { Submission } from "../api/types";
import { useAuth } from "../auth/AuthContext";
import { Button, Notice, Spinner, TextField } from "../components/ui";
import { date } from "../lib/format";

function NameForm() {
  const { user, replaceUser } = useAuth();
  const [name, setName] = useState(user?.displayName ?? "");
  const save = useMutation({ mutationFn: () => updateProfile(name), onSuccess: replaceUser });
  const problem = save.isError ? toProblem(save.error) : null;
  return (
    <form onSubmit={(event: FormEvent) => { event.preventDefault(); save.mutate(); }} className="space-y-4">
      <TextField label="Your name" name="displayName" value={name} onChange={(event) => setName(event.target.value)}
        error={problem?.fields.displayName} hint="Shown next to your reviews." />
      {save.isSuccess && <Notice tone="success">Saved.</Notice>}
      <Button type="submit" variant="light" disabled={save.isPending || name.trim() === user?.displayName}>Save name</Button>
    </form>
  );
}

function PasswordForm() {
  const { accept } = useAuth();
  const [current, setCurrent] = useState("");
  const [next, setNext] = useState("");
  const save = useMutation({
    mutationFn: () => changePassword(current, next),
    onSuccess: (response) => {
      accept(response);
      setCurrent("");
      setNext("");
    },
  });
  const problem = save.isError ? toProblem(save.error) : null;
  return (
    <form onSubmit={(event: FormEvent) => { event.preventDefault(); save.mutate(); }} className="space-y-4">
      <TextField label="Current password" name="currentPassword" type="password" autoComplete="current-password"
        value={current} onChange={(event) => setCurrent(event.target.value)} error={problem?.fields.currentPassword} />
      <TextField label="New password" name="newPassword" type="password" autoComplete="new-password"
        value={next} onChange={(event) => setNext(event.target.value)} error={problem?.fields.newPassword}
        hint="At least 10 characters. Other devices will be logged out." />
      {problem && Object.keys(problem.fields).length === 0 && <Notice tone="error">{problem.message}</Notice>}
      {save.isSuccess && <Notice tone="success">Password changed. Your other devices are now logged out.</Notice>}
      <Button type="submit" variant="light" disabled={save.isPending || !current || !next}>Change password</Button>
    </form>
  );
}

function MyReviews() {
  const reviews = useQuery({ queryKey: ["me", "reviews", "all"], queryFn: () => listMyReviews() });
  if (reviews.isPending) {
    return <Spinner />;
  }
  if (reviews.isError) {
    return <Notice tone="error">Your reviews could not be loaded.</Notice>;
  }
  if (reviews.data.items.length === 0) {
    return <Notice>You have not reviewed any place yet. <Link to="/visit" className="font-semibold text-link underline underline-offset-4">Find one you know</Link>.</Notice>;
  }
  return (
    <ul className="divide-y divide-line">
      {reviews.data.items.map((review) => (
        <li key={review.id} className="flex items-center justify-between gap-4 py-3">
          <div>
            <Link to={`/p/${review.placeSlug}`} className="font-semibold hover:underline">{review.placeName}</Link>
            <p className="text-xs text-muted">
              {date(review.createdAt)}{review.status === "HIDDEN" && <span className="text-danger"> · Hidden by a moderator</span>}
            </p>
          </div>
          <span className="inline-flex items-center gap-0.5 rounded-md bg-accent px-1.5 py-0.5 text-xs font-semibold text-ink">
            {review.rating}<Star aria-hidden className="size-3 fill-current" />
          </span>
        </li>
      ))}
    </ul>
  );
}

const STATUS = {
  PENDING: { text: "Waiting for an editor", style: "text-warn" },
  APPROVED: { text: "Accepted", style: "text-link" },
  REJECTED: { text: "Not accepted", style: "text-danger" },
} as const;

function suggestionTitle(suggestion: Submission) {
  if (suggestion.type === "PLACE_CORRECTION") {
    return suggestion.place
      ? <>Edit to <Link to={`/p/${suggestion.place.slug}`} className="text-link hover:underline">{suggestion.place.name}</Link></>
      : "Edit to a listing that is no longer shown";
  }
  if (suggestion.type === "EVENT_CORRECTION") {
    return <>Edit to <Link to={`/events/${suggestion.eventSlug}`} className="text-link hover:underline">{suggestion.eventTitle}</Link></>;
  }
  return <>New {suggestion.type === "NEW_EVENT" ? "event" : "listing"}: {suggestion.details.name} <span className="text-muted">({suggestion.details.categoryName})</span></>;
}

function MySuggestions() {
  const suggestions = useQuery({ queryKey: ["me", "suggestions"], queryFn: listMySuggestions });
  if (suggestions.isPending) {
    return <Spinner />;
  }
  if (suggestions.isError) {
    return <Notice tone="error">Your suggestions could not be loaded.</Notice>;
  }
  if (suggestions.data.length === 0) {
    return <Notice>No suggestions yet. Spotted a mistake? Open the listing and press "Suggest an edit".</Notice>;
  }
  return (
    <ul className="divide-y divide-line">
      {suggestions.data.map((suggestion) => (
        <li key={suggestion.id} className="space-y-1 py-3 text-sm">
          <p className="font-semibold">{suggestionTitle(suggestion)}</p>
          <p className="text-muted">
            {date(suggestion.createdAt)} · <span className={`font-semibold ${STATUS[suggestion.status].style}`}>{STATUS[suggestion.status].text}</span>
          </p>
          {suggestion.reviewerNote && <p className="rounded-lg bg-tint px-3 py-2">Editor's note: {suggestion.reviewerNote}</p>}
        </li>
      ))}
    </ul>
  );
}

export function AccountPage() {
  const { user, checking, logout } = useAuth();
  const leave = useMutation({ mutationFn: logout });
  if (checking) {
    return <Spinner />;
  }
  if (!user) {
    return <Navigate to={leave.isIdle ? "/login?next=%2Faccount" : "/"} replace />;
  }
  const box = "scroll-mt-40 rounded-md border border-line bg-surface p-6";
  return (
    <div className="mx-auto w-full max-w-3xl space-y-8 px-4 py-8 sm:px-6 sm:py-12">
      <title>Your account – namma kovai</title>
      <header className="flex items-center gap-4">
        <span className="grid size-16 place-items-center rounded-full border border-accent bg-green text-2xl font-bold uppercase">{user.displayName.charAt(0)}</span>
        <div>
          <h1 className="font-board text-5xl leading-none">{user.displayName}</h1>
          <p className="text-sm text-muted">{user.email} · member since {date(user.createdAt)}</p>
          {user.roles.includes("ADMIN") && <p className="mt-1 text-sm"><Link to="/admin" className="font-semibold text-link hover:underline">Open the admin pages</Link></p>}
        </div>
      </header>
      <section className={box}>
        <h2 className="mb-4 font-board text-3xl">My reviews</h2>
        <MyReviews />
      </section>
      <section id="suggestions" className={box}>
        <h2 className="mb-4 font-board text-3xl">My suggestions</h2>
        <MySuggestions />
      </section>
      <section className={box}>
        <h2 className="mb-4 font-board text-3xl">Profile</h2>
        <NameForm />
      </section>
      <section className={box}>
        <h2 className="mb-4 font-board text-3xl">Password</h2>
        <PasswordForm />
      </section>
      <div className="space-y-4">
        {leave.isError && <Notice tone="error">You are still logged in. {toProblem(leave.error).message}</Notice>}
        <Button variant="danger" disabled={leave.isPending} onClick={() => leave.mutate()}>Log out</Button>
      </div>
    </div>
  );
}
