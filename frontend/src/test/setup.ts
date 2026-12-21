import "@testing-library/jest-dom/vitest";

// jsdom does not scroll; the router's scroll restoration calls this on every page change.
window.scrollTo = () => {};
