// Tamriel Ledger cloud functions.
//
// recordMarket   (daily schedule) downloads Tamriel Trade Centre's NA and EU price tables and stores:
//   market/{server}                         latest prices { date, res{}, gear{} } — what the app syncs
//   market/{server}/series/res-{year}       { p: { "YYYY-MM-DD": { resourceId: price } } }
//   market/{server}/gear/{gearId}-{year}    { p: { "YYYY-MM-DD": { "quality|trait": price } } }
// The series documents are what the Market tab draws its charts from.
//
// refreshMarket  (callable, signed-in users only) runs the same job early when today's prices are
//   missing. Rate limited globally: it does nothing if the stored prices are under 20 hours old.
import { onSchedule } from "firebase-functions/v2/scheduler";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { logger } from "firebase-functions";
import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { readFileSync } from "node:fs";
import { SERVERS, priceTableFromZip, marketSnapshot, dayKey } from "./market.js";

initializeApp();
const db = getFirestore();
const items = JSON.parse(readFileSync(new URL("./market-items.json", import.meta.url), "utf8"));

const FRESH_MS = 20 * 60 * 60 * 1000;
const OPTS = { region: "us-central1", memory: "512MiB", timeoutSeconds: 300, maxInstances: 1 };

async function recordServer(server) {
  const res = await fetch(SERVERS[server], {
    headers: { "User-Agent": "TamrielLedger/2.0 (daily price recorder; one request per day)" },
  });
  if (!res.ok) throw new Error(`TTC ${server} answered ${res.status}`);
  const text = priceTableFromZip(new Uint8Array(await res.arrayBuffer()));
  const snap = marketSnapshot(text, items);
  const date = dayKey();
  const year = date.slice(0, 4);

  const root = db.collection("market").doc(server);
  const writes = [
    [root, { date, updatedAt: FieldValue.serverTimestamp(), res: snap.res, gear: snap.gear }, false],
    [root.collection("series").doc(`res-${year}`), { p: { [date]: snap.res } }, true],
    ...Object.entries(snap.gear).map(([id, prices]) =>
      [root.collection("gear").doc(`${id}-${year}`), { p: { [date]: prices } }, true]),
  ];
  // Firestore batches hold up to 500 writes.
  for (let i = 0; i < writes.length; i += 450) {
    const batch = db.batch();
    for (const [ref, data, merge] of writes.slice(i, i + 450)) batch.set(ref, data, merge ? { merge: true } : {});
    await batch.commit();
  }
  logger.info(`Recorded ${server} ${date}: ${Object.keys(snap.res).length} materials, ${Object.keys(snap.gear).length} gear`);
}

async function recordAll() {
  const results = await Promise.allSettled(Object.keys(SERVERS).map(recordServer));
  const failed = results.filter((r) => r.status === "rejected");
  failed.forEach((f) => logger.error(f.reason));
  if (failed.length === results.length) throw new Error("Every server failed");
}

export const recordMarket = onSchedule({ ...OPTS, schedule: "every day 10:00", timeZone: "UTC" }, recordAll);

export const refreshMarket = onCall(OPTS, async (req) => {
  if (!req.auth) throw new HttpsError("unauthenticated", "Sign in first.");
  const latest = await db.collection("market").doc("NA").get();
  const updated = latest.get("updatedAt")?.toMillis?.() ?? 0;
  if (Date.now() - updated < FRESH_MS) return { refreshed: false };
  await recordAll();
  return { refreshed: true };
});
