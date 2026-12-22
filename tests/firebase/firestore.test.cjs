const { test, before, after, beforeEach } = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const { doc, collection, setDoc, getDoc, getDocs, deleteDoc, writeBatch, onSnapshot, getDocFromServer, getDocsFromServer, updateDoc, deleteField } = require("firebase/firestore");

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

const customCode = "LONG-2026";
const aliasRef = (db, name = customCode) => doc(db, "syncCodes", name);
const aliasData = { ownerUid: "owner", vaultId: code };

test("owner sets a custom code without moving presets or changing Share Code", async () => {
  await activateCustom(customCode);
  await assertSucceeds(guestGrant(customCode));
  const alias = await assertSucceeds(getDoc(aliasRef(guest)));
  assert.equal(alias.data().vaultId, code);
  const presets = await assertSucceeds(getDocs(collection(guest, "vaults", alias.data().vaultId, "presets")));
  assert.equal(presets.size, 1);
  assert.equal(presets.docs[0].data().payload, payload);
  assert.equal((await getDoc(shareRef(guest))).data().shareCode, shared);
  assert.equal((await getDoc(presetRef(guest))).exists(), true);
});
test("an existing own custom code can be recognized again without writing it", async () => {
  await setDoc(aliasRef(owner), aliasData);
  const alias = await assertSucceeds(getDoc(aliasRef(owner)));
  assert.equal(alias.data().ownerUid, "owner");
  assert.equal((await getDoc(doc(owner, "vaults", alias.data().vaultId))).data().ownerUid, "owner");
});
test("unused valid custom codes can be checked for reservation", async () => {
  assert.equal((await assertSucceeds(getDoc(aliasRef(owner)))).exists(), false);
});
test("a first personal vault can be created directly with a custom code", async () => {
  await assertSucceeds(setDoc(doc(owner, "vaults", customCode), { ownerUid: "owner", schemaVersion: 1 }));
  assert.equal((await getDoc(doc(owner, "vaults", customCode))).data().ownerUid, "owner");
});
test("guest cannot claim a custom code that points to another owner vault", async () => {
  await assertFails(setDoc(aliasRef(guest), { ownerUid: "guest", vaultId: code }));
});
test("caller cannot forge ownerUid while registering a personal code", async () => {
  await assertFails(setDoc(aliasRef(guest), aliasData));
});
test("a code already used by a foreign legacy vault cannot be reserved as an alias", async () => {
  await setDoc(doc(guest, "vaults", customCode), { ownerUid: "guest", schemaVersion: 1 });
  await assertFails(setDoc(aliasRef(owner), aliasData));
  assert.equal((await getDoc(doc(owner, "vaults", customCode))).data().ownerUid, "guest");
});
test("a legacy vault cannot shadow a code that has already been reserved", async () => {
  await setDoc(aliasRef(owner), aliasData);
  await assertFails(setDoc(doc(guest, "vaults", customCode), { ownerUid: "guest", schemaVersion: 1 }));
  assert.equal((await getDoc(aliasRef(guest))).data().ownerUid, "owner");
});
test("registered personal codes cannot be overwritten or retargeted", async () => {
  await setDoc(aliasRef(owner), aliasData);
  await setDoc(doc(owner, "vaults", "OTHER-2026"), { ownerUid: "owner", schemaVersion: 1 });
  await assertFails(setDoc(aliasRef(owner), { ownerUid: "owner", vaultId: "OTHER-2026" }));
  await assertFails(setDoc(aliasRef(guest), { ownerUid: "guest", vaultId: code }));
  assert.equal((await getDoc(aliasRef(owner))).data().vaultId, code);
});
test("personal codes cannot be enumerated or read without authentication", async () => {
  await setDoc(aliasRef(owner), aliasData);
  await assertFails(getDocs(collection(owner, "syncCodes")));
  const anonymous = env.unauthenticatedContext().firestore();
  await assertFails(getDoc(aliasRef(anonymous)));
});
test("malformed custom codes and unsupported metadata are rejected", async () => {
  await assertFails(setDoc(aliasRef(owner, "ABC123"), aliasData));
  await assertFails(setDoc(aliasRef(owner), { ...aliasData, extra: true }));
  await assertFails(setDoc(aliasRef(owner), { ownerUid: "owner", vaultId: "../bad" }));
});
test("simultaneous claims by two owners cannot overwrite each other", async () => {
  const guestVault = "GUEST-2026";
  await setDoc(doc(guest, "vaults", guestVault), { ownerUid: "guest", schemaVersion: 1 });
  const results = await Promise.allSettled([
    setDoc(aliasRef(owner), aliasData),
    setDoc(aliasRef(guest), { ownerUid: "guest", vaultId: guestVault })
  ]);
  assert.equal(results.filter(result => result.status === "fulfilled").length, 1);
  const rejected = results.find(result => result.status === "rejected");
  assert.equal(rejected.reason.code, "permission-denied");
  const alias = (await getDocFromServer(aliasRef(owner))).data();
  assert.ok((alias.ownerUid === "owner" && alias.vaultId === code) ||
    (alias.ownerUid === "guest" && alias.vaultId === guestVault));
});

async function activateCustom(name, vaultId = code) {
  const batch = writeBatch(owner);
  const alias = doc(owner, "syncCodes", name);
  if (!(await getDoc(alias)).exists()) batch.set(alias, { ownerUid: "owner", vaultId });
  batch.update(doc(owner, "vaults", vaultId), { activeSyncCode: name });
  await assertSucceeds(batch.commit());
}
function guestGrant(name, vaultId = code) {
  return setDoc(doc(guest, "vaults", vaultId, "readers", "guest"), { syncCode: name });
}

test("rotation revokes the original legacy code even when the vault ID is known", async () => {
  await activateCustom(customCode);
  await assertFails(getDocFromServer(doc(guest, "vaults", code)));
  await assertFails(getDocsFromServer(collection(guest, "vaults", code, "presets")));
  await assertFails(guestGrant(code));
  assert.equal((await getDocFromServer(shareRef(guest))).data().payload, payload);
  assert.equal((await getDocFromServer(presetRef(owner))).data().payload, payload);
});
test("only the new active code grants read access to a personalized vault", async () => {
  await activateCustom(customCode);
  await assertSucceeds(guestGrant(customCode));
  const snapshot = await assertSucceeds(getDocsFromServer(collection(guest, "vaults", code, "presets")));
  assert.equal(snapshot.size, 1);
  assert.equal(snapshot.docs[0].data().payload, payload);
  await assertFails(deleteDoc(presetRef(guest)));
});
test("changing the code invalidates existing grants and prevents learning the new code", async () => {
  await activateCustom(customCode);
  await guestGrant(customCode);
  await activateCustom("LONG-NEW-2026");
  await assertFails(getDocFromServer(doc(guest, "vaults", code)));
  await assertFails(getDocsFromServer(collection(guest, "vaults", code, "presets")));
  await assertFails(guestGrant(customCode));
  await assertSucceeds(guestGrant("LONG-NEW-2026"));
  assert.equal((await getDocsFromServer(collection(guest, "vaults", code, "presets"))).size, 1);
});
test("retired personal codes stay reserved to their original owner", async () => {
  await activateCustom(customCode);
  await activateCustom("LONG-NEW-2026");
  await setDoc(doc(guest, "vaults", "GUEST-2026"), { ownerUid: "guest", schemaVersion: 1 });
  await assertFails(setDoc(aliasRef(guest), { ownerUid: "guest", vaultId: "GUEST-2026" }));
  await assertFails(guestGrant(customCode));
});
test("the same owner can reactivate an old personal code and revoke the newer one", async () => {
  await activateCustom(customCode);
  await activateCustom("LONG-NEW-2026");
  await activateCustom(customCode);
  await assertSucceeds(guestGrant(customCode));
  await assertFails(guestGrant("LONG-NEW-2026"));
  assert.equal((await getDocsFromServer(collection(guest, "vaults", code, "presets"))).size, 1);
});
test("a custom first vault and its active code can be created atomically", async () => {
  const batch = writeBatch(owner);
  batch.set(doc(owner, "vaults", customCode), {
    ownerUid: "owner", schemaVersion: 1, activeSyncCode: customCode
  });
  batch.set(aliasRef(owner), { ownerUid: "owner", vaultId: customCode });
  await assertSucceeds(batch.commit());
  await assertSucceeds(guestGrant(customCode, customCode));
  assert.equal((await getDocFromServer(doc(guest, "vaults", customCode))).data().ownerUid, "owner");
});
test("guest cannot grant access to another UID or forge reader metadata", async () => {
  await activateCustom(customCode);
  await assertFails(setDoc(doc(guest, "vaults", code, "readers", "someone-else"),
    { syncCode: customCode }));
  await assertFails(setDoc(doc(guest, "vaults", code, "readers", "guest"),
    { syncCode: customCode, ownerUid: "guest" }));
});
test("owner cannot activate an unknown or foreign code", async () => {
  await assertFails(updateDoc(doc(owner, "vaults", code), { activeSyncCode: "UNKNOWN-2026" }));
  await setDoc(doc(guest, "vaults", "GUEST-2026"), { ownerUid: "guest", schemaVersion: 1 });
  await setDoc(doc(guest, "syncCodes", "FOREIGN-2026"), { ownerUid: "guest", vaultId: "GUEST-2026" });
  await assertFails(updateDoc(doc(owner, "vaults", code), { activeSyncCode: "FOREIGN-2026" }));
});
test("personalized vaults cannot be reverted to legacy public reads by deleting the marker", async () => {
  await activateCustom(customCode);
  await assertFails(updateDoc(doc(owner, "vaults", code), { activeSyncCode: deleteField() }));
  await assertFails(getDocsFromServer(collection(guest, "vaults", code, "presets")));
});
test("claiming another own vault can revoke the previous vault without deleting its data", async () => {
  await activateCustom(customCode);
  const reclaimed = "RECLAIM-2026";
  await setDoc(doc(owner, "vaults", reclaimed), { ownerUid: "owner", schemaVersion: 1 });
  const batch = writeBatch(owner);
  batch.set(doc(owner, "syncCodes", reclaimed), { ownerUid: "owner", vaultId: reclaimed });
  batch.update(doc(owner, "vaults", reclaimed), { activeSyncCode: reclaimed });
  batch.update(doc(owner, "vaults", code), { activeSyncCode: null });
  await assertSucceeds(batch.commit());
  await assertFails(guestGrant(customCode));
  await assertSucceeds(guestGrant(reclaimed, reclaimed));
  assert.equal((await getDocFromServer(presetRef(owner))).data().payload, payload);
});
test("an already connected guest listener is revoked when the owner rotates the code", async () => {
  await activateCustom(customCode);
  await guestGrant(customCode);
  let resolveQuery;
  let resolveRoot;
  let rejectQuery;
  let rejectRoot;
  let resolveRevoked;
  let connected = false;
  const initialQuery = new Promise((resolve, reject) => { resolveQuery = resolve; rejectQuery = reject; });
  const initialRoot = new Promise((resolve, reject) => { resolveRoot = resolve; rejectRoot = reject; });
  const revoked = new Promise(resolve => { resolveRevoked = resolve; });
  const failed = error => {
    if (!connected) {
      rejectQuery(error);
      rejectRoot(error);
    } else {
      resolveRevoked(error.code);
    }
  };
  const initialTimeout = setTimeout(() => failed(new Error("Initial listener timed out")), 8000);
  const stopQuery = onSnapshot(collection(guest, "vaults", code, "presets"), snapshot => {
    if (!snapshot.metadata.fromCache) resolveQuery(snapshot.size);
  }, failed);
  // Cùng cơ chế với repository Android: theo dõi cả root và các preset.
  const stopRoot = onSnapshot(doc(guest, "vaults", code), snapshot => {
    if (!snapshot.metadata.fromCache) resolveRoot(snapshot.exists());
  }, failed);
  let timeout;
  try {
    const initial = await Promise.all([initialQuery, initialRoot]);
    clearTimeout(initialTimeout);
    assert.deepEqual(initial, [1, true]);
    connected = true;
    await activateCustom("LONG-NEW-2026");
    const result = await Promise.race([
      revoked,
      new Promise((_, reject) => { timeout = setTimeout(() => reject(new Error("Listener was not revoked")), 8000); })
    ]);
    assert.equal(result, "permission-denied");
  } finally {
    clearTimeout(initialTimeout);
    if (timeout) clearTimeout(timeout);
    stopRoot();
    stopQuery();
  }
});

test("only the owner can recover the current code after an interrupted local save", async () => {
  await activateCustom(customCode);
  await activateCustom("LONG-NEW-2026");
  const root = await assertSucceeds(getDocFromServer(doc(owner, "vaults", code)));
  assert.equal(root.data().activeSyncCode, "LONG-NEW-2026");
  await assertFails(getDocFromServer(doc(guest, "vaults", code)));
});

test("appConfig/ai allows read for authenticated clients only and rejects all writes", async () => {
  await env.withSecurityRulesDisabled(async context => {
    await setDoc(doc(context.firestore(), "appConfig", "ai"), {
      geminiApiKey: "AQ.demo-test-key",
      enabled: true
    });
  });

  const signedInDoc = await assertSucceeds(getDoc(doc(guest, "appConfig", "ai")));
  assert.equal(signedInDoc.data().enabled, true);

  const unauthenticated = env.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(unauthenticated, "appConfig", "ai")));

  await assertFails(setDoc(doc(owner, "appConfig", "ai"), { geminiApiKey: "hack", enabled: true }));
  await assertFails(updateDoc(doc(owner, "appConfig", "ai"), { enabled: false }));
  await assertFails(deleteDoc(doc(owner, "appConfig", "ai")));
});

test("reinstalled device UID recovers rotated activeSyncCode from SND-XXXXXXXX vault in read-only mode", async () => {
  const deviceCode = "SND-1A2B3C4D";
  const customSyncCode = "NAM-1612";
  const reinstalledDb = env.authenticatedContext("reinstalled-new-uid").firestore();

  await setDoc(doc(owner, "vaults", deviceCode), { ownerUid: "owner", schemaVersion: 1 });
  await setDoc(doc(owner, "vaults", deviceCode, "presets", "preset-1"), data);
  await activateCustom(customSyncCode, deviceCode);
  await setDoc(doc(owner, "syncCodes", deviceCode), { ownerUid: "owner", vaultId: deviceCode });

  // After Clear Data / Reinstall, the new UID only knows deviceCode (SND-XXXXXXXX):
  // 1) It can read vaults/{deviceCode} to discover activeSyncCode = "NAM-1612".
  const rootSnap = await assertSucceeds(getDocFromServer(doc(reinstalledDb, "vaults", deviceCode)));
  assert.equal(rootSnap.data().activeSyncCode, customSyncCode);

  // 2) Before registering a reader grant with NAM-1612, presets are still unreadable,
  //    and registering with the old revoked SND- code is rejected.
  await assertFails(getDocsFromServer(collection(reinstalledDb, "vaults", deviceCode, "presets")));
  await assertFails(setDoc(
    doc(reinstalledDb, "vaults", deviceCode, "readers", "reinstalled-new-uid"),
    { syncCode: deviceCode }
  ));

  // 3) Registering reader with the recovered NAM-1612 succeeds and allows read-only preset sync.
  await assertSucceeds(setDoc(
    doc(reinstalledDb, "vaults", deviceCode, "readers", "reinstalled-new-uid"),
    { syncCode: customSyncCode }
  ));
  const presets = await assertSucceeds(
    getDocsFromServer(collection(reinstalledDb, "vaults", deviceCode, "presets"))
  );
  assert.equal(presets.size, 1);
  assert.equal(presets.docs[0].data().payload, payload);

  // 4) Writes, updates, and deletes to the old UID's vault/presets remain blocked.
  await assertFails(setDoc(
    doc(reinstalledDb, "vaults", deviceCode, "presets", "preset-2"),
    { ownerUid: "reinstalled-new-uid", shareCode: "NEW999", payload }
  ));
  await assertFails(deleteDoc(doc(reinstalledDb, "vaults", deviceCode, "presets", "preset-1")));
  await assertFails(updateDoc(doc(reinstalledDb, "vaults", deviceCode), { activeSyncCode: "HIJACK-2026" }));
});

test("reinstalled device UID with matching deviceSecret reclaims owner write/delete and keeps wrong secret blocked", async () => {
  const deviceCode = "SND-9F8E7D6C";
  const customSyncCode = "NAM-1612";
  const deviceSecret = crypto.createHash("sha256")
    .update("soundiff-owner-secret-v1:9774d56d682e549c", "utf8")
    .digest("hex");
  const deviceSecretHash = crypto.createHash("sha256")
    .update(deviceSecret, "utf8")
    .digest("hex");
  const wrongSecret = crypto.createHash("sha256")
    .update("soundiff-owner-secret-v1:other-device", "utf8")
    .digest("hex");

  const newOwnerDb = env.authenticatedContext("reinstalled-owner-uid").firestore();
  const attackerDb = env.authenticatedContext("attacker-uid").firestore();

  // Original install creates device vault with deviceSecretHash, saves preset-1, and customizes code to NAM-1612.
  await assertSucceeds(setDoc(doc(owner, "vaults", deviceCode), {
    ownerUid: "owner",
    schemaVersion: 1,
    deviceSecretHash
  }));
  await assertSucceeds(setDoc(doc(owner, "vaults", deviceCode, "presets", "preset-1"), data));
  await activateCustom(customSyncCode, deviceCode);
  await assertSucceeds(setDoc(doc(owner, "syncCodes", deviceCode), { ownerUid: "owner", vaultId: deviceCode }));

  // Verify claim document itself cannot be read by anyone (secret stays write-only).
  await assertFails(getDocFromServer(doc(attackerDb, "vaults", deviceCode, "claims", "reinstalled-owner-uid")));

  // 1) Wrong deviceSecret cannot reclaim ownership, cannot mutate deviceSecretHash, and cannot write/delete presets.
  const attackerClaim = writeBatch(attackerDb);
  attackerClaim.set(doc(attackerDb, "vaults", deviceCode, "claims", "attacker-uid"), { deviceSecret: wrongSecret });
  attackerClaim.update(doc(attackerDb, "vaults", deviceCode), { ownerUid: "attacker-uid" });
  await assertFails(attackerClaim.commit());
  await assertFails(setDoc(
    doc(attackerDb, "vaults", deviceCode, "presets", "preset-hack"),
    { ownerUid: "attacker-uid", shareCode: "HACK99", payload }
  ));
  await assertFails(deleteDoc(doc(attackerDb, "vaults", deviceCode, "presets", "preset-1")));

  // 2) Cannot alter deviceSecretHash or schemaVersion during claim even with matching secret.
  const tamperClaim = writeBatch(newOwnerDb);
  tamperClaim.set(doc(newOwnerDb, "vaults", deviceCode, "claims", "reinstalled-owner-uid"), { deviceSecret });
  tamperClaim.update(doc(newOwnerDb, "vaults", deviceCode), {
    ownerUid: "reinstalled-owner-uid",
    deviceSecretHash: wrongSecret
  });
  await assertFails(tamperClaim.commit());

  // 3) Matching deviceSecret reclaims ownerUid on vaults/{deviceCode} and keeps activeSyncCode = NAM-1612.
  const validClaim = writeBatch(newOwnerDb);
  validClaim.set(doc(newOwnerDb, "vaults", deviceCode, "claims", "reinstalled-owner-uid"), { deviceSecret });
  validClaim.update(doc(newOwnerDb, "vaults", deviceCode), { ownerUid: "reinstalled-owner-uid" });
  await assertSucceeds(validClaim.commit());

  const reclaimedVault = await assertSucceeds(getDocFromServer(doc(newOwnerDb, "vaults", deviceCode)));
  assert.equal(reclaimedVault.data().ownerUid, "reinstalled-owner-uid");
  assert.equal(reclaimedVault.data().activeSyncCode, customSyncCode);
  assert.equal(reclaimedVault.data().deviceSecretHash, deviceSecretHash);

  // Claims remain unreadable even to the owner.
  await assertFails(getDocFromServer(doc(newOwnerDb, "vaults", deviceCode, "claims", "reinstalled-owner-uid")));

  // 4) New UID on the same physical device can read presets, create new presets, delete pre-reinstall preset-1,
  //    rotate Sync Code, and guest devices can still grant read access via NAM-1612 / new code.
  const presets = await assertSucceeds(getDocsFromServer(collection(newOwnerDb, "vaults", deviceCode, "presets")));
  assert.equal(presets.size, 1);

  await assertSucceeds(setDoc(
    doc(newOwnerDb, "vaults", deviceCode, "presets", "preset-2"),
    { ownerUid: "reinstalled-owner-uid", shareCode: "NEW222", payload }
  ));
  await assertSucceeds(deleteDoc(doc(newOwnerDb, "vaults", deviceCode, "presets", "preset-1")));

  // Rotate from NAM-1612 to NAM-2027, then reactivate NAM-1612 (refreshing alias ownerUid if needed).
  const rotateBatch = writeBatch(newOwnerDb);
  rotateBatch.set(doc(newOwnerDb, "syncCodes", "NAM-2027"), { ownerUid: "reinstalled-owner-uid", vaultId: deviceCode });
  rotateBatch.update(doc(newOwnerDb, "vaults", deviceCode), { activeSyncCode: "NAM-2027" });
  await assertSucceeds(rotateBatch.commit());

  const reactivateBatch = writeBatch(newOwnerDb);
  reactivateBatch.set(doc(newOwnerDb, "syncCodes", customSyncCode), { ownerUid: "reinstalled-owner-uid", vaultId: deviceCode });
  reactivateBatch.update(doc(newOwnerDb, "vaults", deviceCode), { activeSyncCode: customSyncCode });
  await assertSucceeds(reactivateBatch.commit());

  await assertSucceeds(guestGrant(customSyncCode, deviceCode));
  const guestPresets = await assertSucceeds(getDocsFromServer(collection(guest, "vaults", deviceCode, "presets")));
  assert.equal(guestPresets.size, 1);
  assert.equal(guestPresets.docs[0].id, "preset-2");
});
