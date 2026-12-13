import { getGeminiApiKey } from "./api-key";
import type { CaptionSegment, TranslationResult } from "./types";

export function hasGeminiApiKey() {
  return Boolean(getGeminiApiKey());
}

async function getGeminiClient() {
  const apiKey = getGeminiApiKey();
  if (!apiKey) throw new Error("Add your Gemini API key in Settings to use translation and voice generation.");
  const { GoogleGenAI } = await import("@google/genai");
  return new GoogleGenAI({ apiKey });
}

function bytesToBase64(bytes: Uint8Array) {
  let binary = "";
  const chunkSize = 0x8000;
  for (let offset = 0; offset < bytes.length; offset += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(offset, offset + chunkSize));
  }
  return btoa(binary);
}

function parseTranslation(raw: string): TranslationResult {
  const json = raw.match(/\{[\s\S]*\}/)?.[0];
  if (!json) {
    throw new Error("Gemini returned an unreadable translation. Please try again.");
  }
  let value: {
    sourceTranscript?: unknown;
    translatedText?: unknown;
    segments?: unknown;
  };
  try {
    value = JSON.parse(json) as typeof value;
  } catch {
    throw new Error("Gemini returned invalid translation data. Please try again.");
  }
  if (typeof value.translatedText !== "string" || typeof value.sourceTranscript !== "string") {
    throw new Error("Gemini returned an incomplete translation. Please try again.");
  }
  const segments: CaptionSegment[] = Array.isArray(value.segments)
    ? value.segments.flatMap((segment): CaptionSegment[] => {
        if (!segment || typeof segment !== "object") return [];
        const item = segment as Record<string, unknown>;
        if (
          typeof item.translatedText !== "string" ||
          typeof item.sourceText !== "string" ||
          typeof item.startSeconds !== "number" ||
          typeof item.endSeconds !== "number"
        ) {
          return [];
        }
        return [{
          sourceText: item.sourceText,
          translatedText: item.translatedText,
          startSeconds: Math.max(0, item.startSeconds),
          endSeconds: Math.max(item.startSeconds + 0.1, item.endSeconds),
        }];
      })
    : [];
  return {
    sourceTranscript: value.sourceTranscript,
    translatedText: value.translatedText,
    segments: segments.length
      ? segments
      : [{ sourceText: value.sourceTranscript, translatedText: value.translatedText, startSeconds: 0, endSeconds: 5 }],
  };
}

export async function translateForDubbing({
  text,
  media,
  sourceLanguage,
  targetLanguage,
  style,
}: {
  text?: string;
  media?: File;
  sourceLanguage: string;
  targetLanguage: string;
  style: string;
}): Promise<TranslationResult> {
  if (!text?.trim() && !media) throw new Error("Enter text or choose a video before translating.");
  if (media && media.size > 20 * 1024 * 1024) {
    throw new Error("Videos must be 20 MB or smaller for direct Gemini processing.");
  }

  const parts = [
    ...(media
      ? [{
          inlineData: {
            mimeType: media.type || "video/mp4",
            data: bytesToBase64(new Uint8Array(await media.arrayBuffer())),
          },
        }]
      : []),
    {
      text: [
        media ? "Transcribe and translate the spoken dialogue in this video." : "Translate this text for spoken dubbing.",
        `Source language: ${sourceLanguage === "auto" ? "detect automatically" : sourceLanguage}.`,
        `Target language: ${targetLanguage}. Delivery style: ${style}.`,
        "Return JSON only with sourceTranscript, translatedText, and segments.",
        "Each segment must have numeric startSeconds and endSeconds, sourceText, and translatedText. Keep segment times aligned with the media when possible.",
        `Source text: ${text?.trim() || "(transcribe from attached video)"}`,
      ].join("\n"),
    },
  ];
  const client = await getGeminiClient();
  const result = await client.models.generateContent({
    model: "gemini-2.5-flash",
    contents: [{ role: "user", parts }],
    config: { responseMimeType: "application/json", maxOutputTokens: 4096 },
  });
  return parseTranslation(result.text ?? "");
}

function decodeBase64(value: string) {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i += 1) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

function pcmToWav(pcm: Uint8Array, sampleRate = 24000) {
  const wav = new ArrayBuffer(44 + pcm.length);
  const view = new DataView(wav);
  const write = (offset: number, value: string) => {
    for (let i = 0; i < value.length; i += 1) view.setUint8(offset + i, value.charCodeAt(i));
  };
  write(0, "RIFF");
  view.setUint32(4, 36 + pcm.length, true);
  write(8, "WAVE");
  write(12, "fmt ");
  view.setUint32(16, 16, true);
  view.setUint16(20, 1, true);
  view.setUint16(22, 1, true);
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * 2, true);
  view.setUint16(32, 2, true);
  view.setUint16(34, 16, true);
  write(36, "data");
  view.setUint32(40, pcm.length, true);
  new Uint8Array(wav, 44).set(pcm);
  return new Blob([wav], { type: "audio/wav" });
}

export async function synthesizeSpeech(text: string, voiceName: string, style: string, languageCode: string) {
  if (!text.trim()) throw new Error("There is no translated text to speak.");
  const [{ Modality }, client] = await Promise.all([
    import("@google/genai"),
    getGeminiClient(),
  ]);
  const result = await client.models.generateContent({
    model: "gemini-3.1-flash-tts-preview",
    contents: `Read the following in a ${style.toLowerCase()} voice. Do not add any words: ${text}`,
    config: {
      responseModalities: [Modality.AUDIO],
      speechConfig: {
        languageCode,
        voiceConfig: { prebuiltVoiceConfig: { voiceName } },
      },
    },
  });
  const part = result.candidates?.[0]?.content?.parts?.find(
    (item) => item.inlineData?.data,
  );
  if (!part?.inlineData?.data) {
    throw new Error("Gemini did not return speech audio. Check the API key's model access and try again.");
  }
  const audio = decodeBase64(part.inlineData.data);
  const mimeType = part.inlineData.mimeType?.toLowerCase() ?? "audio/l16;rate=24000";
  if (mimeType.includes("wav")) return new Blob([audio], { type: "audio/wav" });
  const sampleRate = Number(mimeType.match(/rate=(\d+)/)?.[1] || 24000);
  return pcmToWav(audio, sampleRate);
}
