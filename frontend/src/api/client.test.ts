import axios, { AxiosError, type AxiosAdapter, type AxiosResponse, type InternalAxiosRequestConfig } from "axios";
import { api, onSessionEnded, setAccessToken, toProblem } from "./client";

type Reply = { status: number; data?: unknown };

/** A pretend backend: the handler decides the answer to every request. */
function useFakeServer(handler: (config: InternalAxiosRequestConfig) => Reply) {
  const adapter: AxiosAdapter = async (config) => {
    const reply = handler(config);
    const response = { data: reply.data ?? null, status: reply.status, statusText: "", headers: {}, config };
    if (reply.status < 300) {
      return response;
    }
    throw new AxiosError(`HTTP ${reply.status}`, AxiosError.ERR_BAD_RESPONSE, config, null, response as AxiosResponse);
  };
  api.defaults.adapter = adapter;
  axios.defaults.adapter = adapter; // the refresh call uses plain axios
}

const bearer = (config: InternalAxiosRequestConfig) => config.headers.get("Authorization");
const isRefresh = (config: InternalAxiosRequestConfig) => config.url === "/api/v1/auth/refresh";
const fresh = { accessToken: "new", expiresInSeconds: 900, user: { id: 1 } };

afterEach(() => {
  setAccessToken(null);
  onSessionEnded(() => {});
});

describe("expired access tokens", () => {
  it("are renewed once, even when two requests fail at the same time", async () => {
    let refreshes = 0;
    useFakeServer((config) => {
      if (isRefresh(config)) {
        refreshes++;
        return { status: 200, data: fresh };
      }
      return bearer(config) === "Bearer new" ? { status: 200, data: "ok" } : { status: 401 };
    });
    setAccessToken("old");

    const [first, second] = await Promise.all([api.get("/users/me"), api.get("/reviews/me")]);

    expect(first.data).toBe("ok");
    expect(second.data).toBe("ok");
    expect(refreshes).toBe(1); // one request is enough; the server only forgives quick repeats
  });

  it("end the session when the refresh cookie is no longer accepted", async () => {
    const ended = vi.fn();
    onSessionEnded(ended);
    useFakeServer(() => ({ status: 401 }));
    setAccessToken("old");

    await expect(api.get("/users/me")).rejects.toMatchObject({ response: { status: 401 } });
    expect(ended).toHaveBeenCalledOnce();
  });

  it("are renewed only once per request, so a request cannot loop forever", async () => {
    let refreshes = 0;
    useFakeServer((config) => {
      if (isRefresh(config)) {
        refreshes++;
        return { status: 200, data: fresh };
      }
      return refreshes > 3 ? { status: 200 } : { status: 401 }; // ends the loop if the code had one
    });
    setAccessToken("old");

    await expect(api.get("/users/me")).rejects.toMatchObject({ response: { status: 401 } });
    expect(refreshes).toBe(1);
  });

  it("are not refreshed for a failed login", async () => {
    let refreshes = 0;
    useFakeServer((config) => {
      if (isRefresh(config)) refreshes++;
      return { status: 401, data: { detail: "Invalid e-mail or password." } };
    });
    setAccessToken("old");

    await expect(api.post("/auth/login", {})).rejects.toBeInstanceOf(AxiosError);
    expect(refreshes).toBe(0);
  });

  it("are not sent when nobody is logged in", async () => {
    let seen: string | undefined;
    useFakeServer((config) => {
      seen = String(bearer(config) ?? "none");
      return { status: 200 };
    });
    await api.get("/destinations");
    expect(seen).toBe("none");
  });
});

describe("toProblem", () => {
  const failed = (status: number, data?: unknown) =>
    new AxiosError("failed", "ERR", undefined, null, { status, data, statusText: "", headers: {}, config: {} } as AxiosResponse);

  it("keeps the first message for every field", () => {
    const problem = toProblem(failed(400, {
      detail: "Some fields are not valid.",
      errors: [
        { field: "email", message: "must be a valid e-mail address" },
        { field: "email", message: "must not be blank" },
        { field: "password", message: "must have at least 10 characters" },
      ],
    }));
    expect(problem).toEqual({
      status: 400,
      message: "Some fields are not valid.",
      fields: { email: "must be a valid e-mail address", password: "must have at least 10 characters" },
    });
  });

  it("explains a missing connection and a file that is too large", () => {
    expect(toProblem(new AxiosError("Network Error")).message).toMatch(/Cannot reach/);
    expect(toProblem(failed(413)).message).toBe("This file is too large.");
  });

  it("has a friendly message for anything else", () => {
    expect(toProblem(new Error("boom")).message).toBe("Something went wrong. Please try again.");
  });
});

describe("toProblem in plain words", () => {
  const failed = (message: string) => toProblem(new AxiosError("failed", "ERR", undefined, null, {
    status: 400, data: { errors: [{ field: "message", message }] }, statusText: "", headers: {}, config: {},
  } as AxiosResponse)).fields.message;

  it("turns Java's built-in validation messages into everyday words", () => {
    expect(failed("must not be null")).toBe("is needed");
    expect(failed("must not be blank")).toBe("is needed");
    expect(failed("size must be between 10 and 1000")).toBe("must be 10 to 1000 characters long");
  });

  it("leaves our own messages as they are", () => {
    expect(failed("must start with http:// or https://")).toBe("must start with http:// or https://");
  });
});
