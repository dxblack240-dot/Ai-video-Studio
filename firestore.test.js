const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_1";
const BOB_UID = "bob_creator_2";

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

test("Unauthenticated users cannot read or write user profile, cloudProjects, or customStyles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("cloudProjects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("customStyles").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Rogue",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User profile supports valid create and partial update while rejecting shadow keys and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Valid create (matches Kotlin UserProfile payload)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Ari Studio",
      photoUrl: "https://example.com/avatar.png",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Ari Film Director",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject shadow/ghost field injection (Shadow Update Test)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacker",
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' injected as document field
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      displayName: "Invalid",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("cloudProjects enforces owner-only CRUD, strict Kotlin schema, ID bounds, and future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty subcollection list query succeeds cleanly (no existing() trap)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").get()
  );

  // Valid Kotlin-mirrored project sync payload (NO @DocumentId 'id' key)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_majapahit_01").set({
      userId: ALICE_UID,
      projectId: "proj_majapahit_01",
      title: "Sejarah Kerajaan Majapahit",
      activeStyleId: "style_01_amber_anamorphic",
      durationMs: 60000,
      clipCount: 8,
      timelineJson: "{\"projectId\":\"proj_majapahit_01\"}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update of project succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_majapahit_01").update({
      title: "Majapahit Director Cut",
      durationMs: 65000,
      clipCount: 9,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user isolation: Bob cannot read, list, update, or delete Alice's cloudProjects
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cloudProjects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_majapahit_01").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_majapahit_01").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_majapahit_01").delete());

  // Reject future client timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_future").set({
      userId: ALICE_UID,
      projectId: "proj_future",
      title: "Future Clock",
      activeStyleId: "style_01_amber_anamorphic",
      durationMs: 1000,
      clipCount: 1,
      timelineJson: "{}",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject mismatched projectId or invalid ID chars
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_mismatch").set({
      userId: ALICE_UID,
      projectId: "different_id",
      title: "Mismatch",
      activeStyleId: "style_01_amber_anamorphic",
      durationMs: 1000,
      clipCount: 1,
      timelineJson: "{}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_majapahit_01").delete()
  );
});

test("customStyles allows owner create/list/update/delete and blocks cross-user reads or invalid sizes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customStyles").doc("custom_batik_noir").set({
      userId: ALICE_UID,
      slug: "custom_batik_noir",
      name: "Batik Gold Noir",
      category: "CINEMATIC",
      description: "Warm amber specular highlights over deep obsidian shadows",
      styleJson: "{\"id\":\"custom_batik_noir\"}",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customStyles").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customStyles").doc("custom_batik_noir").update({
      name: "Batik Gold Noir v2",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("customStyles").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("customStyles").doc("bob_inject").set({
      userId: BOB_UID,
      slug: "bob_inject",
      name: "Spoof",
      category: "CINEMATIC",
      styleJson: "{}",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Empty name fails validation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customStyles").doc("custom_empty_name").set({
      userId: ALICE_UID,
      slug: "custom_empty_name",
      name: "",
      category: "CINEMATIC",
      styleJson: "{}",
      createdAt: created,
      updatedAt: created,
    })
  );
});
