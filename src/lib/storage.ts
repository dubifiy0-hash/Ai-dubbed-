import { openDB, type DBSchema } from "idb";
import type { ExportRecord, LocalProject } from "./types";

interface VoxDubDB extends DBSchema {
  projects: {
    key: string;
    value: LocalProject;
    indexes: { "createdAt": number };
  };
  exports: {
    key: string;
    value: ExportRecord;
    indexes: { "createdAt": number };
  };
}

const database = openDB<VoxDubDB>("voxdub-local", 1, {
  upgrade(db) {
    const projects = db.createObjectStore("projects", { keyPath: "id" });
    projects.createIndex("createdAt", "createdAt");
    const exports = db.createObjectStore("exports", { keyPath: "id" });
    exports.createIndex("createdAt", "createdAt");
  },
});

export async function saveProject(project: LocalProject) {
  await (await database).put("projects", project);
}

export async function getProjects() {
  return (await database).getAllFromIndex("projects", "createdAt");
}

export async function getProject(id: string) {
  return (await database).get("projects", id);
}

export async function deleteProject(id: string) {
  await (await database).delete("projects", id);
}

export async function saveExport(record: ExportRecord) {
  await (await database).put("exports", record);
}

export async function getExports() {
  return (await database).getAllFromIndex("exports", "createdAt");
}

export async function getStorageEstimate() {
  if (!navigator.storage?.estimate) return null;
  return navigator.storage.estimate();
}
