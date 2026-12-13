import { useEffect, useMemo, useRef, useState } from "react";
import {
  Activity,
  ArrowDownToLine,
  AudioLines,
  Check,
  ChevronDown,
  CircleHelp,
  Clapperboard,
  Clock3,
  FileAudio,
  FileText,
  Film,
  FolderOpen,
  Languages,
  LoaderCircle,
  Mic2,
  Play,
  Plus,
  Settings2,
  Sparkles,
  Trash2,
  Upload,
  Volume2,
  WandSparkles,
  X,
} from "lucide-react";
import { LANGUAGES, VOICES, VOICE_STYLES } from "./lib/languages";
import { translateForDubbing, synthesizeSpeech, hasGeminiApiKey } from "./lib/gemini";
import { removeGeminiApiKey, saveGeminiApiKey } from "./lib/api-key";
import { createSrt, downloadBlob, exportDubbedVideo } from "./lib/exports";
import {
  deleteProject,
  getExports,
  getProject,
  getProjects,
  getStorageEstimate,
  saveExport,
  saveProject,
} from "./lib/storage";
import type { ExportRecord, LocalProject } from "./lib/types";

type Screen = "studio" | "library" | "usage";
type InputMode = "video" | "text";

function prettySize(bytes: number) {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function displayDate(timestamp: number) {
  return new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(timestamp);
}

function makeId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`;
}

function App() {
  const [screen, setScreen] = useState<Screen>("studio");
  const [mode, setMode] = useState<InputMode>("video");
  const [files, setFiles] = useState<File[]>([]);
  const [activeFileIndex, setActiveFileIndex] = useState(0);
  const [sourceLanguage, setSourceLanguage] = useState("auto");
  const [targetLanguage, setTargetLanguage] = useState("fr");
  const [voiceName, setVoiceName] = useState<string>(VOICES[0].name);
  const [style, setStyle] = useState<string>(VOICE_STYLES[0]);
  const [script, setScript] = useState("");
  const [project, setProject] = useState<LocalProject | null>(null);
  const [projects, setProjects] = useState<LocalProject[]>([]);
  const [exports, setExports] = useState<ExportRecord[]>([]);
  const [busy, setBusy] = useState(false);
  const [sampleBusy, setSampleBusy] = useState(false);
  const [status, setStatus] = useState("");
  const [error, setError] = useState("");
  const [batchStatus, setBatchStatus] = useState("");
  const [storageUsed, setStorageUsed] = useState<number | null>(null);
  const [activeAudioUrl, setActiveAudioUrl] = useState("");
  const [sampleAudioUrl, setSampleAudioUrl] = useState("");
  const [apiKeyReady, setApiKeyReady] = useState(hasGeminiApiKey);
  const [apiKeyInput, setApiKeyInput] = useState("");
  const [settingsOpen, setSettingsOpen] = useState(false);
  const sourceVideoRef = useRef<HTMLVideoElement>(null);
  const resultVideoRef = useRef<HTMLVideoElement>(null);
  const dubAudioRef = useRef<HTMLAudioElement>(null);
  const sampleAudioRef = useRef<HTMLAudioElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const activeFile = files[activeFileIndex];
  const videoUrl = useMemo(() => activeFile ? URL.createObjectURL(activeFile) : "", [activeFile]);

  const refreshLocalData = async () => {
    try {
      const [savedProjects, savedExports, estimate] = await Promise.all([
        getProjects(),
        getExports(),
        getStorageEstimate(),
      ]);
      setProjects(savedProjects.reverse());
      setExports(savedExports.reverse());
      setStorageUsed(estimate?.usage ?? null);
    } catch (cause) {
      setError(cause instanceof Error ? `Local storage unavailable: ${cause.message}` : "Local storage unavailable.");
    }
  };

  useEffect(() => {
    void refreshLocalData();
  }, []);

  useEffect(() => () => {
    if (videoUrl) URL.revokeObjectURL(videoUrl);
  }, [videoUrl]);

  useEffect(() => () => {
    if (activeAudioUrl) URL.revokeObjectURL(activeAudioUrl);
  }, [activeAudioUrl]);

  useEffect(() => () => {
    if (sampleAudioUrl) URL.revokeObjectURL(sampleAudioUrl);
  }, [sampleAudioUrl]);

  const setCurrentAudio = (blob: Blob) => {
    setActiveAudioUrl((previous) => {
      if (previous) URL.revokeObjectURL(previous);
      return URL.createObjectURL(blob);
    });
  };

  const chooseFiles = (selected: FileList | null) => {
    if (!selected?.length) return;
    const videoFiles = Array.from(selected).filter((file) => file.type.startsWith("video/"));
    if (videoFiles.length !== selected.length) {
      setError("Choose video files only. You can also switch to Text translator to translate a script.");
    } else {
      setError("");
    }
    if (videoFiles.length) {
      setFiles(videoFiles);
      setActiveFileIndex(0);
      setProject(null);
      setStatus(`${videoFiles.length} video${videoFiles.length === 1 ? "" : "s"} ready`);
      setBatchStatus("");
    }
  };

  const translateOne = async (file?: File) => {
    const target = LANGUAGES.find((item) => item.code === targetLanguage) ?? LANGUAGES[0];
    const translated = await translateForDubbing({
      text: mode === "text" ? script : undefined,
      media: file,
      sourceLanguage: sourceLanguage === "auto"
        ? "detect automatically"
        : LANGUAGES.find((item) => item.code === sourceLanguage)?.name ?? sourceLanguage,
      targetLanguage: target.name,
      style,
    });
    const audioBlob = await synthesizeSpeech(translated.translatedText, voiceName, style, target.code);
    const record: LocalProject = {
      id: makeId(),
      name: file?.name ?? `Text translation ${new Date().toLocaleDateString()}`,
      createdAt: Date.now(),
      sourceLanguage,
      targetLanguage: target,
      sourceTranscript: translated.sourceTranscript,
      translatedText: translated.translatedText,
      segments: translated.segments,
      sourceVideo: file,
      audioBlob,
      voiceName,
      style,
      durationSeconds: sourceVideoRef.current?.duration || 0,
    };
    await saveProject(record);
    return record;
  };

  const startTranslation = async () => {
    if (!apiKeyReady) {
      setSettingsOpen(true);
      setError("Add your Gemini API key in Settings to start translating.");
      return;
    }
    if (mode === "video" && files.length === 0) {
      setError("Upload a video before starting.");
      return;
    }
    if (mode === "text" && !script.trim()) {
      setError("Type or paste text to translate.");
      return;
    }
    setBusy(true);
    setError("");
    setProject(null);
    try {
      if (mode === "text") {
        setStatus("Translating text and creating your voice track…");
        const result = await translateOne();
        setProject(result);
        setCurrentAudio(result.audioBlob);
        setBatchStatus("");
        setStatus("Translation and voice track are ready");
      } else {
        const completed: LocalProject[] = [];
        const failed: string[] = [];
        for (let index = 0; index < files.length; index += 1) {
          setActiveFileIndex(index);
          setBatchStatus(`Processing ${index + 1} of ${files.length}: ${files[index].name}`);
          try {
            const result = await translateOne(files[index]);
            completed.push(result);
            setProject(result);
            setCurrentAudio(result.audioBlob);
          } catch (cause) {
            failed.push(`${files[index].name}: ${cause instanceof Error ? cause.message : "processing failed"}`);
          }
        }
        if (completed.length) {
          setStatus(`${completed.length} video${completed.length === 1 ? "" : "s"} translated`);
        }
        setBatchStatus(failed.length ? `Could not process: ${failed.join(" · ")}` : `${completed.length} of ${files.length} completed`);
        if (failed.length && !completed.length) setError(failed.join(" · "));
      }
      await refreshLocalData();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Translation failed. Please try again.");
      setStatus("");
    } finally {
      setBusy(false);
    }
  };

  const playVoiceSample = async () => {
    if (!apiKeyReady) {
      setSettingsOpen(true);
      setError("Add your Gemini API key in Settings to enable voice samples.");
      return;
    }
    setSampleBusy(true);
    setError("");
    try {
      const samples: Record<string, string> = {
        zh: "你好，欢迎来到 VoxDub。",
        ja: "こんにちは、VoxDubへようこそ。",
        ko: "안녕하세요, VoxDub에 오신 것을 환영합니다.",
        en: "Hello, and welcome to VoxDub.",
        bn: "হ্যালো, VoxDub-এ আপনাকে স্বাগতম।",
        hi: "नमस्ते, VoxDub में आपका स्वागत है।",
        fr: "Bonjour et bienvenue sur VoxDub.",
      };
      const blob = await synthesizeSpeech(samples[targetLanguage] ?? samples.en, voiceName, style, targetLanguage);
      setSampleAudioUrl((previous) => {
        if (previous) URL.revokeObjectURL(previous);
        return URL.createObjectURL(blob);
      });
      window.setTimeout(() => {
        void sampleAudioRef.current?.play();
      }, 50);
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not generate the voice sample.");
    } finally {
      setSampleBusy(false);
    }
  };

  const logExport = async (record: LocalProject, blob: Blob, format: ExportRecord["format"]) => {
    const entry: ExportRecord = {
      id: makeId(),
      projectId: record.id,
      projectName: record.name,
      format,
      createdAt: Date.now(),
      byteLength: blob.size,
      blob,
    };
    await saveExport(entry);
    await refreshLocalData();
  };

  const exportAudio = async (record: LocalProject) => {
    downloadBlob(record.audioBlob, `${record.name.replace(/\.[^.]+$/, "")}-dub.wav`);
    await logExport(record, record.audioBlob, "wav");
  };

  const exportSubtitles = async (record: LocalProject) => {
    const blob = new Blob([createSrt(record.segments)], { type: "text/plain;charset=utf-8" });
    downloadBlob(blob, `${record.name.replace(/\.[^.]+$/, "")}-${record.targetLanguage.code}.srt`);
    await logExport(record, blob, "srt");
  };

  const exportVideo = async (record: LocalProject) => {
    if (!resultVideoRef.current) {
      setError("Open the video in the preview before exporting its dubbed version.");
      return;
    }
    setError("");
    setStatus("Rendering dubbed video in your browser…");
    try {
      const blob = await exportDubbedVideo(resultVideoRef.current, record.audioBlob);
      downloadBlob(blob, `${record.name.replace(/\.[^.]+$/, "")}-dub.webm`);
      await logExport(record, blob, "webm");
      setStatus("Dubbed video exported");
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "Could not export the video.");
      setStatus("");
    }
  };

  const playSynchronizedPreview = async () => {
    if (!resultVideoRef.current || !dubAudioRef.current) return;
    const video = resultVideoRef.current;
    const audio = dubAudioRef.current;
    if (!video.paused || !audio.paused) {
      video.pause();
      audio.pause();
      video.muted = false;
      return;
    }

    const stop = () => {
      video.removeEventListener("ended", stop);
      video.removeEventListener("pause", stop);
      audio.removeEventListener("ended", stop);
      audio.removeEventListener("pause", stop);
      video.muted = false;
      if (!video.paused) video.pause();
      if (!audio.paused) audio.pause();
    };
    video.addEventListener("ended", stop);
    video.addEventListener("pause", stop);
    audio.addEventListener("ended", stop);
    audio.addEventListener("pause", stop);
    video.muted = true;
    video.currentTime = 0;
    audio.currentTime = 0;
    try {
      await Promise.all([video.play(), audio.play()]);
    } catch (cause) {
      stop();
      setError(cause instanceof Error ? `Could not start synchronized preview: ${cause.message}` : "Could not start synchronized preview.");
    }
  };

  const openProject = async (id: string) => {
    const stored = await getProject(id);
    if (!stored) return;
    setProject(stored);
    setFiles(stored.sourceVideo ? [new File([stored.sourceVideo], stored.name, { type: stored.sourceVideo.type })] : []);
    setActiveFileIndex(0);
    setMode(stored.sourceVideo ? "video" : "text");
    setTargetLanguage(stored.targetLanguage.code);
    setSourceLanguage(stored.sourceLanguage);
    setCurrentAudio(stored.audioBlob);
    setScreen("studio");
    setStatus("Saved project opened");
    setError("");
  };

  const removeProject = async (id: string) => {
    await deleteProject(id);
    await refreshLocalData();
    if (project?.id === id) setProject(null);
  };

  const stats = {
    projects: projects.length,
    exports: exports.length,
    minutes: Math.round(projects.reduce((sum, item) => sum + item.durationSeconds, 0) / 60),
  };

  const downloadExport = (record: ExportRecord) => {
    downloadBlob(record.blob, `${record.projectName.replace(/\.[^.]+$/, "")}-export.${record.format}`);
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark"><AudioLines size={21} strokeWidth={2.5} /></div>
          <div><strong>voxdub</strong><span>CREATOR STUDIO</span></div>
        </div>
        <div className="workspace-label">WORKSPACE</div>
        <nav className="main-nav" aria-label="Main navigation">
          <button className={screen === "studio" ? "nav-item active" : "nav-item"} onClick={() => setScreen("studio")}>
            <Clapperboard size={18} /> Studio <span className="nav-shortcut">⌘1</span>
          </button>
          <button className={screen === "library" ? "nav-item active" : "nav-item"} onClick={() => setScreen("library")}>
            <FolderOpen size={18} /> My projects
          </button>
          <button className={screen === "usage" ? "nav-item active" : "nav-item"} onClick={() => setScreen("usage")}>
            <Activity size={18} /> Usage
          </button>
        </nav>
        <div className="sidebar-bottom">
          <div className="storage-card">
            <div className="storage-title"><span>Local storage</span><CircleHelp size={14} /></div>
            <div className="storage-value">{storageUsed === null ? "On this device" : prettySize(storageUsed)}</div>
            <div className="storage-track"><i /></div>
            <p>Your media stays in this browser.</p>
          </div>
          <button className="profile-button"><div className="avatar">V</div><span><b>VoxDub creator</b><small>Local workspace</small></span><ChevronDown size={16} /></button>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div className="breadcrumb"><span>Workspace</span><b>/</b><strong>{screen === "studio" ? "Studio" : screen === "library" ? "My projects" : "Usage overview"}</strong></div>
          <div className="topbar-right">
            <span className={apiKeyReady ? "connection-pill connected" : "connection-pill"}><i />{apiKeyReady ? "AI connected" : "AI setup needed"}</span>
            <button className="icon-button" title="Settings" onClick={() => { setApiKeyInput(""); setSettingsOpen(true); }}><Settings2 size={18} /></button>
            <div className="avatar small">V</div>
          </div>
        </header>

        {screen === "studio" && (
          <div className="content studio-content">
            <div className="page-heading">
              <div><div className="eyebrow"><Sparkles size={14} /> AI-POWERED LOCALIZATION</div><h1>Make every story <em>sound at home.</em></h1><p>Translate, voice, and preview your content in a few clicks.</p></div>
              <div className="heading-tag"><span className="live-dot" /> Workspace ready</div>
            </div>

            {!apiKeyReady && (
              <div className="setup-notice">
                <CircleHelp size={18} />
                <div><strong>Connect Gemini to start creating</strong><span>Add a Gemini API key in Settings. It stays in this browser and is sent directly to Google for AI requests.</span></div>
                <button onClick={() => { setApiKeyInput(""); setSettingsOpen(true); }}>Add API key</button>
              </div>
            )}

            <div className="studio-grid">
              <section className="panel editor-panel">
                <div className="panel-top">
                  <div className="mode-tabs" role="tablist">
                    <button className={mode === "video" ? "mode-tab selected" : "mode-tab"} onClick={() => { setMode("video"); setError(""); }}> <Film size={16} /> Video dubbing</button>
                    <button className={mode === "text" ? "mode-tab selected" : "mode-tab"} onClick={() => { setMode("text"); setError(""); }}> <Languages size={16} /> Text translator</button>
                  </div>
                  <button className="quiet-button" onClick={() => { setFiles([]); setProject(null); setScript(""); setError(""); setStatus(""); }}><Plus size={15} /> New</button>
                </div>
                <div className="editor-body">
                  <div className="section-title"><span>01</span><div><h2>{mode === "video" ? "Add your video" : "Add your script"}</h2><p>{mode === "video" ? "Drop in a clip to translate and dub." : "Paste text to translate and create a voice track."}</p></div></div>
                  {mode === "video" ? (
                    <>
                      {!files.length ? (
                        <button className="upload-zone" onClick={() => fileInputRef.current?.click()} onDragOver={(event) => event.preventDefault()} onDrop={(event) => { event.preventDefault(); chooseFiles(event.dataTransfer.files); }}>
                          <span className="upload-icon"><Upload size={19} /></span><strong>Drop your video here, or <u>browse</u></strong><small>MP4, MOV, WebM · Up to 20 MB per clip</small>                          <span className="upload-privacy"><Check size={13} /> Saved locally · video sent directly to Google for AI processing</span>
                        </button>
                      ) : (
                        <div className="video-workspace">
                          <div className="video-stage">
                            <video key={videoUrl} ref={sourceVideoRef} src={videoUrl} controls playsInline />
                            {!project && <span className="video-overlay-badge"><Film size={13} /> ORIGINAL VIDEO</span>}
                            {project && <button className="preview-dub-button" onClick={() => void playSynchronizedPreview()}><Play size={14} fill="currentColor" /> Preview with dub</button>}
                          </div>
                          {files.length > 1 && <div className="batch-files">{files.map((file, index) => <button className={index === activeFileIndex ? "batch-file current" : "batch-file"} key={`${file.name}-${index}`} onClick={() => setActiveFileIndex(index)}><Film size={13} /><span>{file.name}</span><small>{index < activeFileIndex ? <Check size={13} /> : index + 1}</small></button>)}</div>}
                          <button className="replace-file" onClick={() => fileInputRef.current?.click()}><Upload size={14} /> Add or replace videos <span>{files.length > 1 ? `${files.length} selected` : files[0].name}</span></button>
                        </div>
                      )}
                      <input ref={fileInputRef} className="visually-hidden" type="file" accept="video/*" multiple onChange={(event) => { chooseFiles(event.target.files); event.currentTarget.value = ""; }} />
                    </>
                  ) : (
                    <div className="script-area-wrap"><textarea className="script-area" value={script} onChange={(event) => setScript(event.target.value)} placeholder="Paste or type the text you want to translate and dub…" maxLength={12000} /><span>{script.length.toLocaleString()} / 12,000</span></div>
                  )}

                  <div className="section-title language-title"><span>02</span><div><h2>Choose your languages</h2><p>Pick a source and target language for your dub.</p></div></div>
                  <div className="language-row">
                    <label className="select-field"><span>FROM</span><select value={sourceLanguage} onChange={(event) => setSourceLanguage(event.target.value)}><option value="auto">Auto-detect</option>{LANGUAGES.map((language) => <option value={language.code} key={language.code}>{language.name} · {language.nativeName}</option>)}</select><ChevronDown size={15} /></label>
                    <div className="language-arrow"><Languages size={17} /></div>
                    <label className="select-field"><span>TO</span><select value={targetLanguage} onChange={(event) => setTargetLanguage(event.target.value)}>{LANGUAGES.map((language) => <option value={language.code} key={language.code}>{language.name} · {language.nativeName}</option>)}</select><ChevronDown size={15} /></label>
                  </div>

                  <div className="section-title voice-title"><span>03</span><div><h2>Shape your voice</h2><p>Choose a voice and delivery style.</p></div><span className="clone-soon">VOICE CLONING · LATER</span></div>
                  <div className="voice-controls">
                    <label className="voice-select"><span className="voice-avatar"><Mic2 size={16} /></span><span className="voice-text"><small>AI VOICE</small><select value={voiceName} onChange={(event) => setVoiceName(event.target.value)}>{VOICES.map((voice) => <option value={voice.name} key={voice.name}>{voice.name} — {voice.description}</option>)}</select></span><ChevronDown size={15} /></label>
                    <label className="style-select"><span>STYLE</span><select value={style} onChange={(event) => setStyle(event.target.value)}>{VOICE_STYLES.map((voiceStyle) => <option key={voiceStyle}>{voiceStyle}</option>)}</select><ChevronDown size={15} /></label>
                    <button className="sample-button" disabled={sampleBusy} onClick={() => void playVoiceSample()}>{sampleBusy ? <LoaderCircle className="spin" size={15} /> : <Volume2 size={15} />} Preview voice</button>
                  </div>
                  {sampleAudioUrl && <audio ref={sampleAudioRef} className="visually-hidden" src={sampleAudioUrl} />}

                  {error && <div className="error-message" role="alert"><X size={15} />{error}</div>}
                  {(status || batchStatus) && <div className="status-message"><span className={busy ? "status-spinner" : "status-check"}>{busy ? <LoaderCircle className="spin" size={15} /> : <Check size={15} />}</span><span>{batchStatus || status}</span></div>}
                  <button className="primary-button translate-button" disabled={busy} onClick={() => void startTranslation()}>{busy ? <LoaderCircle className="spin" size={17} /> : <WandSparkles size={17} />}{busy ? "Working on your dub…" : mode === "video" && files.length > 1 ? `Translate ${files.length} videos` : "Translate & create dub"}<span>→</span></button>
                  <p className="free-note"><Sparkles size={13} /> Runs on Gemini AI · Provider free-tier limits apply</p>
                </div>
              </section>

              <section className="panel preview-panel">
                <div className="preview-heading"><div><div className="panel-kicker">YOUR OUTPUT</div><h2>{project ? "Dub preview" : "Preview & export"}</h2></div><span className="preview-state">{project ? <><i className="live-dot" /> READY</> : <><Clock3 size={13} /> WAITING</>}</span></div>
                {project ? (
                  <div className="result-content">
                    {project.sourceVideo && <div className="result-video"><video ref={resultVideoRef} key={videoUrl} src={videoUrl} controls playsInline /></div>}
                    <div className="result-file"><div className="file-icon"><FileAudio size={19} /></div><div className="file-details"><strong>{project.name.replace(/\.[^.]+$/, "")} · {project.targetLanguage.name}</strong><span>{project.voiceName} · {project.style} · {prettySize(project.audioBlob.size)}</span></div><button className="round-play" aria-label="Play generated audio" onClick={() => { if (dubAudioRef.current?.paused) void dubAudioRef.current.play(); else dubAudioRef.current?.pause(); }}><Play size={15} fill="currentColor" /></button></div>
                    <audio ref={dubAudioRef} className="audio-player" src={activeAudioUrl} controls />
                    <div className="transcript-card"><div className="transcript-heading"><span><Languages size={14} /> TRANSLATION</span><span>{project.segments.length} segments</span></div><p>{project.translatedText}</p><small>Source: {project.sourceTranscript}</small></div>
                    <div className="export-actions"><button onClick={() => void exportAudio(project)}><FileAudio size={15} /> Audio</button><button onClick={() => void exportSubtitles(project)}><FileText size={15} /> SRT</button>{project.sourceVideo && <button onClick={() => void exportVideo(project)}><ArrowDownToLine size={15} /> Video</button>}</div>
                  </div>
                ) : (
                  <div className="empty-preview">
                    <div className="preview-visual"><div className="preview-orbit orbit-one" /><div className="preview-orbit orbit-two" /><div className="preview-center"><AudioLines size={28} /></div><span className="preview-wave wave-a"><i /><i /><i /><i /><i /></span><span className="preview-wave wave-b"><i /><i /><i /><i /></span></div>
                    <strong>Your dub will appear here</strong><p>Upload a video or add a script<br />to see your translated voice.</p><div className="preview-placeholder"><span>00:00</span><div><i /></div><span>--:--</span></div>
                    <div className="preview-checklist"><span><Check size={13} /> Natural-sounding AI voices</span><span><Check size={13} /> Translated subtitles</span><span><Check size={13} /> Exportable results</span></div>
                  </div>
                )}
                <div className="preview-foot"><span><span className="green-dot" /> Projects saved on this device</span><button onClick={() => setError("Gemini model quotas and pricing are controlled by Google AI Studio. Check your API key's current limits there.")}><CircleHelp size={14} /> About free usage</button></div>
              </section>
            </div>
          </div>
        )}

        {screen === "library" && (
          <div className="content library-content">
            <div className="page-heading"><div><div className="eyebrow"><FolderOpen size={14} /> YOUR WORKSPACE</div><h1>My <em>projects.</em></h1><p>Your saved translations live in this browser on this device.</p></div><button className="primary-button compact" onClick={() => setScreen("studio")}><Plus size={16} /> New project</button></div>
            <section className="panel table-panel">
              <div className="table-heading"><div><h2>Saved projects</h2><p>{projects.length} project{projects.length === 1 ? "" : "s"} saved locally</p></div><span className="local-badge"><span className="green-dot" /> LOCAL LIBRARY</span></div>
              {projects.length ? <div className="table-scroll"><table><thead><tr><th>PROJECT</th><th>TARGET</th><th>VOICE</th><th>CREATED</th><th>SIZE</th><th /></tr></thead><tbody>{projects.map((item) => <tr key={item.id}><td><button className="project-name" onClick={() => void openProject(item.id)}><span className="table-icon">{item.sourceVideo ? <Film size={17} /> : <FileText size={17} />}</span><span><b>{item.name}</b><small>{item.sourceVideo ? "Video dubbing" : "Text translation"}</small></span></button></td><td>{item.targetLanguage.name}</td><td>{item.voiceName}</td><td>{displayDate(item.createdAt)}</td><td>{prettySize(item.audioBlob.size + (item.sourceVideo?.size ?? 0))}</td><td><button className="delete-button" title="Delete project" onClick={() => void removeProject(item.id)}><Trash2 size={15} /></button></td></tr>)}</tbody></table></div> : <div className="table-empty"><FolderOpen size={29} /><strong>No saved projects yet</strong><span>Translate a video or script and your work will appear here.</span><button className="quiet-button" onClick={() => setScreen("studio")}><Plus size={15} /> Start a project</button></div>}
            </section>
            <section className="panel table-panel export-history">
              <div className="table-heading"><div><h2>Export history</h2><p>Previously exported files can be downloaded again.</p></div></div>
              {exports.length ? <div className="table-scroll"><table><thead><tr><th>FILE</th><th>FORMAT</th><th>EXPORTED</th><th>SIZE</th><th /></tr></thead><tbody>{exports.map((entry) => <tr key={entry.id}><td><span className="file-cell"><FileAudio size={16} />{entry.projectName}</span></td><td><span className="format-badge">{entry.format.toUpperCase()}</span></td><td>{displayDate(entry.createdAt)}</td><td>{prettySize(entry.byteLength)}</td><td><button className="download-button" onClick={() => downloadExport(entry)}><ArrowDownToLine size={14} /> Download</button></td></tr>)}</tbody></table></div> : <div className="table-empty short"><FileText size={24} /><span>Exported audio, video, and SRT files will be listed here.</span></div>}
            </section>
          </div>
        )}

        {screen === "usage" && (
          <div className="content usage-content">
            <div className="page-heading"><div><div className="eyebrow"><Activity size={14} /> YOUR ACTIVITY</div><h1>Usage <em>overview.</em></h1><p>Track this browser’s locally saved work and exports.</p></div><span className="local-badge"><span className="green-dot" /> PRIVATE TO THIS DEVICE</span></div>
            <div className="stats-grid">
              <div className="stat-card"><span>Projects created</span><strong>{stats.projects}</strong><small><Clapperboard size={14} /> Saved in your local library</small></div>
              <div className="stat-card"><span>Exports created</span><strong>{stats.exports}</strong><small><ArrowDownToLine size={14} /> Audio, video, and subtitles</small></div>
              <div className="stat-card"><span>Video minutes</span><strong>{stats.minutes}</strong><small><Clock3 size={14} /> Estimated from imported clips</small></div>
              <div className="stat-card"><span>Local storage used</span><strong>{storageUsed === null ? "—" : prettySize(storageUsed)}</strong><small><FolderOpen size={14} /> Browser storage estimate</small></div>
            </div>
            <section className="panel table-panel usage-table"><div className="table-heading"><div><h2>Recent activity</h2><p>Usage data is stored locally and does not sync across devices.</p></div></div>{projects.length ? <div className="table-scroll"><table><thead><tr><th>PROJECT</th><th>LANGUAGE</th><th>VOICE</th><th>DATE</th></tr></thead><tbody>{projects.slice(0, 8).map((item) => <tr key={item.id}><td>{item.name}</td><td>{item.targetLanguage.name}</td><td>{item.voiceName}</td><td>{displayDate(item.createdAt)}</td></tr>)}</tbody></table></div> : <div className="table-empty short"><Activity size={24} /><span>Activity appears here after your first translation.</span></div>}</section>
            <div className="usage-note"><CircleHelp size={16} /><span><b>AI provider usage is separate.</b> Gemini quota and any charges are managed in your Google AI Studio account. VoxDub does not collect usage analytics or charge you.</span></div>
          </div>
        )}
      </main>
      {settingsOpen && (
        <div className="modal-backdrop" role="presentation" onMouseDown={(event) => { if (event.target === event.currentTarget) setSettingsOpen(false); }}>
          <section className="settings-modal" role="dialog" aria-modal="true" aria-labelledby="settings-title">
            <button className="modal-close" aria-label="Close settings" onClick={() => setSettingsOpen(false)}><X size={17} /></button>
            <div className="eyebrow"><Settings2 size={14} /> AI CONNECTION</div>
            <h2 id="settings-title">Connect Gemini</h2>
            <p>Use a Gemini API key from Google AI Studio. Your key is stored in this browser and sent directly to Google, not to a VoxDub server.</p>
            <label className="api-key-label" htmlFor="gemini-key">Gemini API key</label>
            <input id="gemini-key" type="password" autoComplete="off" value={apiKeyInput} onChange={(event) => setApiKeyInput(event.target.value)} placeholder={apiKeyReady ? "Key saved on this device" : "Paste your API key"} />
            <a href="https://aistudio.google.com/app/apikey" target="_blank" rel="noreferrer">Get a Gemini API key ↗</a>
            <div className="modal-security"><CircleHelp size={15} /><span>Use your own key. Provider quotas and any charges are controlled by Google. Avoid saving a key on a shared device.</span></div>
            <div className="modal-actions">{apiKeyReady && <button className="remove-key" onClick={() => { removeGeminiApiKey(); setApiKeyReady(false); setApiKeyInput(""); }}>Remove saved key</button>}<button className="primary-button compact" onClick={() => { try { saveGeminiApiKey(apiKeyInput); setApiKeyReady(true); setApiKeyInput(""); setSettingsOpen(false); setError(""); } catch (cause) { setError(cause instanceof Error ? cause.message : "Could not save API key."); } }}>Save key</button></div>
          </section>
        </div>
      )}
      <div className="screen-reader-only" aria-live="polite">{status} {error}</div>
    </div>
  );
}

export default App;
