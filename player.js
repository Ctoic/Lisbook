"use strict";
document.addEventListener("DOMContentLoaded", () => {
  const files = document.getElementById("files"), tracks = document.getElementById("tracks"), audio = document.getElementById("audio"), speed = document.getElementById("speed"), previous = document.getElementById("previous"), next = document.getElementById("next"), status = document.getElementById("player-status");
  const rewind = document.getElementById("rewind"), forward = document.getElementById("forward"), time = document.getElementById("playback-time"), state = document.getElementById("playback-state");
  let playlist = [], index = -1, url = null;
  const formatTime = seconds => {
    const n = Number.isFinite(seconds) ? Math.max(0, Math.floor(seconds)) : 0;
    const hours = Math.floor(n / 3600), minutes = Math.floor(n / 60) % 60, secs = String(n % 60).padStart(2, "0");
    return hours ? hours + ":" + String(minutes).padStart(2, "0") + ":" + secs : minutes + ":" + secs;
  };
  function refreshTime() {
    const available = !!url && Number.isFinite(audio.duration) && audio.duration > 0 && !audio.error;
    rewind.disabled = forward.disabled = !available;
    time.textContent = formatTime(available ? audio.currentTime : 0) + " / " + formatTime(available ? audio.duration : 0);
  }
  function seekBy(delta) {
    if (!url || audio.error || !Number.isFinite(audio.duration) || audio.duration <= 0) return;
    audio.currentTime = Math.max(0, Math.min(audio.duration, audio.currentTime + delta));
    refreshTime();
  }
  function setState(value) { state.textContent = value; }
  rewind.addEventListener("click", () => seekBy(-15));
  forward.addEventListener("click", () => seekBy(30));
  for (const event of ["timeupdate", "durationchange", "loadedmetadata", "emptied", "seeked"]) audio.addEventListener(event, refreshTime);
  audio.addEventListener("loadedmetadata", () => { if (url && audio.paused) setState("Ready"); });
  audio.addEventListener("playing", () => { if (url) setState("Playing"); });
  audio.addEventListener("waiting", () => { if (url && !audio.paused) setState("Buffering"); });
  audio.addEventListener("pause", () => { if (url && !audio.ended && audio.readyState >= 1) setState("Paused"); });

  function release() { audio.pause(); audio.removeAttribute("src"); audio.load(); if (url) URL.revokeObjectURL(url); url = null; refreshTime(); setState("Idle"); }
  function select(i, play = false) {
    if (i < 0 || i >= playlist.length) return;
    release(); index = i; tracks.value = String(i);
    url = URL.createObjectURL(playlist[i]); audio.src = url; setState("Loading"); audio.playbackRate = Number(speed.value);
    previous.disabled = i === 0; next.disabled = i === playlist.length - 1; status.textContent = playlist[i].name;
    if (play) audio.play().catch(() => { status.textContent = "Press Play to continue."; });
  }
  files.addEventListener("change", () => {
    release(); playlist = [...files.files].filter(f => f.type.startsWith("audio/") || /\.(mp3|m4a|m4b|ogg|wav|flac|aac|opus)$/i.test(f.name)); index = -1; tracks.replaceChildren();
    playlist.forEach((f,i) => { const option = document.createElement("option"); option.value = String(i); option.textContent = f.name; tracks.append(option); });
    tracks.disabled = !playlist.length; previous.disabled = next.disabled = true;
    if (playlist.length) select(0); else status.textContent = "No supported audio selected.";
  });
  tracks.addEventListener("change", () => select(Number(tracks.value)));
  previous.addEventListener("click", () => select(index-1)); next.addEventListener("click", () => select(index+1));
  speed.addEventListener("change", () => { audio.playbackRate = Number(speed.value); });
  audio.addEventListener("ended", () => { if (index+1 < playlist.length) select(index+1,true); else if (url) setState("Ended"); });
  audio.addEventListener("error", () => { if (url) { status.textContent = "This audio format may not be supported by your browser."; setState("Error"); refreshTime(); } });
  window.addEventListener("pagehide", (event) => { if (!event.persisted) release(); else audio.pause(); });
});
