import type { CaptionSegment } from "./types";

function srtTime(seconds: number) {
  const safe = Math.max(0, seconds);
  const hours = Math.floor(safe / 3600);
  const minutes = Math.floor((safe % 3600) / 60);
  const secs = Math.floor(safe % 60);
  const millis = Math.floor((safe - Math.floor(safe)) * 1000);
  return `${String(hours).padStart(2, "0")}:${String(minutes).padStart(2, "0")}:${String(secs).padStart(2, "0")},${String(millis).padStart(3, "0")}`;
}

export function createSrt(segments: CaptionSegment[]) {
  return segments.map((segment, index) => [
    String(index + 1),
    `${srtTime(segment.startSeconds)} --> ${srtTime(segment.endSeconds)}`,
    segment.translatedText,
  ].join("\n")).join("\n\n");
}

export function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = filename;
  anchor.click();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function exportDubbedVideo(video: HTMLVideoElement, audio: Blob) {
  const capturableVideo = video as HTMLVideoElement & { captureStream?: () => MediaStream };
  if (!capturableVideo.captureStream || !("MediaRecorder" in window)) {
    throw new Error("This browser cannot combine video and audio for export. Try a recent Chrome or Edge browser.");
  }
  const audioContext = new AudioContext();
  await audioContext.resume();
  const buffer = await audioContext.decodeAudioData(await audio.arrayBuffer());
  const source = audioContext.createBufferSource();
  source.buffer = buffer;
  const destination = audioContext.createMediaStreamDestination();
  source.connect(destination);
  const videoStream = capturableVideo.captureStream.call(video);
  const stream = new MediaStream([
    ...videoStream.getVideoTracks(),
    ...destination.stream.getAudioTracks(),
  ]);
  const mimeType = ["video/webm;codecs=vp9,opus", "video/webm"].find((type) =>
    MediaRecorder.isTypeSupported(type),
  );
  if (!mimeType) throw new Error("WebM export is not supported by this browser.");
  const recorder = new MediaRecorder(stream, { mimeType });
  const chunks: BlobPart[] = [];
  const completed = new Promise<Blob>((resolve, reject) => {
    recorder.ondataavailable = (event) => {
      if (event.data.size) chunks.push(event.data);
    };
    recorder.onerror = () => reject(new Error("The browser could not record the dubbed video."));
    recorder.onstop = () => resolve(new Blob(chunks, { type: mimeType }));
  });
  const stopRecording = () => {
    if (recorder.state !== "inactive") recorder.stop();
  };
  video.addEventListener("ended", stopRecording, { once: true });
  video.addEventListener("pause", stopRecording, { once: true });
  video.pause();
  video.currentTime = 0;
  recorder.start();
  try {
    await video.play();
    source.start();
    await completed;
  } finally {
    stopRecording();
    video.removeEventListener("ended", stopRecording);
    video.removeEventListener("pause", stopRecording);
    source.disconnect();
    videoStream.getTracks().forEach((track: MediaStreamTrack) => track.stop());
    destination.stream.getTracks().forEach((track: MediaStreamTrack) => track.stop());
    await audioContext.close();
  }
  return new Blob(chunks, { type: mimeType });
}
