import { describe, expect, it } from "vitest";
import { LANGUAGES } from "./languages";
import { createSrt } from "./exports";

describe("createSrt", () => {
  it("formats translated segments with millisecond timestamps", () => {
    expect(createSrt([
      {
        startSeconds: 1.25,
        endSeconds: 3.5,
        sourceText: "Hello",
        translatedText: "Bonjour",
      },
    ])).toBe("1\n00:00:01,250 --> 00:00:03,500\nBonjour");
  });

  it("returns an empty subtitle file for no segments", () => {
    expect(createSrt([])).toBe("");
  });
});

describe("language options", () => {
  it("includes the seven requested languages", () => {
    expect(LANGUAGES.map(({ code }) => code)).toEqual(["zh", "ja", "ko", "en", "bn", "hi", "fr"]);
  });
});
