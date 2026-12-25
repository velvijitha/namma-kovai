import { useSyncExternalStore } from "react";

export interface Point {
  lat: number;
  lng: number;
}

/**
 * Where the reader is, if they told us. It lives only in this open page: it is not stored in the
 * browser, not in our database, and gone after a reload.
 */
let here: Point | null = null;
const listeners = new Set<() => void>();

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/** The reader's position, or null as long as they have not pressed "Nearest to me". */
export function useHere(): Point | null {
  return useSyncExternalStore(subscribe, () => here);
}

/** Three decimals are about 100 metres: enough to sort by distance, and less exact than a front door. */
const rounded = (value: number) => Math.round(value * 1000) / 1000;

const PROBLEMS: Record<number, string> = {
  1: "Your browser did not share your location. Allow it for this site to sort by distance.",
  2: "Your location could not be found. Is it switched on for this device?",
  3: "Finding your location took too long. Please try again.",
};

/** Asks the browser, which asks the reader. Only call it after they pressed something. */
export function askForLocation(): Promise<Point> {
  return new Promise((resolve, reject) => {
    if (!("geolocation" in navigator)) {
      reject(new Error("This browser cannot tell your location."));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      ({ coords }) => {
        here = { lat: rounded(coords.latitude), lng: rounded(coords.longitude) };
        listeners.forEach((listener) => listener());
        resolve(here);
      },
      (error) => reject(new Error(PROBLEMS[error.code] ?? PROBLEMS[2])),
      { maximumAge: 5 * 60_000, timeout: 15_000 },
    );
  });
}

/** Straight line over the ground, in kilometres. Null when the place has no map pin. */
export function distanceKm(from: Point, to: { latitude: number | null; longitude: number | null }): number | null {
  if (to.latitude === null || to.longitude === null) {
    return null;
  }
  const radians = (degrees: number) => (degrees * Math.PI) / 180;
  const a = Math.sin(radians(to.latitude - from.lat) / 2) ** 2
    + Math.cos(radians(from.lat)) * Math.cos(radians(to.latitude)) * Math.sin(radians(to.longitude - from.lng) / 2) ** 2;
  return 2 * 6371 * Math.asin(Math.min(1, Math.sqrt(a)));
}

/** 0.349 -> "350 m", 1.24 -> "1.2 km", 23.7 -> "24 km" */
export function distanceText(km: number): string {
  if (km < 0.95) {
    return `${Math.max(50, Math.round(km * 20) * 50)} m`;
  }
  return `${km < 10 ? km.toFixed(1) : Math.round(km)} km`;
}
