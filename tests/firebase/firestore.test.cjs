const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const { doc, collection, setDoc, getDoc, getDocs, deleteDoc, writeBatch, onSnapshot } = require("firebase/firestore");

const code = "SYNC-ABCDEFGH12345678";
const shared = "ABC123";
const payload = JSON.stringify({ version: 1, presets: [{ id: "preset-1" }] });
let env;
let owner;
let guest;
const presetRef = db => doc(db, "vaults", code, "presets", "preset-1");
const shareRef = db => doc(db, "shares", shared);
const data = { ownerUid: "owner", shareCode: shared, payload };

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-soundiff",
    firestore: { rules: fs.readFileSync(path.resolve(__dirname, "../../firestore.rules"), "utf8") }
  });
  owner = env.authenticatedContext("owner").firestore();
  guest = env.authenticatedContext("guest").firestore();
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await setDoc(doc(owner, "vaults", code), { ownerUid: "owner", schemaVersion: 1 });
  const batch = writeBatch(owner);
  batch.set(presetRef(owner), data);
  batch.set(shareRef(owner), data);
  await batch.commit();
});

test("owner can read and delete own cloud preset and revoke its share code", async () => {
  await assertSucceeds(getDoc(presetRef(owner)));
  const batch = writeBatch(owner);
  batch.delete(presetRef(owner));
  batch.delete(shareRef(owner));
  await assertSucceeds(batch.commit());
  assert.equal((await getDoc(shareRef(owner))).exists(), false);
});
test("signed-in guest knowing a sync code can read and query the vault", async () => {
  await assertSucceeds(getDoc(doc(guest, "vaults", code)));
  const snapshot = await assertSucceeds(getDocs(collection(guest, "vaults", code, "presets")));
  assert.equal(snapshot.size, 1);
});
test("guest knowing only a share code can fetch one preset", async () => {
  const snapshot = await assertSucceeds(getDoc(shareRef(guest)));
  assert.equal(snapshot.data().payload, payload);
  assert.equal(Object.hasOwn(snapshot.data(), "vaultCode"), false);
});
test("unsigned requests cannot read a vault or share", async () => {
  const db = env.unauthenticatedContext().firestore();
  await assertFails(getDoc(presetRef(db)));
  await assertFails(getDoc(shareRef(db)));
});
test("guest cannot delete somebody else's preset", async () => {
  await assertFails(deleteDoc(presetRef(guest)));
});
test("guest cannot revoke somebody else's share code", async () => {
  await assertFails(deleteDoc(shareRef(guest)));
});
test("guest cannot write into another owner's vault even using their own uid", async () => {
  await assertFails(setDoc(doc(guest, "vaults", code, "presets", "new"),
    { ...data, ownerUid: "guest", shareCode: "NEW123" }));
});
test("caller cannot forge the ownerUid on a share", async () => {
  await assertFails(setDoc(doc(guest, "shares", "NEW123"), { ...data, shareCode: "NEW123" }));
});
test("owner cannot replace vault ownership", async () => {
  await assertFails(setDoc(doc(owner, "vaults", code), { ownerUid: "guest", schemaVersion: 1 }));
});
test("existing random share codes cannot be overwritten", async () => {
  await assertFails(setDoc(shareRef(owner), { ...data, payload: "replacement" }));
  assert.equal((await getDoc(shareRef(owner))).data().payload, payload);
});
test("top-level vault and share collections cannot be enumerated", async () => {
  await assertFails(getDocs(collection(owner, "vaults")));
  await assertFails(getDocs(collection(owner, "shares")));
});
test("missing valid share codes can be read for collision checks", async () => {
  const result = await assertSucceeds(getDoc(doc(owner, "shares", "NEW123")));
  assert.equal(result.exists(), false);
});
test("share documents reject extra fields that could leak a vault code", async () => {
  await assertFails(setDoc(doc(owner, "shares", "NEW123"),
    { ...data, shareCode: "NEW123", vaultCode: code }));
});
test("oversized payloads and malformed share codes are rejected", async () => {
  await assertFails(setDoc(doc(owner, "shares", "NEW123"),
    { ...data, shareCode: "NEW123", payload: "x".repeat(32001) }));
  await assertFails(setDoc(doc(owner, "shares", "TOO-LONG"),
    { ...data, shareCode: "TOO-LONG" }));
});

test("guest realtime listener receives owner additions and deletions", async () => {
  let latest = -1;
  let pending;
  const waitForCount = count => {
    if (latest === count) return Promise.resolve();
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        pending = undefined;
        reject(new Error("Timed out waiting for snapshot count " + count));
      }, 8000);
      pending = { count, resolve, reject, timer };
    });
  };
  const stop = onSnapshot(collection(guest, "vaults", code, "presets"), snapshot => {
    latest = snapshot.size;
    if (pending && latest === pending.count) {
      clearTimeout(pending.timer);
      const resolve = pending.resolve;
      pending = undefined;
      resolve();
    }
  }, error => {
    if (pending) {
      clearTimeout(pending.timer);
      const reject = pending.reject;
      pending = undefined;
      reject(error);
    }
  });
  try {
    await waitForCount(1);
    const second = doc(owner, "vaults", code, "presets", "preset-2");
    await setDoc(second, { ...data, shareCode: "NEW123" });
    await waitForCount(2);
    await deleteDoc(second);
    await waitForCount(1);
  } finally {
    if (pending) clearTimeout(pending.timer);
    stop();
  }
});
