const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_builder_123";
const BOB_UID = "bob_builder_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(uid, timestamp = new Date(Date.now() - 2000)) {
  return {
    userId: uid,
    appName: "Acme Store",
    packageName: "com.acme.storeapp",
    websiteUrl: "https://acme.example.com",
    versionName: "1.0.0",
    versionCode: 1,
    status: "READY",
    primaryColorHex: "#4F46E5",
    splashColorHex: "#0F172A",
    iconBgHex: "#4F46E5",
    iconGlyph: "ROCKET",
    orientation: "PORTRAIT",
    statusBarStyle: "LIGHT_ICONS",
    externalLinkMode: "EXTERNAL_BROWSER",
    userAgentMode: "MOBILE_DEFAULT",
    customUserAgent: "",
    splashDurationMs: 1200,
    javascriptEnabled: true,
    domStorageEnabled: true,
    pullToRefreshEnabled: true,
    zoomControlsEnabled: false,
    fullscreenMode: false,
    splashScreenEnabled: true,
    showTopBar: true,
    showBottomNav: true,
    bottomNavEntries: ["Home|/", "Shop|/shop"],
    permCamera: false,
    permLocation: false,
    permMicrophone: false,
    permFileUpload: true,
    customCss: "body { -webkit-tap-highlight-color: transparent; }",
    customJs: "console.log('Web2APK ready');",
    buildCount: 0,
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validBuildPayload(uid, projectId, timestamp = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    projectId,
    appName: "Acme Store",
    packageName: "com.acme.storeapp",
    versionName: "1.0.0",
    versionCode: 1,
    artifactName: "acme-store-v1.0.0-android.zip",
    exportTarget: "SAVED_ZIP",
    fileCount: 15,
    archiveSizeBytes: 24576,
    status: "COMPLETED",
    createdAt: timestamp,
  };
}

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

test("Unauthenticated users cannot read or write projects or builds", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/builds`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID))
  );
});

test("Owner can create, list, update config, increment buildCount, and delete project", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const projRef = aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`);

  // Create
  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID, created)));

  // List matches Kotlin repository query
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  // Action 1: Update configuration (preserves createdAt and buildCount)
  await assertSucceeds(
    projRef.update({
      appName: "Acme Store Pro",
      versionCode: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Increment buildCount by 1 on build export
  await assertSucceeds(
    projRef.update({
      buildCount: 1,
      status: "READY",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete
  await assertSucceeds(projRef.delete());
});

test("Rejects shadow fields, @DocumentId id key, invalid packageName, future timestamp, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Reject extra @DocumentId 'id' field on create
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_bad_id`).set({
      ...validProjectPayload(ALICE_UID, created),
      id: "proj_bad_id",
    })
  );

  // Reject ghost/shadow field
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_ghost`).set({
      ...validProjectPayload(ALICE_UID, created),
      isVerified: true,
    })
  );

  // Reject invalid packageName
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_pkg`).set({
      ...validProjectPayload(ALICE_UID, created),
      packageName: "Invalid Package!",
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_future`).set(
      validProjectPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Reject immutable createdAt mutation and jumping buildCount by +5
  const projRef = aliceDb.doc(`users/${ALICE_UID}/projects/proj_ok`);
  await assertSucceeds(projRef.set(validProjectPayload(ALICE_UID, created)));
  await assertFails(
    projRef.update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    projRef.update({
      buildCount: 5,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation: Bob cannot read, list, update, or delete Alice's projects or builds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_1`).set(validProjectPayload(ALICE_UID))
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/builds/build_1`).set(validBuildPayload(ALICE_UID, "proj_1"))
  );

  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/projects/proj_1`).update({
      appName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_1`).delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/builds`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/builds/build_1`).delete());
});

test("Build records require existing parent project and are immutable after creation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Orphaned build record without parent project must fail
  await assertFails(
    aliceDb
      .doc(`users/${ALICE_UID}/builds/build_orphan`)
      .set(validBuildPayload(ALICE_UID, "missing_proj"))
  );

  // Create parent project first
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_parent`).set(validProjectPayload(ALICE_UID))
  );

  // Now creating build record succeeds
  const buildRef = aliceDb.doc(`users/${ALICE_UID}/builds/build_valid`);
  await assertSucceeds(buildRef.set(validBuildPayload(ALICE_UID, "proj_parent")));

  // List builds succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/builds`).get());

  // Updating terminal build record fails
  await assertFails(buildRef.update({ appName: "Tampered" }));

  // Owner can delete build log
  await assertSucceeds(buildRef.delete());
});
