"use strict";
document.addEventListener("DOMContentLoaded", () => {
  const files = document.getElementById("files"), tracks = document.getElementById("tracks"), audio = document.getElementById("audio"), speed = document.getElementById("speed"), previous = document.getElementById("previous"), next = document.getElementById("next"), status = document.getElementById("player-status");
  let playlist = [], index = -1, url = null;
  function release() { audio.pause(); audio.removeAttribute("src"); audio.load(); if (url) URL.revokeObjectURL(url); url = null; }
  function select(i, play = false) {
    if (i < 0 || i >= playlist.length) return;
    release(); index = i; tracks.value = String(i);
    url = URL.createObjectURL(playlist[i]); audio.src = url; audio.playbackRate = Number(speed.value);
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
  audio.addEventListener("ended", () => { if (index+1 < playlist.length) select(index+1,true); });
  audio.addEventListener("error", () => { if (url) status.textContent = "This audio format may not be supported by your browser."; });
  window.addEventListener("pagehide", (event) => { if (!event.persisted) release(); else audio.pause(); });
});
