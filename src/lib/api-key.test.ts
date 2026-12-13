import { beforeEach, describe, expect, it } from "vitest";
import { getGeminiApiKey, removeGeminiApiKey, saveGeminiApiKey } from "./api-key";

describe("Gemini API key storage", () => {
  beforeEach(() => localStorage.clear());

  it("trims and stores the key in the current browser", () => {
    saveGeminiApiKey("  test-key  ");
    expect(getGeminiApiKey()).toBe("test-key");
  });

  it("requires a non-empty key", () => {
    expect(() => saveGeminiApiKey("  ")).toThrow("Enter a Gemini API key.");
  });

  it("removes a saved key", () => {
    saveGeminiApiKey("test-key");
    removeGeminiApiKey();
    expect(getGeminiApiKey()).toBe("");
  });
});
