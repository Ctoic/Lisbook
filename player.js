"use strict";
document.addEventListener("DOMContentLoaded", () => {
  const tr=window.LisbookI18n.t;
  const byId = id => document.getElementById(id);
  const files = byId("files"), tracks = byId("tracks"), audio = byId("audio"), speed = byId("speed"), previous = byId("previous"), next = byId("next"), status = byId("player-status");
  const rewind = byId("rewind"), forward = byId("forward"), elapsed = byId("player-elapsed"), duration = byId("player-duration"), state = byId("playback-state");
  const up = byId("queue-up"), down = byId("queue-down"), remove = byId("queue-remove"), clear = byId("queue-clear"), count = byId("queue-count"), notice = byId("resume-status"), remember = byId("remember-position"), forget = byId("forget-progress");
  const storageKey = "lisbook.audio.progress.v1", allowedSpeeds = [0.75, 1, 1.25, 1.5, 2];
  const toggle=byId("player-toggle"),visualQueue=byId("premium-queue"),chooseFiles=byId("choose-player-files"),controls=byId("player-controls");
  const bookTitle=byId("now-playing"),cover=byId("player-cover"),coverPlaceholder=cover.firstElementChild;
  let playlist = [], renderedFiles = [], index = -1, url = null, generation = 0, restorePending = false, lastWrite = 0;
  chooseFiles.addEventListener("click",()=>files.click());
  let storageAvailable = true;
  let metadataController = null, deadline = 0, timer = null;
  const sleepMinutes = byId("sleep-minutes"), sleepStart = byId("sleep-start"), sleepCancel = byId("sleep-cancel"), sleepStatus = byId("sleep-status"), countdown = byId("sleep-countdown"), mediaToggle = byId("media-controls");
  const media = "mediaSession" in navigator ? navigator.mediaSession : null;
  if (!media) { mediaToggle.checked = false; mediaToggle.disabled = true; }
  const mediaActions = ["play","pause","seekbackward","seekforward","seekto","previoustrack","nexttrack","stop"];
  function syncMedia() {
    if (!media) return;
    const active = mediaToggle.checked && !!url && !!playlist[index];
    try {
      media.metadata = active && typeof MediaMetadata !== "undefined" ? new MediaMetadata({title:playlist[index].name, artist:"Lisbook"}) : null;
      media.playbackState = active ? (audio.paused ? "paused" : "playing") : "none";
    } catch {}
    const handlers = {play:()=>playCurrent(), pause:()=>audio.pause(), seekbackward:()=>seekBy(-15), seekforward:()=>seekBy(30),
      seekto:d=>{if(Number.isFinite(d.seekTime)&&Number.isFinite(audio.duration)&&audio.duration>0) audio.currentTime=Math.max(0,Math.min(audio.duration,d.seekTime));},
      previoustrack:()=>select(index-1,!audio.paused), nexttrack:()=>select(index+1,!audio.paused), stop:()=>{audio.pause(); if(Number.isFinite(audio.duration)) audio.currentTime=0;}};
    for (const action of mediaActions) {
      try { media.setActionHandler(action,active ? handlers[action] : null); } catch {}
    }
  }
  function playCurrent() {
    if (!url || audio.error) return;
    const current = generation;
    audio.play().catch(()=>{if(current===generation) notice.textContent=tr("web.player.play_prompt");});
  }
  function cancelSleep(message=tr("web.copy.timer_stopped")) {
    if(timer!==null) clearInterval(timer);
    timer=null; deadline=0; sleepCancel.disabled=true; countdown.textContent=""; sleepStatus.textContent=message;
  }
  function tickSleep() {
    if(!deadline) return;
    const remaining=deadline-Date.now();
    if(remaining<=0) { audio.pause(); savePosition(true); cancelSleep(tr("web.player.timer_finished")); return; }
    countdown.textContent=tr("web.player.remaining",{time:formatTime(Math.ceil(remaining/1000))});
  }
  sleepStart.addEventListener("click",()=>{
    if(!url) return;
    const minutes=Number(sleepMinutes.value);
    if(![5,15,30,45,60].includes(minutes)) return;
    cancelSleep(); deadline=Date.now()+minutes*60000; sleepCancel.disabled=false;
    sleepStatus.textContent=tr("web.player.timer_active"); tickSleep(); timer=setInterval(tickSleep,1000);
  });
  sleepCancel.addEventListener("click",()=>cancelSleep());
  mediaToggle.addEventListener("change",syncMedia);
  byId("keyboard-player").addEventListener("keydown",event=>{
    if(event.target!==event.currentTarget || event.ctrlKey || event.altKey || event.metaKey || event.shiftKey || !url) return;
    const key=event.key.toLowerCase();
    if(!["j","k","l"].includes(key)) return;
    event.preventDefault();
    if(key==="j") seekBy(-15); else if(key==="l") seekBy(30);
    else if(!event.repeat) { if(audio.paused) playCurrent(); else audio.pause(); }
  });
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
    catch { storageAvailable = false; remember.checked = false; notice.textContent = tr("web.player.storage_unavailable"); return false; }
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
  const progressSlider=byId("player-seek");
  progressSlider.addEventListener("input",()=>{
    if(Number.isFinite(audio.duration)&&audio.duration>0)audio.currentTime=Number(progressSlider.value)/1000*audio.duration;
    refreshTime();
  });
  function refreshTime() {
    const available = !!url && Number.isFinite(audio.duration) && audio.duration > 0 && !audio.error;
    rewind.disabled = forward.disabled = progressSlider.disabled = !available;
    if(!progressSlider.matches(":active"))progressSlider.value=available?String(Math.round(1000*audio.currentTime/audio.duration)):"0";
    progressSlider.style.setProperty("--seek-fill",Number(progressSlider.value)/10+"%");
    const positionText=formatTime(available?audio.currentTime:0),durationText=formatTime(available?audio.duration:0);
    if(elapsed.textContent!==positionText)elapsed.textContent=positionText;
    if(duration.textContent!==durationText)duration.textContent=durationText;
    const description=positionText+" sur "+durationText;
    if(progressSlider.getAttribute("aria-valuetext")!==description)progressSlider.setAttribute("aria-valuetext",description);
  }
  function seekBy(delta) {
    if (!url || audio.error || !Number.isFinite(audio.duration) || audio.duration <= 0) return;
    audio.currentTime = Math.max(0, Math.min(audio.duration, audio.currentTime + delta)); refreshTime();
  }
  function setState(value) {
    if(state.textContent!==value)state.textContent=value;
    controls.hidden=!url;
    chooseFiles.hidden=!!url;
    toggle.disabled=!url||!!audio.error;
    if(toggle.dataset.icon!==(audio.paused?"play":"pause"))window.LisbookIcons.set(toggle,audio.paused?"play":"pause",audio.paused?tr("audio.play"):tr("audio.pause"));
  }
  toggle.addEventListener("click",()=>{if(audio.paused)playCurrent();else audio.pause();});
  function refreshQueue() {
    if(renderedFiles.length!==playlist.length||renderedFiles.some((file,i)=>file!==playlist[i])){
      tracks.replaceChildren();
      visualQueue.replaceChildren();
      playlist.forEach((file,i)=>{
        const title=(i+1)+". "+file.name;
        tracks.append(new Option(title,String(i)));
        const row=document.createElement("li"), button=document.createElement("button");
        button.type="button";
        button.className="queue-track ui-button";
        button.textContent=title;
        button.addEventListener("click",()=>select(i,!audio.paused));
        row.append(button);
        visualQueue.append(row);
      });
      renderedFiles=playlist.slice();
    }
    tracks.disabled=!playlist.length;
    tracks.value=String(index);
    Array.from(visualQueue.children).forEach((row,i)=>row.firstElementChild.setAttribute("aria-current",String(i===index)));
    byId("player-chapter-position").textContent=index<0?"":tr("web.player.chapter_progress",{current:index+1,total:playlist.length});
    previous.disabled = up.disabled = index <= 0;
    next.disabled = down.disabled = index < 0 || index >= playlist.length - 1;
    remove.disabled = index < 0; clear.disabled = !playlist.length;
    count.textContent = playlist.length===1?tr("web.player.one_track",{count:playlist.length}):tr("web.player.tracks",{count:playlist.length});
    sleepStart.disabled = !playlist.length;
    if (!playlist.length && deadline) cancelSleep();
  }
  function release() {
    generation++; restorePending = false;
    if(metadataController) metadataController.abort(); metadataController=null;
    const old = url; url = null;
    audio.pause(); audio.removeAttribute("src"); audio.load(); if (old) URL.revokeObjectURL(old);
    refreshTime(); setState(tr("web.copy.idle")); syncMedia();
  }
  function select(i, play = false) {
    if (i < 0 || i >= playlist.length) return;
    if (i === index && url) return;
    savePosition(true); release(); index = i; refreshQueue();
    const file = playlist[i], entry = remember.checked ? saved(file) : null;
    const selectedGeneration = generation;
    restorePending = true; url = URL.createObjectURL(file); audio.src = url;
    setState(tr("web.player.loading")); audio.playbackRate = Number(speed.value); status.textContent = file.name;
    notice.textContent = storageAvailable ? "" : tr("web.player.storage_unavailable");
    if (entry && entry.position > 0) notice.textContent = tr("web.player.saved_position");
    // Metadata handler restores only the currently selected file.
    const ready = () => {
      if (selectedGeneration !== generation || !url) return;
      if (remember.checked && entry && saved(file) && entry.position > 0 && Number.isFinite(audio.duration) && entry.position < audio.duration) {
        audio.currentTime = entry.position; notice.textContent = tr("web.player.resumed",{position:formatTime(entry.position)});
      }
      restorePending = false; refreshTime(); if (audio.paused) setState(tr("web.player.ready"));
      if (play) audio.play().catch(() => { if (selectedGeneration === generation) notice.textContent = tr("web.player.play_prompt"); });
    };
    metadataController = new AbortController();
    audio.addEventListener("loadedmetadata", ready, {once:true,signal:metadataController.signal});
    syncMedia();
  }
  function clearQueue(message) {
    savePosition(true); release(); playlist = []; index = -1; files.value = ""; refreshQueue();
    status.textContent = message; if (storageAvailable) notice.textContent = "";
  }
  files.addEventListener("change", () => {
    const fromPlayPanel=document.activeElement===chooseFiles;
    const selected = [...files.files], unique = new Set();
    const valid = selected.filter(f => {
      if (!f.type.startsWith("audio/") && !/\.(mp3|m4a|m4b|ogg|wav|flac|aac|opus)$/i.test(f.name)) return false;
      const key = identity(f); if (unique.has(key)) return false; unique.add(key); return true;
    });
    bookTitle.textContent=tr("web.copy.local_audio");
    bookTitle.removeAttribute("data-book-title");
    cover.replaceChildren(coverPlaceholder);
    byId("library-open-status").textContent="";
    savePosition(true); release(); playlist = valid; index = -1; refreshQueue();
    if (!valid.length) { status.textContent = tr("web.player.no_compatible"); if (storageAvailable) notice.textContent = ""; return; }
    select(0);
    if(fromPlayPanel)toggle.focus({preventScroll:true});
    if (selected.length !== valid.length) notice.textContent = tr("web.player.ignored_files");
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
    if (playlist.length) select(Math.min(old,playlist.length-1)); else clearQueue(tr("web.copy.no_audio"));
  });
  clear.addEventListener("click", () => clearQueue(tr("web.copy.no_audio")));
  tracks.addEventListener("change", () => select(Number(tracks.value)));
  previous.addEventListener("click", () => select(index-1,!audio.paused)); next.addEventListener("click", () => select(index+1,!audio.paused));
  rewind.addEventListener("click", () => seekBy(-15)); forward.addEventListener("click", () => seekBy(30));
  speed.addEventListener("change", () => {
    audio.playbackRate = Number(speed.value);
    if (remember.checked) { history.speed = audio.playbackRate; persist(); }
  });
  remember.addEventListener("change", () => {
    if (!storageAvailable) { remember.checked = false; return; }
    history.enabled = remember.checked;
    if (!remember.checked) { history.entries = []; history.speed = 1; }
    persist(); notice.textContent = remember.checked ? tr("web.player.remember_enabled") : tr("web.player.remember_disabled");
    if (remember.checked) savePosition(true);
  });
  forget.addEventListener("click", () => {
    history.entries = []; history.speed = 1; history.enabled = false; remember.checked = false;
    if (persist()) notice.textContent = tr("web.player.positions_cleared");
  });
  for (const event of ["timeupdate","durationchange","loadedmetadata","emptied","seeked"]) audio.addEventListener(event, refreshTime);
  audio.addEventListener("timeupdate", () => savePosition());
  audio.addEventListener("seeked", () => savePosition(true));
  audio.addEventListener("playing", () => { if (url) {setState(tr("web.player.playing")); syncMedia(); tickSleep();} });
  audio.addEventListener("waiting", () => { if (url && !audio.paused) setState(tr("web.player.buffering")); });
  audio.addEventListener("pause", () => { if (url && !audio.ended && audio.readyState >= 1 && !audio.error) { setState(tr("web.player.paused")); savePosition(true); syncMedia(); } });
  audio.addEventListener("ended", () => { savePosition(true,true); if (index+1 < playlist.length) select(index+1,true); else if (url) {setState(tr("web.player.ended")); syncMedia();} });
  audio.addEventListener("error", () => { if (url) { restorePending = false; status.textContent = tr("web.player.format_error"); setState(tr("web.player.error")); refreshTime(); } });
  document.addEventListener("visibilitychange", () => { if (document.hidden) savePosition(true); else tickSleep(); });
  window.addEventListener("pagehide", event => { savePosition(true); cancelSleep(); if (!event.persisted) release(); else audio.pause(); });
  refreshQueue();
  const bookId = new URLSearchParams(location.search).get("book");
  if (bookId) {
    const libraryStatus=byId("library-open-status"), initialGeneration=generation;
    libraryStatus.textContent=tr("web.player.opening");
    window.LisbookLibrary.get(bookId).then(book=>{
      if(generation!==initialGeneration)return;
      if(!book || !Array.isArray(book.files) || !book.files.length){libraryStatus.textContent=tr("web.player.missing_book");return;}
      playlist=book.files.filter(f=>f instanceof Blob && typeof f.name==="string" && window.LisbookLibrary.validAudio(f)); index=-1;refreshQueue();
      if(!playlist.length){libraryStatus.textContent=tr("web.player.no_chapters");return;}
      let start=0,latest=-1;const requested=Number(new URLSearchParams(location.search).get("chapter"));
      if(remember.checked) playlist.forEach((file,i)=>{const e=saved(file);if(e&&e.updated>latest){latest=e.updated;start=i;}});
      if(requested>0&&Array.isArray(book.chapterNumbers)){const chapterIndex=book.chapterNumbers.indexOf(requested);if(chapterIndex>=0){const wanted=book.files[chapterIndex],found=playlist.indexOf(wanted);if(found>=0)start=found;}}
      bookTitle.textContent=book.title;
      bookTitle.setAttribute("data-book-title","");
      const bookArtwork=document.createElement("div");
      bookArtwork.className="player-cover-media";
      cover.append(bookArtwork);
      window.LisbookLibrary.localCover(bookArtwork,book);
      libraryStatus.textContent=tr("web.player.opened_from_library",{title:book.title});
      select(start);
    }).catch(()=>{libraryStatus.textContent=tr("web.player.open_failed");});
  }
});
