const STORAGE_KEY = "voxdub-gemini-api-key";

export function getGeminiApiKey() {
  return window.localStorage.getItem(STORAGE_KEY)?.trim() ?? "";
}

export function saveGeminiApiKey(value: string) {
  const key = value.trim();
  if (!key) throw new Error("Enter a Gemini API key.");
  window.localStorage.setItem(STORAGE_KEY, key);
}

export function removeGeminiApiKey() {
  window.localStorage.removeItem(STORAGE_KEY);
}
