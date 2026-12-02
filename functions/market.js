// Pure logic for turning Tamriel Trade Centre's daily price table into Tamriel Ledger prices.
// No Firebase imports here so it can be unit-tested with `node --test`.
import { unzipSync, strFromU8 } from "fflate";

export const SERVERS = {
  NA: "https://us.tamrieltradecentre.com/download/PriceTable",
  EU: "https://eu.tamrieltradecentre.com/download/PriceTable",
};

/** Champion Point 160 gear lives under level key 210 in the price table. */
const CP160 = "210";

/** Pulls PriceTable*.lua out of the downloaded zip. */
export function priceTableFromZip(bytes) {
  const files = unzipSync(bytes, { filter: (f) => /^PriceTable.*\.lua$/.test(f.name) });
  const name = Object.keys(files)[0];
  if (!name) throw new Error("No price table in download");
  return strFromU8(files[name]);
}

/**
 * Walks the top level of ["Data"]={...} and returns the raw Lua block for each wanted TTC id.
 * Skips everything else by brace counting, so the 5 MB table is never fully parsed.
 */
export function extractBlocks(text, wanted) {
  const out = new Map();
  const marker = '["Data"]={';
  let i = text.indexOf(marker);
  if (i < 0) throw new Error("Not a TTC price table");
  i += marker.length;
  while (i < text.length) {
    const c = text[i];
    if (c === "}") break;
    if (c === "," || c === " " || c === "\n" || c === "\r" || c === "\t") { i++; continue; }
    if (c !== "[") throw new Error(`Unexpected character at ${i}`);
    let j = i + 1;
    if (text[j] === "-") j++;
    while (text[j] >= "0" && text[j] <= "9") j++;
    const id = Number(text.slice(i + 1, j));
    if (!text.startsWith("]={", j)) throw new Error(`Unexpected entry at ${i}`);
    const start = j + 2;
    let depth = 0, k = start;
    for (; k < text.length; k++) {
      if (text[k] === "{") depth++;
      else if (text[k] === "}" && --depth === 0) break;
    }
    if (wanted.has(id)) out.set(id, text.slice(start, k + 1));
    i = k + 1;
  }
  return out;
}

/** Small Lua table literal → JS object (only what TTC's table uses: int and string keys, numbers). */
export function luaToJs(block) {
  return JSON.parse(
    block
      .replace(/\[(-?\d+)\]=/g, '"$1":')
      .replace(/\["([A-Za-z]+)"\]=/g, '"$1":')
      .replace(/,}/g, "}"),
  );
}

const isStats = (o) => o && typeof o === "object" && ("A" in o || "S" in o || "SA" in o);
function firstStats(o) {
  if (isStats(o)) return o;
  for (const v of Object.values(o ?? {})) {
    const s = firstStats(v);
    if (s) return s;
  }
  return null;
}
/** Sale average → suggested → listing average. */
const pick = (s) => s.SA ?? s.S ?? s.A ?? null;
const round2 = (n) => Math.round(n * 100) / 100;

/** A crafting material has one price. */
export function resourcePrice(block) {
  const s = firstStats(luaToJs(block));
  const p = s ? pick(s) : null;
  return p == null ? null : round2(p);
}

/** Gear has a price per quality and trait at CP160: { "quality|trait": price }. */
export function gearPrices(block) {
  const data = luaToJs(block);
  const prices = {};
  for (const [q, levels] of Object.entries(data)) {
    const byTrait = levels?.[CP160];
    if (!byTrait) continue;
    for (const [t, node] of Object.entries(byTrait)) {
      const s = firstStats(node);
      const p = s ? pick(s) : null;
      if (p != null) prices[`${q}|${t}`] = round2(p);
    }
  }
  return prices;
}

/** Everything Tamriel Ledger tracks, from one price table. */
export function marketSnapshot(text, items) {
  const wanted = new Set([...items.resources, ...items.gear].map((x) => x.ttcId));
  const blocks = extractBlocks(text, wanted);
  const res = {};
  for (const r of items.resources) {
    const b = blocks.get(r.ttcId);
    const p = b ? resourcePrice(b) : null;
    if (p != null) res[r.id] = p;
  }
  const gear = {};
  for (const g of items.gear) {
    const b = blocks.get(g.ttcId);
    const prices = b ? gearPrices(b) : {};
    if (Object.keys(prices).length) gear[g.id] = prices;
  }
  return { res, gear };
}

/** UTC calendar day, e.g. "2026-12-01". */
export const dayKey = (d = new Date()) => d.toISOString().slice(0, 10);
