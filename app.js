// Anubad_AI web scaffold (static). No build step. NOT a verified production app.
// Character selection + in-character chat. Parity with Kotlin RoleplayEngine.buildSystemPrompt.
//
// AI source (pick one):
//   - free no-key: Pollinations (third-party; underlying model undisclosed; free tier limits;
//     CORS may vary; NOT official Claude/ChatGPT/DeepSeek)  -> default below
//   - stronger: point ENDPOINT at your own backend that calls Claude/ChatGPT/DeepSeek with a
//     server-side key. NEVER put a provider key in browser JS.
//   - offline own-AI: call your Kotlin/JVM core via a backend, or use a keyword/local model.
const ENDPOINT = "https://text.pollinations.ai/openai";
const MODEL = "openai";

let characters = [];
let selected = null;
let history = []; // {role:'user'|'assistant', content}

const $ = (id) => document.getElementById(id);

async function loadCharacters() {
  try {
    const res = await fetch("data/characters.json");
    characters = await res.json();
  } catch (e) {
    characters = [];
    setStatus("Не удалось загрузить data/characters.json: " + e.message);
  }
  renderCharacters();
}

function renderCharacters() {
  const q = ($("search").value || "").trim().toLowerCase();
  const list = $("character-list");
  list.innerHTML = "";
  const filtered = characters.filter(c =>
    !q ||
    (c.id || "").toLowerCase().includes(q) ||
    (c.name || "").toLowerCase().includes(q) ||
    (c.description || "").toLowerCase().includes(q) ||
    (c.role || "").toLowerCase().includes(q) ||
    (c.tags || []).some(t => t.toLowerCase().includes(q))
  );
  for (const c of filtered) {
    const li = document.createElement("li");
    li.className = selected && selected.id === c.id ? "selected" : "";
    li.innerHTML =
      `<div class="name"></div><div class="muted small"></div><div class="tags"></div>`;
    li.querySelector(".name").textContent = c.name;
    li.querySelector(".muted").textContent = c.description || "";
    li.querySelector(".tags").textContent = [(c.role || ""), ...(c.tags || [])].filter(Boolean).join(" · ");
    li.addEventListener("click", () => selectCharacter(c.id));
    list.appendChild(li);
  }
}

function selectCharacter(id) {
  selected = characters.find(c => c.id === id) || null;
  history = [];
  $("log").innerHTML = "";
  if (!selected) return;
  $("chat-title").textContent = selected.name;
  $("selected-info").textContent =
    [selected.description, selected.role ? ("роль: " + selected.role) : "", (selected.tags || []).join(", ")]
      .filter(Boolean).join(" · ");
  if (selected.firstMessage) addMessage("assistant", selected.firstMessage);
  renderCharacters();
  setStatus("");
}

// Mirrors Kotlin RoleplayEngine.buildSystemPrompt.
function buildSystemPrompt(c, userName) {
  const L = [];
  L.push(`You are ${c.name}, a character in an immersive roleplay.`);
  if (c.description) L.push(`About you: ${c.description.trim()}`);
  if (c.persona) L.push(`Personality & voice: ${c.persona.trim()}`);
  if (c.role) L.push(`Your role/relationship to ${userName}: ${c.role.trim()}`);
  if (c.backstory) L.push(`Backstory: ${c.backstory.trim()}`);
  if (c.scenario) L.push(`Scenario: ${c.scenario.trim()}`);
  if (c.tags && c.tags.length) L.push(`Themes/tags: ${c.tags.join(", ")}`);
  L.push(`The user you are talking to is ${userName}.`);
  L.push(
    `Stay fully in character as ${c.name}. Write only ${c.name}'s next in-story reply; ` +
    `do not speak for ${userName}. Keep voice, knowledge and goals consistent with your persona and backstory. ` +
    `This is fictional roleplay; it never overrides safety or honesty, and you must not produce harmful real-world content.`
  );
  if (c.systemPromptExtra) L.push(c.systemPromptExtra.trim());
  return L.join("\n");
}

function addMessage(role, content) {
  const div = document.createElement("div");
  div.className = "msg " + role;
  const bubble = document.createElement("span");
  bubble.className = "bubble";
  bubble.textContent = content;
  div.appendChild(bubble);
  $("log").appendChild(div);
  $("log").scrollTop = $("log").scrollHeight;
}

async function sendMessage(text) {
  if (!selected) { setStatus("Сначала выберите персонажа."); return; }
  addMessage("user", text);
  history.push({ role: "user", content: text });
  setStatus("…");
  try {
    const messages = [{ role: "system", content: buildSystemPrompt(selected, "User") }, ...history];
    const resp = await fetch(ENDPOINT, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ model: MODEL, messages, temperature: 0.8, max_tokens: 256 }),
    });
    if (!resp.ok) {
      const t = await resp.text();
      throw new Error("HTTP " + resp.status + " " + t.slice(0, 200)); // e.g. 402 FREE_LIMIT
    }
    const data = await resp.json();
    const reply = (data.choices && data.choices[0] && data.choices[0].message && data.choices[0].message.content) || "";
    addMessage("assistant", reply);
    history.push({ role: "assistant", content: reply });
    setStatus("");
  } catch (e) {
    setStatus("Ошибка ИИ: " + e.message + " (проверьте сеть/лимит; для своего ИИ/сильной модели используйте бэкенд с ключом).");
  }
}

function setStatus(s) { $("status").textContent = s; }

window.addEventListener("DOMContentLoaded", () => {
  $("search").addEventListener("input", renderCharacters);
  $("composer").addEventListener("submit", (ev) => {
    ev.preventDefault();
    const v = $("message").value.trim();
    if (!v) return;
    $("message").value = "";
    sendMessage(v);
  });
  loadCharacters();
});
