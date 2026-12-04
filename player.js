"use strict";
document.addEventListener("DOMContentLoaded", () => {
  const byId = id => document.getElementById(id);
  const files = byId("files"), tracks = byId("tracks"), audio = byId("audio"), speed = byId("speed"), previous = byId("previous"), next = byId("next"), status = byId("player-status");
  const rewind = byId("rewind"), forward = byId("forward"), time = byId("playback-time"), state = byId("playback-state");
  const up = byId("queue-up"), down = byId("queue-down"), remove = byId("queue-remove"), clear = byId("queue-clear"), count = byId("queue-count"), notice = byId("resume-status"), remember = byId("remember-position"), forget = byId("forget-progress");
  const storageKey = "lisbook.audio.progress.v1", allowedSpeeds = [0.75, 1, 1.25, 1.5, 2];
  let playlist = [], index = -1, url = null, generation = 0, restorePending = false, lastWrite = 0;
  let storageAvailable = true;
  let history = { enabled: true, speed: 1, entries: [] };
  try {
    const stored = JSON.parse(localStorage.getItem(storageKey) || "null");
    if (stored && Array.isArray(stored.entries)) {
      history.enabled = stored.enabled !== false;
      history.speed = allowedSpeeds.includes(stored.speed) ? stored.speed : 1;
      history.entries = stored.entries.filter(e => e && typeof e.key === "string" && Number.isFinite(e.position) && e.position >= 0 && Number.isFinite(e.updated)).slice(0, 100);
    }
  } catch { storageAvailable = false; }
  remember.checked = storageAvailable && history.enabled;
  speed.value = String(remember.checked ? history.speed : 1);
  function persist() {
    if (!storageAvailable) return false;
    try { localStorage.setItem(storageKey, JSON.stringify(history)); return true; }
    catch { storageAvailable = false; remember.checked = false; notice.textContent = "Browser storage unavailable. Playback still works."; return false; }
  }
  function identity(file) { return JSON.stringify([file.name, file.size, file.lastModified]); }
  function saved(file) { return history.entries.find(e => e.key === identity(file)); }
  function savePosition(force = false, finished = false) {
    if (!remember.checked || !storageAvailable || restorePending || !url || !playlist[index] || audio.error || !Number.isFinite(audio.duration) || audio.duration <= 0 || !Number.isFinite(audio.currentTime)) return;
    const now = Date.now();
    if (!force && now - lastWrite < 3000) return;
    lastWrite = now;
    const key = identity(playlist[index]);
    const position = finished || audio.ended || audio.currentTime >= audio.duration ? 0 : Math.max(0, Math.min(audio.currentTime, audio.duration));
    history.entries = [{key, position, updated: now}, ...history.entries.filter(e => e.key !== key)].slice(0,100);
    history.speed = Number(speed.value);
    persist();
  }
  function formatTime(seconds) {
    const n = Number.isFinite(seconds) ? Math.max(0, Math.floor(seconds)) : 0;
    const h = Math.floor(n / 3600), m = Math.floor(n / 60) % 60, s = String(n % 60).padStart(2,"0");
    return h ? h + ":" + String(m).padStart(2,"0") + ":" + s : m + ":" + s;
  }
  function refreshTime() {
    const available = !!url && Number.isFinite(audio.duration) && audio.duration > 0 && !audio.error;
    rewind.disabled = forward.disabled = !available;
    time.textContent = formatTime(available ? audio.currentTime : 0) + " / " + formatTime(available ? audio.duration : 0);
  }
  function seekBy(delta) {
    if (!url || audio.error || !Number.isFinite(audio.duration) || audio.duration <= 0) return;
    audio.currentTime = Math.max(0, Math.min(audio.duration, audio.currentTime + delta)); refreshTime();
  }
  function setState(value) { if (state.textContent !== value) state.textContent = value; }
  function refreshQueue() {
    tracks.replaceChildren();
    playlist.forEach((f,i) => {
      const option = document.createElement("option"); option.value = String(i); option.textContent = (i + 1) + ". " + f.name; tracks.append(option);
    });
    tracks.disabled = !playlist.length; tracks.value = String(index);
    previous.disabled = up.disabled = index <= 0;
    next.disabled = down.disabled = index < 0 || index >= playlist.length - 1;
    remove.disabled = index < 0; clear.disabled = !playlist.length;
    count.textContent = playlist.length + (playlist.length === 1 ? " track" : " tracks");
  }
  function release() {
    generation++; restorePending = false;
    const old = url; url = null;
    audio.pause(); audio.removeAttribute("src"); audio.load(); if (old) URL.revokeObjectURL(old);
    refreshTime(); setState("Idle");
  }
  function select(i, play = false) {
    if (i < 0 || i >= playlist.length) return;
    if (i === index && url) return;
    savePosition(true); release(); index = i; refreshQueue();
    const file = playlist[i], entry = remember.checked ? saved(file) : null;
    const selectedGeneration = generation;
    restorePending = true; url = URL.createObjectURL(file); audio.src = url;
    setState("Loading"); audio.playbackRate = Number(speed.value); status.textContent = file.name;
    notice.textContent = storageAvailable ? "" : "Browser storage unavailable. Playback still works.";
    if (entry && entry.position > 0) notice.textContent = "Saved position found.";
    // Metadata handler restores only the currently selected file.
    const ready = () => {
      if (selectedGeneration !== generation || !url) return;
      if (entry && entry.position > 0 && Number.isFinite(audio.duration) && entry.position < audio.duration) {
        audio.currentTime = entry.position; notice.textContent = "Resumed at " + formatTime(entry.position) + ".";
      }
      restorePending = false; refreshTime(); if (audio.paused) setState("Ready");
      if (play) audio.play().catch(() => { if (selectedGeneration === generation) notice.textContent = "Press Play to continue."; });
    };
    audio.addEventListener("loadedmetadata", ready, {once:true});
  }
  function clearQueue(message) {
    savePosition(true); release(); playlist = []; index = -1; files.value = ""; refreshQueue();
    status.textContent = message; if (storageAvailable) notice.textContent = "";
  }
  files.addEventListener("change", () => {
    const selected = [...files.files], unique = new Set();
    const valid = selected.filter(f => {
      if (!f.type.startsWith("audio/") && !/\.(mp3|m4a|m4b|ogg|wav|flac|aac|opus)$/i.test(f.name)) return false;
      const key = identity(f); if (unique.has(key)) return false; unique.add(key); return true;
    });
    savePosition(true); release(); playlist = valid; index = -1; refreshQueue();
    if (!valid.length) { status.textContent = "No supported audio selected."; if (storageAvailable) notice.textContent = ""; return; }
    select(0);
    if (selected.length !== valid.length) notice.textContent = "Unsupported or duplicate files were skipped.";
  });
  function move(delta) {
    const target = index + delta;
    if (index < 0 || target < 0 || target >= playlist.length) return;
    [playlist[index], playlist[target]] = [playlist[target], playlist[index]]; index = target; refreshQueue();
  }
  up.addEventListener("click", () => move(-1)); down.addEventListener("click", () => move(1));
  remove.addEventListener("click", () => {
    if (index < 0) return;
    const old = index; savePosition(true); release(); playlist.splice(old,1); index = -1;
    if (playlist.length) select(Math.min(old,playlist.length-1)); else clearQueue("No audio selected.");
  });
  clear.addEventListener("click", () => clearQueue("No audio selected."));
  tracks.addEventListener("change", () => select(Number(tracks.value)));
  previous.addEventListener("click", () => select(index-1)); next.addEventListener("click", () => select(index+1));
  rewind.addEventListener("click", () => seekBy(-15)); forward.addEventListener("click", () => seekBy(30));
  speed.addEventListener("change", () => {
    audio.playbackRate = Number(speed.value);
    if (remember.checked) { history.speed = audio.playbackRate; persist(); }
  });
  remember.addEventListener("change", () => {
    if (!storageAvailable) { remember.checked = false; return; }
    history.enabled = remember.checked;
    if (!remember.checked) { history.entries = []; history.speed = 1; }
    persist(); notice.textContent = remember.checked ? "Local progress saving enabled." : "Local progress saving disabled and saved positions cleared.";
    if (remember.checked) savePosition(true);
  });
  forget.addEventListener("click", () => {
    history.entries = []; history.speed = 1; history.enabled = false; remember.checked = false;
    if (persist()) notice.textContent = "Saved progress cleared. Saving is off.";
  });
  for (const event of ["timeupdate","durationchange","loadedmetadata","emptied","seeked"]) audio.addEventListener(event, refreshTime);
  audio.addEventListener("timeupdate", () => savePosition());
  audio.addEventListener("seeked", () => savePosition(true));
  audio.addEventListener("playing", () => { if (url) setState("Playing"); });
  audio.addEventListener("waiting", () => { if (url && !audio.paused) setState("Buffering"); });
  audio.addEventListener("pause", () => { if (url && !audio.ended && audio.readyState >= 1 && !audio.error) { setState("Paused"); savePosition(true); } });
  audio.addEventListener("ended", () => { savePosition(true,true); if (index+1 < playlist.length) select(index+1,true); else if (url) setState("Ended"); });
  audio.addEventListener("error", () => { if (url) { restorePending = false; status.textContent = "This audio format may not be supported by your browser."; setState("Error"); refreshTime(); } });
  document.addEventListener("visibilitychange", () => { if (document.hidden) savePosition(true); });
  window.addEventListener("pagehide", event => { savePosition(true); if (!event.persisted) release(); else audio.pause(); });
  refreshQueue();
});
