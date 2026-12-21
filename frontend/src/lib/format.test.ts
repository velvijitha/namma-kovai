import type { OpeningHours, PlaceCard } from "../api/types";
import {
  calendarLeaf, cardDetails, closureLabel, eventDates, hoursOn, mapQuery, mapSearchUrl, price, safeNextPath, siteSearchUrl, time,
  todayInCoimbatore, verificationLabel, whereText,
} from "./format";

describe("time", () => {
  it("shows times the way people say them", () => {
    expect(time("18:30")).toBe("6:30 pm");
    expect(time("09:00")).toBe("9 am");
    expect(time("00:00")).toBe("12 am");
    expect(time("12:00")).toBe("12 pm");
  });
});

describe("hoursOn", () => {
  const hours = (slots: OpeningHours["slots"]): OpeningHours => ({ verifiedOn: "2026-12-01", source: "Phone call", slots });

  it("says Closed when there is no slot for the day", () => {
    expect(hoursOn("MONDAY", hours([{ day: "TUESDAY", opensAt: "09:00", closesAt: "17:00" }]))).toBe("Closed");
  });

  it("joins two slots of one day", () => {
    const lunchAndDinner = hours([
      { day: "MONDAY", opensAt: "11:30", closesAt: "15:00" },
      { day: "MONDAY", opensAt: "19:00", closesAt: "22:30" },
    ]);
    expect(hoursOn("MONDAY", lunchAndDinner)).toBe("11:30 am – 3 pm, 7 pm – 10:30 pm");
  });

  it("marks slots that end after midnight", () => {
    expect(hoursOn("FRIDAY", hours([{ day: "FRIDAY", opensAt: "18:00", closesAt: "02:00" }]))).toBe("6 pm – 2 am (next day)");
  });

  it("knows a whole day", () => {
    expect(hoursOn("SUNDAY", hours([{ day: "SUNDAY", opensAt: "00:00", closesAt: "00:00" }]))).toBe("Open 24 hours");
  });
});

describe("todayInCoimbatore", () => {
  it("uses Indian time, not the time zone of the computer", () => {
    // 20:00 on Thursday in London is already 01:30 on Friday in Coimbatore.
    expect(todayInCoimbatore(new Date("2026-12-17T20:00:00Z"))).toBe("FRIDAY");
    expect(todayInCoimbatore(new Date("2026-12-17T10:00:00Z"))).toBe("THURSDAY");
  });
});

describe("price", () => {
  it("turns the level into rupee signs and a word", () => {
    expect(price(2)).toEqual({ symbols: "₹₹", words: "Moderate" });
    expect(price(null)).toBeNull();
  });
});

describe("safeNextPath", () => {
  it("keeps paths inside our own site", () => {
    expect(safeNextPath("/p/marudhamalai-temple")).toBe("/p/marudhamalai-temple");
    expect(safeNextPath("/search?q=lake")).toBe("/search?q=lake");
  });

  it("refuses addresses that lead to another site", () => {
    expect(safeNextPath("https://evil.example")).toBe("/");
    expect(safeNextPath("//evil.example")).toBe("/");
    expect(safeNextPath("/\\evil.example")).toBe("/");
    expect(safeNextPath("javascript:alert(1)")).toBe("/");
    expect(safeNextPath(null)).toBe("/");
  });
});

describe("cardDetails", () => {
  const base: PlaceCard = {
    id: 1, type: "RESTAURANT", name: "Test Mess", slug: "test-mess", shortDescription: "A test place.",
    category: { id: 6, kind: "RESTAURANT", section: "FOOD", name: "Restaurant", slug: "restaurant", description: null },
    area: "Gandhipuram", locality: null, scope: "CITY", latitude: 11, longitude: 76.96, coverImage: null,
    averageRating: null, reviewCount: 0, verification: "NEEDS_VERIFICATION", closure: null, destination: null, restaurant: null,
  };

  it("lists cuisines and price for food places; the veg mark is drawn separately", () => {
    const place: PlaceCard = {
      ...base,
      restaurant: {
        priceLevel: 1, vegType: "PURE_VEG",
        cuisines: [{ id: 1, name: "Kongu", slug: "kongu" }, { id: 2, name: "South Indian", slug: "south-indian" }],
      },
    };
    expect(cardDetails(place)).toBe("Kongu, South Indian • ₹");
  });

  it("shows the category for places to visit", () => {
    expect(cardDetails({ ...base, type: "DESTINATION", category: { ...base.category, name: "Temples" } })).toBe("Temples");
  });
});

describe("eventDates", () => {
  const event = { startDate: "2026-12-18", endDate: null, startTime: null, endTime: null };

  it("shows one day, or a range without repeating the month and year", () => {
    expect(eventDates(event)).toBe("18 Dec 2026");
    expect(eventDates({ ...event, endDate: "2026-12-18" })).toBe("18 Dec 2026");
    expect(eventDates({ ...event, startDate: "2026-12-09", endDate: "2026-12-22" })).toBe("9 – 22 Dec 2026");
    expect(eventDates({ ...event, startDate: "2027-01-28", endDate: "2027-02-01" })).toBe("28 Jan – 1 Feb 2027");
    expect(eventDates({ ...event, startDate: "2026-12-30", endDate: "2027-01-02" })).toBe("30 Dec 2026 – 2 Jan 2027");
  });

  it("adds the times only when they were announced", () => {
    expect(eventDates({ ...event, startTime: "10:00", endTime: "16:30" })).toBe("18 Dec 2026, 10 am – 4:30 pm");
    expect(eventDates({ ...event, startTime: "18:00" })).toBe("18 Dec 2026, 6 pm");
  });

  it("reads plain dates as that day, whatever the time zone of the computer", () => {
    expect(calendarLeaf("2027-01-01")).toEqual({ day: "1", month: "Jan" });
    expect(calendarLeaf("2026-12-31")).toEqual({ day: "31", month: "Dec" });
  });
});

describe("trust labels", () => {
  it("uses the words of the research document", () => {
    expect(verificationLabel("VERIFIED").text).toBe("Verified");
    expect(verificationLabel("PLATFORM_CONFIRMED").text).toBe("Platform-confirmed");
    expect(verificationLabel("NEEDS_VERIFICATION").text).toBe("Needs verification");
  });

  it("says nothing about closure unless one is known", () => {
    expect(closureLabel(null)).toBeNull();
    expect(closureLabel("TEMPORARILY_CLOSED")).toBe("Temporarily closed");
    expect(closureLabel("PERMANENTLY_CLOSED")).toBe("Permanently closed");
  });
});

describe("where a place is", () => {
  it("prefers the area page name, and marks district trips", () => {
    expect(whereText({ area: "RS Puram", locality: { slug: "rs-puram", name: "R.S. Puram" }, scope: "CITY" })).toBe("R.S. Puram, Coimbatore");
    expect(whereText({ area: null, locality: null, scope: "CITY" })).toBe("Coimbatore");
    expect(whereText({ area: "Anaikatti", locality: null, scope: "DISTRICT" })).toBe("Anaikatti · District trip");
    expect(whereText({ area: null, locality: null, scope: "DISTRICT" })).toBe("District trip");
  });

  it("shows a research note as it is, and keeps it out of map searches", () => {
    expect(whereText({ area: "Branch not yet confirmed", locality: null, scope: "CITY" })).toBe("Branch not yet confirmed");
    expect(whereText({ area: "Coimbatore; operation not yet confirmed", locality: null, scope: "CITY" })).toBe("Coimbatore; operation not yet confirmed");
    expect(whereText({ area: "Avinashi Road", locality: null, scope: "CITY" })).toBe("Avinashi Road, Coimbatore");
    expect(mapQuery({ name: "A. R. Bakes", area: "Multiple directory leads; exact branch not yet confirmed", locality: null })).toBe("A. R. Bakes, Coimbatore");
  });
});

describe("map and site searches", () => {
  it("searches the map by name, area and city when there is no checked pin", () => {
    const query = mapQuery({ name: "Sree Annapoorna", area: "RS Puram", locality: { slug: "rs-puram", name: "R.S. Puram" } });
    expect(query).toBe("Sree Annapoorna, R.S. Puram, Coimbatore");
    expect(mapQuery({ name: "Valparai", area: null, locality: null })).toBe("Valparai, Coimbatore");
    expect(mapSearchUrl(query)).toBe("https://www.google.com/maps/search/?api=1&query=Sree%20Annapoorna%2C%20R.S.%20Puram%2C%20Coimbatore");
  });

  it("encodes names so they cannot break out of the address", () => {
    expect(siteSearchUrl("zomato.com", "A&B Cafe #1")).toBe("https://www.google.com/search?q=A%26B%20Cafe%20%231%20site%3Azomato.com");
  });
});
