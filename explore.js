"use strict";
document.addEventListener("DOMContentLoaded", async () => {
  const search = document.getElementById("search"), genre = document.getElementById("genre"), status = document.getElementById("status"), container = document.getElementById("book-container");
  if (!container || !search || !genre || !status) return;
  let books;
  try {
    const response = await fetch("./data/books.json");
    if (!response.ok) throw new Error("Catalogue unavailable");
    books = await response.json();
    if (!Array.isArray(books)) throw new Error("Invalid catalogue");
    books = books.filter(b => b && typeof b.title === "string" && typeof b.author === "string" && typeof b.genre === "string");
  } catch { status.textContent = "Unable to load the local catalogue."; return; }
  for (const value of [...new Set(books.map(b => b.genre))].sort()) {
    const option = document.createElement("option"); option.value = value; option.textContent = value; genre.append(option);
  }
  const query = new URLSearchParams(location.search).get("q");
  if (query) search.value = query;
  function render() {
    const term = search.value.trim().toLowerCase();
    const results = books.filter(b => (!genre.value || b.genre === genre.value) && (b.title + " " + b.author).toLowerCase().includes(term)).sort((a,b) => a.title.localeCompare(b.title));
    container.replaceChildren();
    for (const b of results) {
      const card = document.createElement("article");
      card.className = "ui-panel";
      const motif = document.createElement("div");
      motif.className = "book-motif";
      motif.setAttribute("aria-hidden", "true");
      motif.textContent = /^\d{1,4}$/.test(b.title.trim()) ? b.title.trim() : b.title.trim().split(/\s+/).slice(0,2).map(word => word.charAt(0)).join("").toUpperCase();
      card.append(motif);
      for (const [tag, value] of [["h2", b.title], ["p", b.author + " · " + b.genre], ["p", b.description || ""], ["p", "Audio unavailable — rights review pending"]]) {
        const node = document.createElement(tag); node.textContent = value; if (tag === "p" && value === b.description) node.className = "book-description"; if (value === "Audio unavailable — rights review pending") node.className = "book-availability"; card.append(node);
      }
      const link = document.createElement("a"); link.href = "player.html"; link.className = "ui-button"; link.textContent = "Play your own audio"; window.LisbookIcons.prepend(link,"headphones"); card.append(link);
      container.append(card);
    }
    status.textContent = results.length + " of " + books.length + " books";
    document.getElementById("empty-state").hidden = results.length !== 0;
  }
  search.addEventListener("input",render); genre.addEventListener("change",render); render();
});
