// Checks a running site from outside, the way a visitor sees it. Only reads, changes nothing.
//
// Usage, from the project folder:
//   node deploy/check.mjs                          the trial on this computer
//   node deploy/check.mjs https://your-domain      the real site
const base = (process.argv[2] ?? "http://localhost:8088").replace(/\/$/, "");
const secure = base.startsWith("https://");
let failed = 0;

async function check(name, test) {
  let problem;
  try {
    problem = await test();
  } catch (error) {
    problem = error.cause?.code ?? error.message;
  }
  console.log(`${problem ? "WRONG" : "ok   "}  ${name}${problem ? `: ${problem}` : ""}`);
  failed += problem ? 1 : 0;
}

const open = (path, options) => fetch(base + path, { redirect: "manual", signal: AbortSignal.timeout(15000), ...options });
const status = async (path, wanted, options) => {
  const got = (await open(path, options)).status;
  return got === wanted ? null : `expected ${wanted}, got ${got}`;
};

await check("the website opens", async () => (await (await open("/")).text()).includes('id="root"') ? null : "this is not our page");
await check("its script and style files are there", async () => {
  const files = [...(await (await open("/")).text()).matchAll(/"(\/assets\/[^"]+)"/g)].map((match) => match[1]);
  const answers = await Promise.all(files.map(async (file) => (await open(file)).status));
  return files.length > 1 && answers.every((code) => code === 200) ? null : `${files.length} files, answers ${answers}`;
});
await check("the backend and the database answer", async () => {
  const answer = await open("/api/v1/places?size=1");
  if (answer.status !== 200) {
    return `answer ${answer.status}`;
  }
  const { totalItems } = await answer.json();
  return totalItems > 0 ? null : "there are no places yet, see \"Fill it\" in docs/DEPLOYMENT.md";
});
await check("a photo opens", async () => {
  const text = await (await open("/api/v1/places?size=50")).text();
  const photo = text.match(/\/media\/[0-9a-z-]+\.jpg/)?.[0];
  return photo ? status(photo, 200) : "no place with a photo found";
});
await check("the admin pages need a login", () => status("/api/v1/admin/overview", 401));
await check("internal pages are not reachable", async () => {
  for (const path of ["/actuator/health", "/v3/api-docs", "/.env"]) {
    if (!(await (await open(path)).text()).includes('id="root"')) {
      return `${path} shows something else than the website`;
    }
  }
  return null;
});
await check("the browser gets its safety rules", async () => {
  const { headers } = await open("/");
  const missing = ["content-security-policy", "x-content-type-options", "referrer-policy", "permissions-policy",
    ...(secure ? ["strict-transport-security"] : [])].filter((name) => !headers.get(name));
  return missing.length ? `missing: ${missing.join(", ")}` : null;
});
await check("huge requests are refused", () =>
  status("/api/v1/auth/login", 413, { method: "POST", headers: { "Content-Type": "application/json" }, body: " ".repeat(300_000) }));
if (secure) {
  await check("http:// leads to https://", async () => {
    const answer = await fetch(base.replace("https:", "http:"), { redirect: "manual", signal: AbortSignal.timeout(15000) });
    return answer.status === 301 && answer.headers.get("location")?.startsWith(base) ? null : `answer ${answer.status}`;
  });
}

console.log(failed ? `\n${failed} problem(s). "docker compose logs --tail 50" in the folder deploy shows more.` : "\nEverything is fine.");
process.exitCode = failed ? 1 : 0;
