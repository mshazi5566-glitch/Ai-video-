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

function validProjectPayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Neon Rain Chase",
    prompt: "A lone courier races through rain-slicked neon alleys to deliver a glowing core.",
    storyArcSummary: "Act 1 rooftop drop, Act 2 alley pursuit, Act 3 sunrise delivery.",
    targetDurationSeconds: 60,
    aspectRatio: "16:9",
    resolution: "1080p",
    videoStyle: "Cinematic",
    audioEnabled: true,
    dialogueEnabled: true,
    musicEnabled: true,
    sfxEnabled: true,
    musicStyle: "Cinematic Score",
    voiceSetting: "Natural",
    veoModel: "veo-3.1-generate-preview",
    characterBible: "Maya: East Asian woman, 26, short bob haircut, crimson technical jacket, silver visor.",
    characterProfilesSummary: "Maya: crimson technical jacket [Voice: Natural]",
    sceneContinuityBible: "Rain-soaked neo-Tokyo alleys, wet asphalt reflections, teal and amber neon lighting.",
    status: "PLANNING",
    sceneCount: 8,
    completedSceneCount: 0,
    referenceCount: 1,
    characterRefCount: 1,
    exportedWidth: 1920,
    exportedHeight: 1080,
    sourceResolution: "1920x1080 (Veo 3.1)",
    exportedResolutionLabel: "Native 1080p Full HD (1920×1080)",
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function validScenePayload(uid, projectId, sceneIndex = 0, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    projectId,
    sceneIndex,
    title: "Opening Rooftop Reveal",
    visualPrompt: "Wide tracking shot of Maya in her crimson jacket looking over a neon city in rain.",
    cameraMotion: "Slow dolly push-in",
    lightingNote: "Teal skylight contrasted with warm amber street glow",
    dialogueScript: "The signal started at midnight.",
    voiceProfile: "Natural",
    audioCue: "Steady rain, distant sirens, deep synth pulse",
    clipDurationSeconds: 8,
    trimEndMs: 8000,
    transitionType: "crossfade",
    status: "PLANNED",
    lastFramePath: "/data/user/0/app/files/projects/proj_1/scene_0_lastframe.jpg",
    attemptCount: 0,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write projects or scenes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .set(validProjectPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .collection("scenes")
      .doc("scene_0")
      .set(validScenePayload(ALICE_UID, "proj_1", 0))
  );
});

test("Owner can create, list, partially update, and delete project & scenes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_1");

  await assertSucceeds(projectRef.set(validProjectPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .orderBy("updatedAt", "desc")
      .get()
  );

  await assertSucceeds(
    projectRef.update({
      status: "GENERATING",
      completedSceneCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const sceneRef = projectRef.collection("scenes").doc("scene_0");
  await assertSucceeds(sceneRef.set(validScenePayload(ALICE_UID, "proj_1", 0)));
  await assertSucceeds(
    projectRef.collection("scenes").orderBy("sceneIndex", "asc").get()
  );
  await assertSucceeds(
    sceneRef.update({
      status: "COMPLETED",
      localVideoPath: "/data/user/0/app/files/projects/proj_1/scene_0.mp4",
      actualDurationMs: 8000,
      attemptCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(sceneRef.delete());
  await assertSucceeds(projectRef.delete());
});

test("Cross-user access is denied for projects and scenes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .set(validProjectPayload(BOB_UID));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("projects")
      .doc("bob_proj")
      .collection("scenes")
      .doc("scene_0")
      .set(validScenePayload(BOB_UID, "bob_proj", 0));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobProjRef = aliceDb
    .collection("users")
    .doc(BOB_UID)
    .collection("projects")
    .doc("bob_proj");

  await assertFails(bobProjRef.get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("projects").get()
  );
  await assertFails(bobProjRef.update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(bobProjRef.collection("scenes").get());
  await assertFails(bobProjRef.collection("scenes").doc("scene_0").get());
});

test("Schema validation blocks extra id field, invalid duration, future timestamp, and immutable mutation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projects = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  // Reject @DocumentId `id` field
  await assertFails(
    projects.doc("proj_bad_id").set(validProjectPayload(ALICE_UID, { id: "proj_bad_id" }))
  );
  // Reject unsupported duration
  await assertFails(
    projects.doc("proj_bad_dur").set(validProjectPayload(ALICE_UID, { targetDurationSeconds: 45 }))
  );
  // Reject future timestamp
  await assertFails(
    projects
      .doc("proj_future")
      .set(validProjectPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );
  // Create valid project then test immutable guards
  await assertSucceeds(projects.doc("proj_ok").set(validProjectPayload(ALICE_UID)));
  await assertFails(
    projects.doc("proj_ok").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    projects.doc("proj_ok").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    projects.doc("proj_ok").update({
      unexpectedGhostField: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Scene validation enforces clip duration enum and projectId integrity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const scenes = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_ok")
    .collection("scenes");

  await assertFails(
    scenes.doc("scene_bad_dur").set(validScenePayload(ALICE_UID, "proj_ok", 0, { clipDurationSeconds: 10 }))
  );
  await assertFails(
    scenes.doc("scene_bad_proj").set(validScenePayload(ALICE_UID, "wrong_proj", 0))
  );
  await assertFails(
    scenes.doc("scene_bad_voice").set(validScenePayload(ALICE_UID, "proj_ok", 0, { voiceProfile: 123 }))
  );
});

test("Upgraded project optional fields reject invalid types and out-of-range values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const projects = aliceDb.collection("users").doc(ALICE_UID).collection("projects");

  await assertFails(
    projects.doc("proj_bad_width").set(validProjectPayload(ALICE_UID, { exportedWidth: 99999 }))
  );
  await assertFails(
    projects.doc("proj_bad_music").set(validProjectPayload(ALICE_UID, { musicStyle: "x".repeat(81) }))
  );
  await assertFails(
    projects.doc("proj_bad_dialogue").set(validProjectPayload(ALICE_UID, { dialogueEnabled: "yes" }))
  );
  await assertFails(
    projects.doc("proj_bad_sfx").set(validProjectPayload(ALICE_UID, { sfxEnabled: 1 }))
  );
});

const ADMIN_UID = "owner_admin_001";
const ADMIN_AUTH_TOKEN = { email: "mshazi5566@gmail.com", email_verified: true };

function validUserProfile(uid, overrides = {}) {
  const ts = new Date(Date.now() - 5000);
  return {
    userId: uid,
    email: "alice@example.com",
    displayName: "Alice Creator",
    photoUrl: "https://example.com/alice.png",
    role: "user",
    credits: 100,
    lifetimeGrantedCredits: 100,
    totalCreditsSpent: 0,
    completedVideosCount: 0,
    downloadCount: 0,
    unlimitedEligible: false,
    createdAt: ts,
    updatedAt: ts,
    lastSignInAt: ts,
    ...overrides,
  };
}

function validPolicy(overrides = {}) {
  return {
    unlimitedCreditsMode: true,
    unlimitedAppliesToAll: true,
    starterCredits: 100,
    freeTierEnabled: true,
    emergencyShutdown: false,
    spendingLimitUsd: 50,
    estimatedSpendUsd: 0,
    totalOwnerFundedRuns: 0,
    totalCreditsGrantedByAdmin: 0,
    updatedByEmail: "mshazi5566@gmail.com",
    updatedAt: new Date(Date.now() - 1000),
    ...overrides,
  };
}

test("User profile signup enforces starter credits, blocks self-promotion and tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID);

  // Reject inflated starter credits
  await assertFails(aliceRef.set(validUserProfile(ALICE_UID, { credits: 9999, lifetimeGrantedCredits: 9999 })));
  // Reject self-granted admin role
  await assertFails(aliceRef.set(validUserProfile(ALICE_UID, { role: "admin" })));
  // Reject self-granted unlimited eligibility
  await assertFails(aliceRef.set(validUserProfile(ALICE_UID, { unlimitedEligible: true })));

  // Valid starter signup succeeds
  await assertSucceeds(aliceRef.set(validUserProfile(ALICE_UID)));

  // Reject self-increasing credits
  await assertFails(aliceRef.update({ credits: 200, updatedAt: new Date(Date.now() - 1000) }));
  // Reject arbitrary deduction mismatching totalCreditsSpent
  await assertFails(aliceRef.update({ credits: 50, totalCreditsSpent: 0, updatedAt: new Date(Date.now() - 1000) }));
  // Reject self-enabling unlimitedEligible
  await assertFails(aliceRef.update({ unlimitedEligible: true, updatedAt: new Date(Date.now() - 1000) }));

  // Valid 60s video credit deduction (-50 credits, +50 totalCreditsSpent) succeeds
  await assertSucceeds(
    aliceRef.update({ credits: 50, totalCreditsSpent: 50, updatedAt: new Date(Date.now() - 1000) })
  );

  // Valid download counter increment (+1) & download record
  await assertSucceeds(aliceRef.update({ downloadCount: 1, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(
    aliceRef.collection("downloads").doc("dl_1").set({
      userId: ALICE_UID,
      projectId: "proj_1",
      projectTitle: "Neon Chase",
      resolutionLabel: "Native 1080p Full HD",
      durationMs: 60000,
      savedAt: new Date(Date.now() - 1000),
    })
  );

  // Regular user can log VIDEO_CHARGE or UNLIMITED_RUN, but CANNOT forge OWNER_BONUS
  const txCol = aliceRef.collection("credit_transactions");
  await assertSucceeds(
    txCol.doc("tx_charge").set({
      userId: ALICE_UID,
      type: "VIDEO_CHARGE",
      amount: -50,
      balanceAfter: 50,
      description: "Generated: Neon Chase (60s)",
      projectId: "proj_1",
      durationSeconds: 60,
      estimatedCostUsd: 2.4,
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    txCol.doc("tx_unlimited").set({
      userId: ALICE_UID,
      type: "UNLIMITED_RUN",
      amount: 0,
      balanceAfter: 50,
      description: "Unlimited run: Neon Chase (60s)",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    txCol.doc("tx_fake_bonus").set({
      userId: ALICE_UID,
      type: "OWNER_BONUS",
      amount: 500,
      balanceAfter: 550,
      description: "Fake bonus",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Only verified admin can modify credits_policy, grant bonus credits, and read all users", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const unverifiedAdminDb = testEnv.authenticatedContext("fake_admin", { email: "mshazi5566@gmail.com", email_verified: false }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, ADMIN_AUTH_TOKEN).firestore();

  // Regular user & unverified email CANNOT modify policy or list users
  await assertFails(aliceDb.collection("config").doc("credits_policy").set(validPolicy()));
  await assertFails(unverifiedAdminDb.collection("config").doc("credits_policy").set(validPolicy()));
  await assertFails(aliceDb.collection("users").get());

  // Verified admin CAN create/update policy
  await assertSucceeds(adminDb.collection("config").doc("credits_policy").set(validPolicy()));
  // Regular user CAN read policy
  await assertSucceeds(aliceDb.collection("config").doc("credits_policy").get());

  // Setup Alice profile & verify admin can grant bonus credits + toggle unlimitedEligible + list users
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID)));
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      credits: 200,
      lifetimeGrantedCredits: 200,
      unlimitedEligible: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).collection("credit_transactions").doc("tx_admin_bonus").set({
      userId: ALICE_UID,
      type: "OWNER_BONUS",
      amount: 100,
      balanceAfter: 200,
      description: "Owner bonus (+100 credits)",
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(adminDb.collectionGroup("credit_transactions").get());
});
