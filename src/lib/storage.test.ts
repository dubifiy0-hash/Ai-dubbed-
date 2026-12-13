// @vitest-environment node

import { describe, expect, it } from "vitest";
import { deleteProject, getExports, getProject, getProjects, saveExport, saveProject } from "./storage";
import type { ExportRecord, LocalProject } from "./types";

const project: LocalProject = {
  id: "storage-test-project",
  name: "sample.mp4",
  createdAt: 1,
  sourceLanguage: "auto",
  targetLanguage: { code: "fr", name: "French", nativeName: "Français" },
  sourceTranscript: "Hello",
  translatedText: "Bonjour",
  segments: [{ startSeconds: 0, endSeconds: 2, sourceText: "Hello", translatedText: "Bonjour" }],
  sourceVideo: new Blob(["video"], { type: "video/mp4" }),
  audioBlob: new Blob(["audio"], { type: "audio/wav" }),
  voiceName: "Kore",
  style: "Natural",
  durationSeconds: 2,
};

describe("local project storage", () => {
  it("saves, lists, reads, and deletes projects in IndexedDB", async () => {
    await saveProject(project);

    expect(await getProject(project.id)).toEqual(project);
    expect(await getProjects()).toContainEqual(project);

    await deleteProject(project.id);
    expect(await getProject(project.id)).toBeUndefined();
  });

  it("persists exported files for the history table", async () => {
    const record: ExportRecord = {
      id: "storage-test-export",
      projectId: project.id,
      projectName: project.name,
      format: "srt",
      createdAt: 2,
      byteLength: 10,
      blob: new Blob(["subtitle"], { type: "text/plain" }),
    };
    await saveExport(record);

    expect(await getExports()).toContainEqual(record);
  });
});
