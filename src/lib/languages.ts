export type Language = {
  code: string;
  name: string;
  nativeName: string;
};

export const LANGUAGES: Language[] = [
  { code: "zh", name: "Chinese", nativeName: "中文" },
  { code: "ja", name: "Japanese", nativeName: "日本語" },
  { code: "ko", name: "Korean", nativeName: "한국어" },
  { code: "en", name: "English", nativeName: "English" },
  { code: "bn", name: "Bengali", nativeName: "বাংলা" },
  { code: "hi", name: "Hindi", nativeName: "हिन्दी" },
  { code: "fr", name: "French", nativeName: "Français" },
];

export const VOICES = [
  { name: "Kore", description: "Clear · Warm" },
  { name: "Puck", description: "Bright · Expressive" },
  { name: "Charon", description: "Deep · Steady" },
  { name: "Aoede", description: "Soft · Gentle" },
  { name: "Fenrir", description: "Bold · Energetic" },
] as const;

export const VOICE_STYLES = ["Natural", "Warm", "Energetic", "Calm", "Dramatic"] as const;
