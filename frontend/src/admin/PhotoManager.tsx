import { useQuery } from "@tanstack/react-query";
import { useRef, useState } from "react";
import { toProblem } from "../api/client";
import type { Image } from "../api/types";
import { Button, Notice, Spinner, TextField } from "../components/ui";
import { addPhoto, deletePhoto, listPhotos, makeCover } from "./api";
import { adminKey, Problem, useChange } from "./parts";

const EMPTY = { altText: "", credit: "", license: "", sourceUrl: "" };

function Photo({ photo }: { photo: Image }) {
  const [asking, setAsking] = useState(false);
  const cover = useChange(() => makeCover(photo.id));
  const remove = useChange(() => deletePhoto(photo.id));
  return (
    <li className="grid gap-4 border-b border-line py-4 sm:grid-cols-[190px_minmax(0,1fr)]">
      <img src={photo.thumbnailUrl} alt={photo.altText} loading="lazy" className="aspect-[4/3] w-full rounded-md object-cover" />
      <div className="min-w-0 space-y-2 text-sm">
        <p className="break-words">{photo.altText}</p>
        <p className="break-words text-muted">Photo: {photo.credit}, {photo.license}</p>
        {photo.cover && <p className="font-semibold">Cover photo, the one on the card</p>}
        {asking ? (
          <div className="space-y-2 border-l-[3px] border-danger pl-4">
            <p>Delete this photo for good? This cannot be undone.</p>
            <div className="flex gap-2">
              <Button variant="danger" disabled={remove.isPending} onClick={() => remove.mutate(undefined)}>Delete for good</Button>
              <Button variant="light" onClick={() => setAsking(false)}>Keep it</Button>
            </div>
          </div>
        ) : (
          <div className="flex flex-wrap gap-2">
            {!photo.cover && <Button variant="light" disabled={cover.isPending} onClick={() => cover.mutate(undefined)}>Use as cover</Button>}
            <Button variant="danger" onClick={() => setAsking(true)}>Delete</Button>
          </div>
        )}
        <Problem error={cover.error ?? remove.error} />
      </div>
    </li>
  );
}

function AddPhoto({ placeId, name }: { placeId: number; name: string }) {
  const [details, setDetails] = useState(EMPTY);
  const [file, setFile] = useState<File | null>(null);
  const [missing, setMissing] = useState(false);
  const input = useRef<HTMLInputElement>(null);
  const add = useChange((picked: File) => addPhoto(placeId, picked, details), () => {
    setDetails(EMPTY);
    setFile(null);
    input.current!.value = "";
  });
  const errors = add.isError ? toProblem(add.error).fields : {};
  const field = (key: keyof typeof EMPTY) => ({
    name: key, value: details[key], error: errors[key],
    onChange: (event: React.ChangeEvent<HTMLInputElement>) => { const { value } = event.target; setDetails((old) => ({ ...old, [key]: value })); },
  });
  const fileError = missing && !file ? "is needed" : errors.file;

  return (
    <form noValidate className="mt-6 space-y-5" onSubmit={(event) => { event.preventDefault(); setMissing(!file); if (file) { add.mutate(file); } }}>
      <h3 className="font-semibold">Add a photo</h3>
      <div>
        <label htmlFor="photo-file" className="mb-1.5 block text-sm font-semibold">File</label>
        <input ref={input} id="photo-file" type="file" accept="image/jpeg,image/png" aria-invalid={!!fileError} aria-describedby="photo-file-note"
          onChange={(event) => setFile(event.target.files?.[0] ?? null)}
          className="block w-full text-sm text-muted file:mr-4 file:rounded-md file:border file:border-solid file:border-line file:bg-surface file:px-4 file:py-2 file:font-semibold file:text-ink" />
        <p id="photo-file-note" className={`mt-1.5 text-sm ${fileError ? "text-danger" : "text-muted"}`}>
          {fileError ? `The file ${fileError}` : "JPEG or PNG, up to 10 MB. Only your own photo, or one with a free licence. Never one from a business website or Google."}
        </p>
      </div>
      <TextField label="What the photo shows" required maxLength={250} {...field("altText")} placeholder={`For example: the front of ${name}`} hint="Read aloud to people who cannot see it." />
      <div className="grid gap-5 sm:grid-cols-2">
        <TextField label="Photographer" required maxLength={150} {...field("credit")} />
        <TextField label="Licence" required maxLength={60} {...field("license")} hint="Own photo, CC0, CC BY 4.0 or CC BY-SA 4.0" />
      </div>
      <TextField label="Page it comes from" type="url" maxLength={500} placeholder="https://" {...field("sourceUrl")} hint="Needed for every photo that is not your own." />
      <Problem error={add.error} />
      {add.isSuccess && <Notice tone="success">The photo is added.</Notice>}
      <Button type="submit" disabled={add.isPending}>{add.isPending ? "Uploading..." : "Add the photo"}</Button>
    </form>
  );
}

export function PhotoManager({ placeId, name }: { placeId: number; name: string }) {
  const photos = useQuery({ queryKey: adminKey("photos", placeId), queryFn: () => listPhotos(placeId) });
  return (
    <section aria-labelledby="photos" className="border-t border-line pt-8">
      <h2 id="photos" className="mb-3 font-board text-2xl">Photos</h2>
      {photos.isPending && <Spinner />}
      {photos.isError && <Notice tone="error">{toProblem(photos.error).message}</Notice>}
      {photos.data?.length === 0 && <p className="text-sm text-muted">No photo of its own yet. Visitors see an example photo that is marked as one.</p>}
      {!!photos.data?.length && <ul className="border-t border-line">{photos.data.map((photo) => <Photo key={photo.id} photo={photo} />)}</ul>}
      <AddPhoto placeId={placeId} name={name} />
    </section>
  );
}
