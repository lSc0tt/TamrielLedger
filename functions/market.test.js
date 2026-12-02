import { test } from "node:test";
import assert from "node:assert/strict";
import { extractBlocks, resourcePrice, gearPrices, marketSnapshot } from "./market.js";

// Trimmed real excerpts of TTC's PriceTableNA.lua (Dec 2026).
const table = `self.PriceTable={["Data"]={[2]={[1]={[41]={[10]={[4]={["A"]=2120,},},},},},` +
  `[1321]={[0]={[1]={[-1]={["A"]=18.77,["S"]=10.94,["SA"]=12.62,},},},},` +
  `[10258]={[3]={[210]={[1]={["A"]=27887.5,["EC"]=8,},[6]={["A"]=15200,},},},[4]={[210]={[2]={["A"]=135500,},},[50]={[2]={["A"]=1,},},},},` +
  `[9920]={[3]={[210]={[3]={[2]={["A"]=8419.39,["S"]=6323.53,["SA"]=1183,},},},},},` +
  `[7]={[1]={[200]={[-1]={["A"]=216.19,["S"]=144.68,},},},},},["TimeStamp"]=1}`;

test("extracts only wanted top-level entries", () => {
  const b = extractBlocks(table, new Set([1321, 7]));
  assert.deepEqual([...b.keys()].sort((a, c) => a - c), [7, 1321]);
});

test("material price prefers sale average, then suggested", () => {
  const b = extractBlocks(table, new Set([1321, 7]));
  assert.equal(resourcePrice(b.get(1321)), 12.62);
  assert.equal(resourcePrice(b.get(7)), 144.68);
});

test("gear prices per quality|trait at CP160 only", () => {
  const b = extractBlocks(table, new Set([10258, 9920]));
  assert.deepEqual(gearPrices(b.get(10258)), { "3|1": 27887.5, "3|6": 15200, "4|2": 135500 });
  // Armor has an extra level under the trait; sale average wins.
  assert.deepEqual(gearPrices(b.get(9920)), { "3|3": 1183 });
});

test("snapshot maps TTC ids to app ids", () => {
  const snap = marketSnapshot(table, {
    resources: [{ id: "rubedite_ingot", ttcId: 1321 }, { id: "missing", ttcId: 999 }],
    gear: [{ id: "orders_wrath_dagger", ttcId: 10258 }],
  });
  assert.deepEqual(snap.res, { rubedite_ingot: 12.62 });
  assert.equal(snap.gear.orders_wrath_dagger["4|2"], 135500);
});
