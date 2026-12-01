// Build-time helper: resolves each material in catalog-source.json to
//   - its Tamriel Trade Centre item id (from ItemLookUpTable_EN.lua)
//   - a current TTC price (from PriceTableNA.lua) used as the app's seed price
//   - its in-game icon URL on UESP
// and downloads the icons.
//
// Usage: node tools/resolve-catalog.mjs <ttcUnzippedDir> <iconOutDir> <outJson>
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const [ttcDir, iconDir, outJson] = process.argv.slice(2);
if (!ttcDir || !iconDir || !outJson) {
  console.error("usage: resolve-catalog.mjs <ttcUnzippedDir> <iconOutDir> <outJson>");
  process.exit(1);
}
const here = path.dirname(fileURLToPath(import.meta.url));
const source = JSON.parse(fs.readFileSync(path.join(here, "catalog-source.json"), "utf8"));
const lookup = fs.readFileSync(path.join(ttcDir, "ItemLookUpTable_EN.lua"), "utf8");
const prices = fs.readFileSync(path.join(ttcDir, "PriceTableNA.lua"), "utf8");

const UA = "TamrielLedger-build/1.0 (personal project)";

function ttcId(name) {
  const key = `["${name.toLowerCase().replace(/"/g, '\\"')}"]={`;
  const i = lookup.indexOf(key);
  if (i < 0) return null;
  const m = /^\{\[\d+\]=(\d+),/.exec(lookup.slice(i + key.length - 1, i + key.length + 40));
  return m ? Number(m[1]) : null;
}

// Same algorithm as PriceTableParser.kt: walk the top level of ["Data"]={...}
// skipping balanced braces, capture only the entries we want.
function scanPrices(text, wanted) {
  const out = new Map();
  let i = text.indexOf('["Data"]={');
  if (i < 0) throw new Error("no Data table");
  i += '["Data"]={'.length;
  while (i < text.length) {
    if (text[i] === "}") break;
    if (text[i] === ",") { i++; continue; }
    const m = /^\[(-?\d+)\]=\{/.exec(text.slice(i, i + 24));
    if (!m) throw new Error("unexpected at " + i + ": " + text.slice(i, i + 30));
    const id = Number(m[1]);
    const start = i + m[0].length - 1;
    let depth = 0, j = start;
    for (; j < text.length; j++) {
      if (text[j] === "{") depth++;
      else if (text[j] === "}" && --depth === 0) break;
    }
    if (wanted.has(id)) out.set(id, pickPrice(text.slice(start, j + 1)));
    i = j + 1;
  }
  return out;
}
function pickPrice(block) {
  for (const k of ["SA", "S", "A"]) {
    const m = new RegExp(`\\["${k}"\\]=([0-9.]+)`).exec(block);
    if (m) return Number(m[1]);
  }
  return null;
}

async function uespJson(params) {
  const url = "https://en.uesp.net/w/api.php?format=json&" + new URLSearchParams(params);
  const r = await fetch(url, { headers: { "User-Agent": UA } });
  return r.json();
}
async function iconUrl(name, explicit) {
  let pick = explicit, imgs = [];
  if (!pick) {
    const q = await uespJson({ action: "query", titles: `Online:${name}`, prop: "images", redirects: "1", imlimit: "50" });
    const page = Object.values(q.query?.pages ?? {})[0];
    imgs = (page?.images ?? []).map((x) => x.title).filter((t) => t.startsWith("File:ON-icon-"));
    const lower = name.toLowerCase();
    pick = imgs.find((t) => t.toLowerCase().endsWith(`-${lower}.png`));
  }
  if (!pick) return { url: null, candidates: imgs.length };
  const ii = await uespJson({ action: "query", titles: pick, prop: "imageinfo", iiprop: "url" });
  return { url: Object.values(ii.query.pages)[0]?.imageinfo?.[0]?.url ?? null, candidates: imgs };
}

// In-game quality tier, drives the coloured frame around each icon.
// Only items whose tier is unambiguous are listed; everything else is "normal".
const QUALITY = {
  "Honing Stone": "fine", "Dwarven Oil": "superior", "Grain Solvent": "epic", "Tempering Alloy": "legendary",
  "Hemming": "fine", "Embroidery": "superior", "Elegant Lining": "epic", "Dreugh Wax": "legendary",
  "Pitch": "fine", "Turpen": "superior", "Mastic": "epic", "Rosin": "legendary",
  "Terne Plating": "fine", "Iridium Plating": "superior", "Zircon Plating": "epic", "Chromium Plating": "legendary",
  "Jejota": "fine", "Denata": "superior", "Rekuta": "epic", "Kuta": "legendary",
};

const slug = (s) => s.toLowerCase().replace(/'/g, "").replace(/[^a-z0-9]+/g, "_").replace(/^_|_$/g, "");

fs.mkdirSync(iconDir, { recursive: true });
const items = [];
const explicitIcon = new Map();
for (const [category, entries] of Object.entries(source)) {
  for (const e of entries) {
    const name = typeof e === "string" ? e : e.name;
    if (typeof e !== "string" && e.icon) explicitIcon.set(name, e.icon);
    items.push({ name, category, id: slug(name), ttcId: ttcId(name), quality: QUALITY[name] ?? "normal" });
  }
}
const priceMap = scanPrices(prices, new Set(items.map((x) => x.ttcId).filter(Boolean)));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

for (const it of items) {
  it.seedPrice = it.ttcId ? priceMap.get(it.ttcId) ?? null : null;
  const { url, candidates } = await iconUrl(it.name, explicitIcon.get(it.name));
  it.icon = null;
  let why = url ? "" : `no icon file (${candidates} candidates)`;
  for (let attempt = 0; url && !it.icon && attempt < 3; attempt++) {
    const r = await fetch(url, { headers: { "User-Agent": UA } });
    const type = r.headers.get("content-type") ?? "";
    if (r.ok && type.startsWith("image/png")) {
      fs.writeFileSync(path.join(iconDir, `res_${it.id}.png`), Buffer.from(await r.arrayBuffer()));
      it.icon = `res_${it.id}`;
    } else {
      why = `HTTP ${r.status} ${type}`;
      await sleep(1500);
    }
  }
  console.log(`${it.icon ? "ok  " : "MISS"} ${it.category.padEnd(13)} ${it.name.padEnd(26)} ttc=${it.ttcId} price=${it.seedPrice} ${it.icon ? "" : why}`);
  await sleep(250);
}
const seededAt = fs.statSync(path.join(ttcDir, "PriceTableNA.lua")).mtimeMs;
fs.writeFileSync(outJson, JSON.stringify({ seededAt: Math.round(seededAt), items }, null, 2));
