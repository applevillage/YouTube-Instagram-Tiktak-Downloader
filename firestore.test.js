const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

test("Unauthenticated user cannot read or write user profile or history", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("history").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("item_1")
      .set({
        userId: ALICE_UID,
        title: "Test Video",
        author: "Creator",
        platform: "YOUTUBE",
        qualityLabel: "720p",
        formatExt: "mp4",
        sourceUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        status: "QUEUED",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Authenticated owner can create, update, list, and delete their own profile and history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ali Rezaei",
      email: "ali@example.com",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_1")
      .set({
        userId: ALICE_UID,
        title: "ریلز آموزشی",
        author: "@dr_unlock",
        platform: "INSTAGRAM",
        qualityLabel: "HD",
        formatExt: "mp4",
        sourceUrl: "https://www.instagram.com/reel/AbCdEf12345/",
        thumbnailUrl: "https://example.com/thumb.jpg",
        status: "QUEUED",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .orderBy("createdAt", "desc")
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_1")
      .update({
        status: "COMPLETED",
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_1")
      .delete()
  );
});

test("Cross-user isolation and shadow/immutable/timestamp abuse are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_1")
      .set({
        userId: ALICE_UID,
        title: "Alice Video",
        author: "Channel",
        platform: "YOUTUBE",
        qualityLabel: "720p",
        formatExt: "mp4",
        sourceUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        status: "COMPLETED",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user read/list/write/delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("history").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_1")
      .delete()
  );

  // Reject @DocumentId 'id' field inside payload or shadow field
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_shadow")
      .set({
        id: "hist_shadow",
        userId: ALICE_UID,
        title: "Shadow",
        author: "Channel",
        platform: "YOUTUBE",
        qualityLabel: "720p",
        formatExt: "mp4",
        sourceUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        status: "QUEUED",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_future")
      .set({
        userId: ALICE_UID,
        title: "Future",
        author: "Channel",
        platform: "YOUTUBE",
        qualityLabel: "720p",
        formatExt: "mp4",
        sourceUrl: "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        status: "QUEUED",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: created,
      })
  );

  // Reject mutating immutable createdAt or sourceUrl on update
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("hist_1")
      .update({
        createdAt: new Date(Date.now() - 1000),
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});
