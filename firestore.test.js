const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_studio_01";
const BOB_UID = "bob_studio_02";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated context is rejected across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("cloudProjects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("presets").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("cloudExports").get());
});

test("Authenticated owner: profile, cloudProjects, presets & cloudExports CRUD + negative checks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Create Profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Boss",
      studioHandle: "@aliceboss",
      defaultAspectRatio: "16:9",
      proTier: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update Profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultAspectRatio: "9:16",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow field injection must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Future Spoof",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Create Cloud Project Backup (native map, no id field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_1").set({
      userId: ALICE_UID,
      name: "Cinema Vlog Cut",
      projectType: "VIDEO",
      aspectRatio: "16:9",
      resolutionLabel: "1080p",
      durationMs: 24000,
      clipCount: 3,
      configMap: { lutName: "TEAL_ORANGE", fps: 60, chromaEnabled: true },
      tags: ["vlog", "4k"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // @DocumentId `id` key leakage must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_bad").set({
      id: "proj_bad",
      userId: ALICE_UID,
      name: "Bad",
      projectType: "VIDEO",
      aspectRatio: "16:9",
      resolutionLabel: "1080p",
      durationMs: 1000,
      clipCount: 1,
      configMap: {},
      createdAt: now,
      updatedAt: now,
    })
  );

  // List subcollection succeeds for Alice, fails for Bob
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cloudProjects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("cloudProjects").doc("proj_1").get());

  // Create Preset & Cloud Export
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("presets").doc("preset_1").set({
      userId: ALICE_UID,
      title: "VN Cyber Ramp",
      category: "LUT",
      lutName: "CYBER_NEON",
      speedPreset: "HERO_RAMP",
      transitionName: "FLASH",
      aspectRatio: "9:16",
      brightness: 0.08,
      contrast: 0.15,
      saturation: 22.0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("cloudExports").doc("exp_1").set({
      userId: ALICE_UID,
      projectName: "Cinema Vlog Cut",
      mediaType: "VIDEO",
      format: "MP4",
      resolution: "1080p 60fps",
      fileSizeBytes: 18420000,
      createdAt: now,
      updatedAt: now,
    })
  );
});
