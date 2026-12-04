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
      for (const [tag, value] of [["h2", b.title], ["p", b.author + " · " + b.genre], ["p", b.description || ""], ["p", "Audio unavailable — rights review pending"]]) {
        const node = document.createElement(tag); node.textContent = value; card.append(node);
      }
      const link = document.createElement("a"); link.href = "player.html"; link.textContent = "Play your own audio"; card.append(link);
      container.append(card);
    }
    status.textContent = results.length + " of " + books.length + " books";
  }
  search.addEventListener("input",render); genre.addEventListener("change",render); render();
});
