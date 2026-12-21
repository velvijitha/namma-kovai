// Shared helpers for the import scripts: our backend's admin API and Wikimedia Commons photos.
//
// The scripts log in as the admin from .env (ADMIN_EMAIL and ADMIN_PASSWORD) and use the normal
// admin API, so every change goes through the same validation and lands in the audit log, exactly
// as if an admin had done it by hand.

import { readFile } from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
export const API = (process.env.API_URL ?? "http://127.0.0.1:8080").replace(/\/+$/, "");
// Wikimedia asks scripts to say what they are. This name says nothing about who runs it.
export const USER_AGENT = "local-places-import/1.0 (development script)";
const FREE_LICENCE = /^(CC0( 1\.0)?|CC BY(-SA)? \d(\.\d)?|Public domain)$/i;
const MAX_BYTES = 10 * 1024 * 1024;

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/* ---------- small helpers ---------- */

async function readDotEnv() {
  try {
    const text = await readFile(path.join(here, "..", "..", ".env"), "utf8");
    const values = {};
    for (const line of text.split(/\r?\n/)) {
      const match = line.match(/^\s*([A-Z_][A-Z0-9_]*)\s*=\s*(.*?)\s*$/);
      if (match) {
        values[match[1]] = match[2].replace(/^(["'])(.*)\1$/, "$2");
      }
    }
    return values;
  } catch {
    return {};
  }
}

/** Calls our backend and returns { status, data }. */
export async function call(method, url, { token, json, form } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  let body = form;
  if (json !== undefined) {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(json);
  }
  let response;
  try {
    response = await fetch(API + url, { method, headers, body });
  } catch {
    throw new Error(`Cannot reach the backend at ${API}. Start it first (see README).`);
  }
  const text = await response.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = { detail: text.slice(0, 200) };
  }
  return { status: response.status, data };
}

/** A short reason for a failed call, with the field errors if there are any. */
export function why(result) {
  const fields = (result.data?.errors ?? []).map((error) => `${error.field} ${error.message}`).join("; ");
  return `HTTP ${result.status}: ${fields || result.data?.detail || "no details"}`;
}

/** Commons metadata comes as HTML ("<a href=...>Name</a>"); we want plain text. */
function plainText(html) {
  return (html ?? "")
    .replace(/<[^>]+>/g, " ")
    .replace(/&amp;/g, "&").replace(/&quot;/g, '"').replace(/&#0?39;/g, "'")
    .replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&nbsp;/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

/** Photographers sometimes put their e-mail address in the author field. We do not republish it. */
function withoutEmail(text) {
  return text.replace(/\(?\s*[^\s()]+@[^\s()]+\s*\)?/g, " ").replace(/\s+/g, " ").trim();
}

/** Wikimedia answers 429 when we ask too fast. Waits as long as it says, then tries again. */
async function politeFetch(url) {
  for (let attempt = 0; attempt < 6; attempt++) {
    const response = await fetch(url, { headers: { "User-Agent": USER_AGENT } });
    if (response.status !== 429) return response;
    const wait = Number(response.headers.get("retry-after") ?? 10) + 2;
    console.log(`    Wikimedia asks us to slow down; waiting ${wait} s`);
    await sleep(wait * 1000);
  }
  throw new Error("Wikimedia keeps answering 429 (too many requests). Try again later.");
}

/* ---------- Wikimedia Commons ---------- */

/** Asks Commons about the given file names. Returns a Map from file name to photo facts. */
export async function askCommons(files, { width = 1600 } = {}) {
  const facts = new Map();
  for (let start = 0; start < files.length; start += 40) {
    const batch = files.slice(start, start + 40);
    const url = new URL("https://commons.wikimedia.org/w/api.php");
    url.search = new URLSearchParams({
      action: "query", format: "json", formatversion: "2", prop: "imageinfo",
      iiprop: "url|mime|size|extmetadata", iiurlwidth: String(width),
      iiextmetadatafilter: "LicenseShortName|Artist|Credit",
      titles: batch.map((file) => `File:${file}`).join("|"),
    }).toString();
    const response = await politeFetch(url);
    if (!response.ok) {
      throw new Error(`Wikimedia Commons answered ${response.status}. Try again later.`);
    }
    const query = (await response.json()).query;
    const askedAs = new Map((query.normalized ?? []).map((name) => [name.to, name.from]));
    for (const page of query.pages) {
      const file = (askedAs.get(page.title) ?? page.title).replace(/^File:/, "");
      const info = page.imageinfo?.[0];
      if (page.missing || !info) {
        facts.set(file, { problem: "not found on Commons" });
        continue;
      }
      const meta = info.extmetadata ?? {};
      const licence = plainText(meta.LicenseShortName?.value);
      const author = withoutEmail(plainText(meta.Artist?.value).replace(/^User:/i, "") || plainText(meta.Credit?.value));
      facts.set(file, {
        licence,
        author: author.slice(0, 150),
        mime: info.mime,
        download: info.thumburl ?? info.url,
        page: info.descriptionurl,
        problem: !FREE_LICENCE.test(licence) ? `licence "${licence}" is not on our list`
          : author.length < 2 ? "Commons names no photographer"
          : !["image/jpeg", "image/png"].includes(info.mime) ? `is ${info.mime}, not a JPEG or PNG`
          : null,
      });
    }
  }
  return facts;
}

export async function download(photo) {
  const response = await politeFetch(photo.download);
  if (!response.ok) {
    throw new Error(`download failed with HTTP ${response.status}`);
  }
  const bytes = await response.arrayBuffer();
  if (bytes.byteLength > MAX_BYTES) {
    throw new Error("is larger than 10 MB");
  }
  return bytes;
}

/* ---------- our backend ---------- */

export async function logIn() {
  const env = { ...(await readDotEnv()), ...process.env };
  if (!env.ADMIN_EMAIL || !env.ADMIN_PASSWORD) {
    throw new Error("Put ADMIN_EMAIL and ADMIN_PASSWORD in the .env file first.");
  }
  const result = await call("POST", "/api/v1/auth/login", {
    json: { email: env.ADMIN_EMAIL, password: env.ADMIN_PASSWORD },
  });
  if (result.status !== 200) {
    throw new Error(`Admin login failed (${why(result)}).`);
  }
  if (!result.data.user.roles?.includes("ADMIN")) {
    throw new Error("The account in .env is not an admin.");
  }
  return result.data.accessToken;
}

/** Every page of an admin list, as a Map from slug to row. */
export async function allForAdmin(token, listUrl, slugOf = (row) => row.slug) {
  const rows = new Map();
  for (let page = 0; ; page++) {
    const result = await call("GET", `${listUrl}${listUrl.includes("?") ? "&" : "?"}size=50&page=${page}`, { token });
    if (result.status !== 200) throw new Error(`Cannot list ${listUrl} (${why(result)}).`);
    for (const row of result.data.items) rows.set(slugOf(row), row);
    if (page + 1 >= result.data.totalPages) return rows;
  }
}

export function allPlacesForAdmin(token) {
  return allForAdmin(token, "/api/v1/admin/places");
}

/** Uploads one checked Commons photo. The backend re-encodes it and strips its metadata. */
export async function uploadPhoto(token, placeId, photo) {
  const form = new FormData();
  const extension = photo.mime === "image/png" ? "png" : "jpg";
  form.append("file", new Blob([photo.bytes], { type: photo.mime }), `photo.${extension}`);
  form.append("altText", photo.alt);
  form.append("credit", photo.author);
  form.append("license", photo.licence);
  form.append("sourceUrl", photo.page);
  form.append("sortOrder", String(photo.sortOrder ?? 0));
  const uploaded = await call("POST", `/api/v1/admin/places/${placeId}/images`, { token, form });
  if (uploaded.status !== 201) {
    throw new Error(`photo "${photo.file}" was refused (${why(uploaded)})`);
  }
}
