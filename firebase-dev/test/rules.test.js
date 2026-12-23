// Firestore security rules tests for guardian pairing.
// Run from firebase-dev/: npm run test:rules   (starts the Firestore emulator; needs JDK 21+)
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const path = require("node:path");
const {
  initializeTestEnvironment, assertSucceeds, assertFails,
} = require("@firebase/rules-unit-testing");
const {
  doc, getDoc, getDocs, setDoc, updateDoc, deleteDoc, addDoc, collection,
  serverTimestamp, Timestamp,
} = require("firebase/firestore");

const CODE = "ABCD2345";
let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "clawse-rules-test",
    // RULES_FILE lets you check another ruleset, e.g. the one currently deployed.
    firestore: { rules: fs.readFileSync(process.env.RULES_FILE || path.join(__dirname, "../../firestore.rules"), "utf8") },
  });
});
after(async () => env.cleanup());
beforeEach(async () => env.clearFirestore());

const db = (uid) => env.authenticatedContext(uid).firestore();
const minutesFromNow = (m) => Timestamp.fromMillis(Date.now() + m * 60000);

function newLink(guardianUid, overrides = {}) {
  return {
    guardianUid, guardianToken: "tok", guardianName: "Pixel 9", childUid: null,
    childDeviceName: "", createdAt: serverTimestamp(), pairingExpiresAt: minutesFromNow(15),
    offlineAlertSent: false, ...overrides,
  };
}

async function seedLink(data) {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), "links", CODE), data));
}

const claim = (uid) => updateDoc(doc(db(uid), "links", CODE), {
  childUid: uid, childDeviceName: "Sam", pairedAt: serverTimestamp(), lastHeartbeat: serverTimestamp(),
});

test("guardian can create a link for itself only", async () => {
  await assertSucceeds(setDoc(doc(db("g"), "links", CODE), newLink("g")));
  await assertFails(setDoc(doc(db("g"), "links", "ZZZZ2345"), newLink("someone-else")));
  await assertFails(setDoc(doc(db("g"), "links", "ZZZZ2346"), newLink("g", { childUid: "g" })));
  await assertFails(setDoc(doc(db("g"), "links", "ZZZZ2347"), newLink("g", { pairingExpiresAt: minutesFromNow(600) })));
  await assertFails(setDoc(doc(db("g"), "links", "bad"), newLink("g")));
  await assertFails(setDoc(doc(env.unauthenticatedContext().firestore(), "links", CODE), newLink("g")));
});

test("child can claim an unclaimed, unexpired link once", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now() }));
  await assertSucceeds(getDoc(doc(db("c"), "links", CODE)));
  await assertSucceeds(claim("c"));
  // Another phone can no longer read or claim it.
  await assertFails(getDoc(doc(db("x"), "links", CODE)));
  await assertFails(claim("x"));
});

test("expired codes cannot be claimed", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), pairingExpiresAt: minutesFromNow(-1) }));
  await assertFails(claim("c"));
});

test("linked child can check in but not touch server fields", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c", lastHeartbeat: Timestamp.now() }));
  const ref = doc(db("c"), "links", CODE);
  await assertSucceeds(updateDoc(ref, { lastHeartbeat: serverTimestamp(), childDeviceName: "Sam" }));
  await assertFails(updateDoc(ref, { lastHeartbeat: Timestamp.fromMillis(Date.now() + 864e5) }));
  await assertFails(updateDoc(ref, { offlineAlertSent: true }));
  await assertFails(updateDoc(ref, { guardianToken: "hijack" }));
});

test("guardian can refresh token but not impersonate child", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c" }));
  const ref = doc(db("g"), "links", CODE);
  await assertSucceeds(updateDoc(ref, { guardianToken: "new" }));
  await assertFails(updateDoc(ref, { childUid: "g" }));
  await assertFails(updateDoc(doc(db("x"), "links", CODE), { guardianToken: "x" }));
});

test("clients cannot list links or write anything else", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c" }));
  await assertFails(getDocs(collection(db("g"), "links")));
  await assertFails(addDoc(collection(db("c"), "links", CODE, "alerts"), { type: "X" }));
  await assertFails(setDoc(doc(db("c"), "other", "x"), { a: 1 }));
});

test("either linked phone can unlink, others cannot", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c" }));
  await assertFails(deleteDoc(doc(db("x"), "links", CODE)));
  await assertSucceeds(deleteDoc(doc(db("c"), "links", CODE)));
});

test("limits belong to the guardian; the child only reports what it enforces", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c", lastHeartbeat: Timestamp.now(), dailyLimit: 20 }));
  const child = doc(db("c"), "links", CODE);
  const telemetry = { lastHeartbeat: serverTimestamp(), childDeviceName: "Sam", todayScrollCount: 4, lastScrollTime: serverTimestamp() };
  await assertSucceeds(updateDoc(child, { ...telemetry, childDailyLimit: 20 }));
  await assertFails(updateDoc(child, { ...telemetry, dailyLimit: 999 }));
  await assertFails(updateDoc(child, { ...telemetry, appLimits: "{}" }));
  await assertSucceeds(updateDoc(doc(db("g"), "links", CODE), { dailyLimit: 10, appLimits: "{}", lastLimitsUpdate: serverTimestamp() }));
});

test("only the guardian may ask the child to reset today, at server time", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c", lastHeartbeat: Timestamp.now() }));
  const guardian = doc(db("g"), "links", CODE);
  await assertSucceeds(updateDoc(guardian, { resetRequestedAt: serverTimestamp(), lastLimitsUpdate: serverTimestamp() }));
  await assertFails(updateDoc(guardian, { resetRequestedAt: Timestamp.fromMillis(Date.now() + 86400000) }));
  await assertSucceeds(updateDoc(guardian, { dailyLimit: 30 })); // later edits keep the stored reset time
  await assertFails(updateDoc(doc(db("c"), "links", CODE), { lastHeartbeat: serverTimestamp(), childDeviceName: "Sam", resetRequestedAt: serverTimestamp() }));
});

test("guardian may set downtimes; child may not write them", async () => {
  await seedLink(newLink("g", { createdAt: Timestamp.now(), childUid: "c", lastHeartbeat: Timestamp.now() }));
  await assertSucceeds(updateDoc(doc(db("g"), "links", CODE), { downtimes: "[]", lastLimitsUpdate: serverTimestamp() }));
  const child = doc(db("c"), "links", CODE);
  // Child must not change downtimes to its own value (an identical write is a no-op and not an attack).
  await assertFails(updateDoc(child, { lastHeartbeat: serverTimestamp(), childDeviceName: "Sam", downtimes: "[{\"start\":1320,\"end\":420,\"days\":127}]" }));
});

test("a user can delete only its own account data, leaving a dates-only record", async () => {
  const record = (uid, id, extra = {}) => setDoc(doc(db(uid), "deletedAccounts", id),
    { createdAt: Timestamp.now(), deletedAt: serverTimestamp(), ...extra });
  const seed = () => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), "users", "u"), { email: "u@x.test" }));
  await seed();
  // Nobody can make an account premium, not even its owner.
  await assertFails(updateDoc(doc(db("u"), "users", "u"), { isParentalSubscribed: true }));
  await assertFails(setDoc(doc(db("new"), "users", "new"), { isCosmeticPackUnlocked: true }));
  await assertSucceeds(getDoc(doc(db("u"), "users", "u")));
  await assertFails(getDoc(doc(db("x"), "users", "u")));
  await assertFails(deleteDoc(doc(db("x"), "users", "u")));
  await assertSucceeds(deleteDoc(doc(db("u"), "users", "u")));
  await assertSucceeds(record("u", "u"));
  await assertFails(record("x", "u"));
  await assertFails(record("u", "u", { email: "u@x.test" }));
  await assertFails(record("u", "u", { deletedAt: minutesFromNow(-60) }));
  await assertFails(getDoc(doc(db("u"), "deletedAccounts", "u")));
  await assertFails(deleteDoc(doc(db("x"), "deletedAccounts", "u")));
  await assertSucceeds(deleteDoc(doc(db("u"), "deletedAccounts", "u")));
});

test("a deleted link reads as missing instead of denied", async () => {
  const snap = await assertSucceeds(getDoc(doc(db("c"), "links", CODE)));
  if (snap.exists()) throw new Error("expected no link");
  await assertFails(getDoc(doc(env.unauthenticatedContext().firestore(), "links", CODE)));
});
