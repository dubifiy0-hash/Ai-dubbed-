import type { Language } from "./languages";

export type CaptionSegment = {
  startSeconds: number;
  endSeconds: number;
  sourceText: string;
  translatedText: string;
};

export type TranslationResult = {
  sourceTranscript: string;
  translatedText: string;
  segments: CaptionSegment[];
};

export type LocalProject = {
  id: string;
  name: string;
  createdAt: number;
  sourceLanguage: string;
  targetLanguage: Language;
  sourceTranscript: string;
  translatedText: string;
  segments: CaptionSegment[];
  sourceVideo?: Blob;
  audioBlob: Blob;
  voiceName: string;
  style: string;
  durationSeconds: number;
};

export type ExportRecord = {
  id: string;
  projectId: string;
  projectName: string;
  format: "webm" | "wav" | "srt";
  createdAt: number;
  byteLength: number;
  blob: Blob;
};
