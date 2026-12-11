const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_jarvis_123";
const BOB_UID = "bob_jarvis_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write profile, memories, or reminders", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("reminders").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      category: "preference",
      memoryKey: "Coffee",
      memoryValue: "Black coffee",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated owner: valid UserProfile create and partial update succeed; shadow/immutable fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Tony Stark",
      preferredWakePhrase: "Hey Jarvis",
      preferredModel: "gemini-4-hydrogen",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredModel: "gemini-3.8-flash",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Future Bob",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Authenticated owner: CloudMemory create, list, update, delete mirror Kotlin repository", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const memoriesRef = aliceDb.collection("users").doc(ALICE_UID).collection("memories");

  // List empty subcollection succeeds without PERMISSION_DENIED
  await assertSucceeds(memoriesRef.get());

  await assertSucceeds(
    memoriesRef.doc("mem_pref_1").set({
      userId: ALICE_UID,
      category: "preference",
      memoryKey: "Workspace",
      memoryValue: "Dark HUD mode preferred",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    memoriesRef.doc("mem_pref_1").update({
      memoryValue: "Dark cyan HUD mode preferred",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId "id" key in payload
  await assertFails(
    memoriesRef.doc("mem_bad_id").set({
      id: "mem_bad_id",
      userId: ALICE_UID,
      category: "preference",
      memoryKey: "Bad",
      memoryValue: "Should reject id field",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid category enum
  await assertFails(
    memoriesRef.doc("mem_bad_cat").set({
      userId: ALICE_UID,
      category: "admin_secret",
      memoryKey: "Bad",
      memoryValue: "Invalid category",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject oversized memoryValue (>500 chars)
  await assertFails(
    memoriesRef.doc("mem_oversize").set({
      userId: ALICE_UID,
      category: "context",
      memoryKey: "Long",
      memoryValue: "x".repeat(501),
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(memoriesRef.doc("mem_pref_1").delete());
});

test("Authenticated owner: CloudReminder optional notes omission & toggle update succeed; null notes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const remindersRef = aliceDb.collection("users").doc(ALICE_UID).collection("reminders");

  // Optional notes omitted (matches Kotlin .filterValues { it != null })
  await assertSucceeds(
    remindersRef.doc("rem_1").set({
      userId: ALICE_UID,
      title: "Morning briefing",
      completed: false,
      triggerAtMs: Date.now() + 3600000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    remindersRef.doc("rem_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Explicit null notes rejected by rules (Kotlin filters out null values)
  await assertFails(
    remindersRef.doc("rem_null_notes").set({
      userId: ALICE_UID,
      title: "Invalid null notes",
      notes: null,
      completed: false,
      triggerAtMs: Date.now() + 3600000,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's data", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bobRef = context.firestore().collection("users").doc(BOB_UID);
    const created = new Date(Date.now() - 10000);
    await bobRef.set({
      userId: BOB_UID,
      displayName: "Bob",
      createdAt: created,
      updatedAt: created,
    });
    await bobRef.collection("memories").doc("bob_mem").set({
      userId: BOB_UID,
      category: "context",
      memoryKey: "Secret",
      memoryValue: "Bob private fact",
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("memories").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("memories").doc("bob_mem").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("memories").doc("bob_mem").update({
      memoryValue: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("memories").doc("bob_mem").delete());

  // Spoofed userId inside Alice's own subcollection must also fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("spoof").set({
      userId: BOB_UID,
      category: "context",
      memoryKey: "Spoof",
      memoryValue: "Fake owner",
      createdAt: new Date(Date.now() - 5000),
      updatedAt: new Date(Date.now() - 5000),
    })
  );
});
