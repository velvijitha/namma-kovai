import { describe, expect, it } from "vitest";
import { distanceKm, distanceText } from "./location";

describe("distances", () => {
  it("measures the way from Gandhipuram to Marudhamalai", () => {
    const km = distanceKm({ lat: 11.0168, lng: 76.9558 }, { latitude: 11.0463, longitude: 76.8518 });
    expect(km).toBeGreaterThan(11);
    expect(km).toBeLessThan(12.5);
  });

  it("knows no distance to a place without a map pin", () => {
    expect(distanceKm({ lat: 11, lng: 76.9 }, { latitude: null, longitude: null })).toBeNull();
  });

  it("writes short distances in metres and long ones without a comma", () => {
    expect([0, 0.349, 0.94, 0.96, 1.24, 9.96, 23.7].map(distanceText))
      .toEqual(["50 m", "350 m", "950 m", "1.0 km", "1.2 km", "10.0 km", "24 km"]);
  });
});
