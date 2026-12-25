import { fireEvent, render, screen } from "@testing-library/react";
import type { Image, PlacePage } from "../api/types";
import { Gallery } from "./PlacePage";

const SHOWN = ["Main building", "Library", "Classroom", "Hostel", "Playground"];

function show(count: number) {
  const images = SHOWN.slice(0, count).map((altText, index): Image => ({
    id: index + 1, url: `/media/${index}.jpg`, thumbnailUrl: `/media/${index}-small.jpg`, altText,
    credit: "A photographer", license: "CC BY-SA 4.0", sourceUrl: null, sortOrder: index, cover: index === 0,
  }));
  render(<Gallery place={{ name: "A college", images } as PlacePage} />);
}

/** The big photo is the only one with a text of its own: the small ones are buttons with a label. */
const big = () => screen.getByRole("img").getAttribute("alt");

describe("the photo gallery", () => {
  it("can show every photo, also when there are more than three", () => {
    show(5);
    expect(big()).toBe("Main building");
    SHOWN.forEach((altText, index) => {
      fireEvent.click(screen.getByRole("button", { name: `Show photo ${index + 1}: ${altText}` }));
      expect(big()).toBe(altText);
      expect(screen.getByText(new RegExp(`^${altText}\\. Photo: A photographer`))).toBeInTheDocument();
    });
  });

  it("starts again after the last photo", () => {
    show(3);
    fireEvent.click(screen.getByRole("button", { name: "Show photo 3: Classroom" }));
    expect(screen.getByRole("button", { name: "Show photo: Main building" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Show photo: Library" })).toBeInTheDocument();
  });

  it("needs no buttons for a single photo", () => {
    show(1);
    expect(big()).toBe("Main building");
    expect(screen.queryByRole("button")).not.toBeInTheDocument();
  });
});
