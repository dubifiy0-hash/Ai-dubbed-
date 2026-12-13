# VoxDub Web

VoxDub Web is a browser-based AI video dubbing and text translation studio. It supports Chinese, Japanese, Korean, English, Bengali, Hindi, and French. The existing Android app remains in `app/` as a legacy project while the website becomes the primary product.

## Features

- Translate a script or video dialogue with Gemini, then generate speech with built-in Gemini voices.
- Preview video, listen to generated speech, choose a voice and delivery style, and run sequential batch jobs.
- Export the generated speech as WAV, translated captions as SRT, and video with the dubbed track as WebM in supported browsers.
- Save projects, videos, exports, and local usage history in IndexedDB on the current browser/device.
- Voice cloning is not included in this version. VoxDub has no media server; selected videos and text are sent directly from the browser to Google's Gemini API for processing.

## Run locally

1. Install Node.js 20 or newer.
2. Create a Gemini API key in [Google AI Studio](https://aistudio.google.com/app/apikey).
3. Run `npm install`, then `npm run dev`.
4. Open **Settings** in VoxDub and paste the key. It is saved in this browser's local storage.

The key is sent directly from the browser to Google's Gemini API; VoxDub does not receive it. Video and script content is also sent to Google for AI processing. A browser app cannot hide a user's key from that user or provide server-side protection. Do not store a key on a shared device. Gemini access is subject to Google's current model availability, free-tier quotas, and billing rules; "free" is not guaranteed by VoxDub. For a public multi-user deployment, add a protected backend with per-user authentication, provider-key handling, and rate limits instead of embedding an operator key.

## Browser and storage notes

- Video input is limited to 20 MB per file because this version sends media directly to Gemini.
- Video export uses browser `MediaRecorder` and produces WebM. It depends on browser codec support and available memory; recent Chrome or Edge is recommended for export. Large or long clips may fail on lower-memory devices.
- Projects and exports are local to the current browser profile. Clearing site data removes them, and they do not sync across devices.
- The usage dashboard reports local project/export counts and browser storage estimates. It is not a provider billing or quota dashboard.

## Commands

- `npm run dev` — start the local development server.
- `npm run test` — run focused unit tests.
- `npm run build` — type-check and build the production website.
- `npm run preview` — preview the production build locally.
