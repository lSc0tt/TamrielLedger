// Build-time helper: picks the most-traded set gear from Tamriel Trade Centre data and writes
// the gear part of the app catalog, plus one icon per item type.
//
// Usage: node tools/build-gear.mjs <ttcUnzippedDir> <ttcDBData.js> <iconOutDir> <outJson>
//
// Gear prices in TTC's PriceTable are nested: [ttcId][quality 0-4][level][trait]{stats}
// (armor has one more level under trait). We only use level 210 (= Champion Point 160).
import fs from "node:fs";
import path from "node:path";

const [ttcDir, dbdataPath, iconDir, outJson] = process.argv.slice(2);
if (!outJson) {
  console.error("usage: build-gear.mjs <ttcDir> <DBData.js> <iconOutDir> <outJson>");
  process.exit(1);
}
const UA = "TamrielLedger-build/1.0 (personal project)";
const SETS_WANTED = 36;
const PIECES_PER_SET = 4;
const CP160 = "210";

// --- Set names from TTC's DBData (PascalCase, apostrophes dropped) --------------------------
const db = fs.readFileSync(dbdataPath, "utf8");
const setBlock = db.slice(db.indexOf("this.ItemSet ="), db.indexOf("this.ItemStyle ="));
const setKeys = [...setBlock.matchAll(/\[(\d+)\]:\s*"([A-Za-z0-9]+)"/g)]
  .map(([, , pascal]) => pascal)
  .filter((p) => p !== "Unknown")
  .map((p) => p.replace(/([a-z0-9])([A-Z])/g, "$1 $2").toLowerCase())
  .filter((k) => k.length >= 6);

// --- Gear items from the lookup table (category 0 jewelry, 250 weapons, 300 armor) ----------
const lookup = fs.readFileSync(path.join(ttcDir, "ItemLookUpTable_EN.lua"), "utf8");
const gearItems = [];
for (const [, name, body] of lookup.matchAll(/\["([^"]+)"\]=\{([^}]*)\}/g)) {
  const m = /\[(0|250|300)\]=(\d+)/.exec(body);
  if (m) gearItems.push({ name, ttcId: Number(m[2]) });
}

const TYPES = [
  // [keyword in item name, display type, icon file title]
  ["battle axe", "Battle Axe", "ON-icon-weapon-Battle_Axe-Glass.png"],
  ["greatsword", "Greatsword", "ON-icon-weapon-Greatsword-Glass.png"],
  ["inferno staff", "Inferno Staff", "ON-icon-weapon-Staff-Glass.png"],
  ["lightning staff", "Lightning Staff", "ON-icon-weapon-Staff-Glass.png"],
  ["ice staff", "Ice Staff", "ON-icon-weapon-Staff-Glass.png"],
  ["restoration staff", "Restoration Staff", "ON-icon-weapon-Staff-Glass.png"],
  ["dagger", "Dagger", "ON-icon-weapon-Dagger-Glass.png"],
  ["sword", "Sword", "ON-icon-weapon-Sword-Glass.png"],
  ["axe", "Axe", "ON-icon-weapon-Axe-Glass.png"],
  ["maul", "Maul", "ON-icon-weapon-Maul-Glass.png"],
  ["mace", "Mace", "ON-icon-weapon-Mace-Glass.png"],
  ["bow", "Bow", "ON-icon-weapon-Bow-Glass.png"],
  ["shield", "Shield", "ON-icon-armor-Shield-Glass.png"],
  ["robe", "Robe", "ON-icon-armor-Robe-Glass.png"],
  ["jerkin", "Jerkin", "ON-icon-armor-Jerkin-Glass.png"],
  ["shoes", "Shoes", "ON-icon-armor-Shoes-Glass.png"],
  ["gloves", "Gloves", "ON-icon-armor-Gloves-Glass.png"],
  ["hat", "Hat", "ON-icon-armor-Hat-Glass.png"],
  ["breeches", "Breeches", "ON-icon-armor-Breeches-Glass.png"],
  ["epaulets", "Epaulets", "ON-icon-armor-Epaulets-Glass.png"],
  ["sash", "Sash", "ON-icon-armor-Sash-Glass.png"],
  ["jack", "Jack", "ON-icon-armor-Jack-Glass.png"],
  ["boots", "Boots", "ON-icon-armor-Boots-Glass.png"],
  ["bracers", "Bracers", "ON-icon-armor-Bracers-Glass.png"],
  ["helmet", "Helmet", "ON-icon-armor-Helmet-Glass.png"],
  ["guards", "Guards", "ON-icon-armor-Guards-Glass.png"],
  ["arm cops", "Arm Cops", "ON-icon-armor-Arm_Cops-Glass.png"],
  ["belt", "Belt", "ON-icon-armor-Belt-Glass.png"],
  ["cuirass", "Cuirass", "ON-icon-armor-Cuirass-Glass.png"],
  ["sabatons", "Sabatons", "ON-icon-armor-Sabatons-Glass.png"],
  ["gauntlets", "Gauntlets", "ON-icon-armor-Gauntlets-Glass.png"],
  ["helm", "Helm", "ON-icon-armor-Helm-Glass.png"],
  ["greaves", "Greaves", "ON-icon-armor-Greaves-Glass.png"],
  ["pauldron", "Pauldron", "ON-icon-armor-Pauldrons-Glass.png"],
  ["girdle", "Girdle", "ON-icon-armor-Girdle-Glass.png"],
  ["necklace", "Necklace", "ON-icon-armor-Necklace-Companion.png"],
  ["ring", "Ring", "ON-icon-armor-Ring-Companion.png"],
];
const SLOT = (type) =>
  ["Ring", "Necklace"].includes(type) ? "Jewelry"
    : ["Shield", "Robe", "Jerkin", "Shoes", "Gloves", "Hat", "Breeches", "Epaulets", "Sash", "Jack", "Boots", "Bracers",
      "Helmet", "Guards", "Arm Cops", "Belt", "Cuirass", "Sabatons", "Gauntlets", "Helm", "Greaves", "Pauldron", "Girdle"].includes(type)
      ? "Armor" : "Weapons";

function itemType(name) {
  const head = name.split(" of ")[0];
  for (const [kw, type, icon] of TYPES) {
    if (new RegExp(`\\b${kw}\\b`).test(head)) return { type, icon };
  }
  return null;
}

// --- Prices ---------------------------------------------------------------------------------
const priceText = fs.readFileSync(path.join(ttcDir, "PriceTableNA.lua"), "utf8");
function entryBlock(id) {
  const key = `[${id}]={`;
  // Top-level entries in ["Data"] are the only ones starting right after "={" or "},".
  let i = priceText.indexOf(key);
  while (i >= 0 && !/[{,]$/.test(priceText.slice(i - 1, i))) i = priceText.indexOf(key, i + 1);
  if (i < 0) return null;
  let d = 0, j = i + key.length - 1;
  for (; j < priceText.length; j++) {
    if (priceText[j] === "{") d++;
    else if (priceText[j] === "}" && --d === 0) break;
  }
  return priceText.slice(i + key.length - 1, j + 1);
}
// Minimal Lua table → JS object for these small blocks.
function luaToJs(block) {
  const json = block
    .replace(/\[(-?\d+)\]=/g, '"$1":')
    .replace(/\["([A-Za-z]+)"\]=/g, '"$1":')
    .replace(/,}/g, "}");
  return JSON.parse(json);
}
const pick = (s) => s.SA ?? s.S ?? s.A ?? null;
const isStats = (o) => o && typeof o === "object" && ("A" in o || "S" in o || "SA" in o);
function firstStats(o) {
  if (isStats(o)) return o;
  for (const v of Object.values(o ?? {})) { const s = firstStats(v); if (s) return s; }
  return null;
}
/** → { prices: {"q|t": price}, listings, sales } at CP160. */
function gearPrices(ttcId) {
  const block = entryBlock(ttcId);
  if (!block) return null;
  const data = luaToJs(block);
  const prices = {};
  let listings = 0, sales = 0;
  for (const [q, levels] of Object.entries(data)) {
    const byTrait = levels[CP160];
    if (!byTrait) continue;
    for (const [t, node] of Object.entries(byTrait)) {
      const s = firstStats(node);
      if (!s) continue;
      const p = pick(s);
      if (p != null) prices[`${q}|${t}`] = Math.round(p * 100) / 100;
      listings += s.EC ?? 0;
      sales += s.SAC ?? 0;
    }
  }
  return { prices, listings, sales };
}

// --- Group items into sets and rank by market activity --------------------------------------
const norm = (s) => s.toLowerCase().replace(/'/g, "");
/** "dagger of the order's wrath" → "Dagger of the Order's Wrath" */
const title = (s) => s.split(" ").map((w, i) =>
  i > 0 && ["of", "the", "a", "an"].includes(w) ? w : w.charAt(0).toUpperCase() + w.slice(1)).join(" ");
const setsByKey = new Map();
for (const it of gearItems) {
  const n = norm(it.name);
  const key = setKeys.filter((k) => n.endsWith(" " + k)).sort((a, b) => b.length - a.length)[0];
  if (!key) continue;
  const kind = itemType(it.name);
  if (!kind) continue;
  const stats = gearPrices(it.ttcId);
  if (!stats || Object.keys(stats.prices).length === 0) continue;
  // Recover the display name (with apostrophes) from the end of the original item name.
  let tail = "";
  for (let i = it.name.length - 1; i >= 0 && norm(tail) !== key; i--) tail = it.name[i] + tail;
  const set = setsByKey.get(key) ?? { key, display: null, items: [], score: 0 };
  set.display ??= title(tail);
  set.items.push({ ...it, ...kind, ...stats });
  set.score += stats.listings + 3 * stats.sales;
  setsByKey.set(key, set);
}
const ranked = [...setsByKey.values()].filter((s) => s.items.length >= 3).sort((a, b) => b.score - a.score);
const chosen = ranked.slice(0, SETS_WANTED);

const slug = (s) => s.toLowerCase().replace(/'/g, "").replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");
const gear = [];
const iconsNeeded = new Map();
for (const set of chosen) {
  const seen = new Set();
  const pieces = set.items
    .sort((a, b) => (b.listings + 3 * b.sales) - (a.listings + 3 * a.sales))
    .filter((p) => (seen.has(p.type) ? false : seen.add(p.type)))
    .slice(0, PIECES_PER_SET);
  for (const p of pieces) {
    const iconName = "gear_" + slug(p.type.includes("Staff") ? "Staff" : p.type);
    iconsNeeded.set(iconName, p.icon);
    gear.push({
      id: `${slug(set.display)}_${slug(p.type)}`,
      name: title(p.name),
      set: set.display,
      type: p.type,
      slot: SLOT(p.type),
      ttcId: p.ttcId,
      icon: iconName,
      seedPrices: p.prices,
    });
  }
  console.log(`${set.display.padEnd(32)} score=${String(set.score).padStart(6)}  ${pieces.map((p) => p.type).join(", ")}`);
}

// --- Icons ----------------------------------------------------------------------------------
fs.mkdirSync(iconDir, { recursive: true });
for (const [name, file] of iconsNeeded) {
  const q = `https://en.uesp.net/w/api.php?format=json&action=query&prop=imageinfo&iiprop=url&titles=${encodeURIComponent("File:" + file)}`;
  const info = await (await fetch(q, { headers: { "User-Agent": UA } })).json();
  const url = Object.values(info.query.pages)[0]?.imageinfo?.[0]?.url;
  if (!url) { console.log("MISSING ICON", file); continue; }
  const r = await fetch(url, { headers: { "User-Agent": UA } });
  fs.writeFileSync(path.join(iconDir, `${name}.png`), Buffer.from(await r.arrayBuffer()));
  await new Promise((res) => setTimeout(res, 200));
}

fs.writeFileSync(outJson, JSON.stringify(gear, null, 2));
console.log(`\n${chosen.length} sets, ${gear.length} pieces, ${iconsNeeded.size} icons`);
