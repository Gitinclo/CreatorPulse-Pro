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

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProjectPayload(overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    title: "4K 120 FPS Camera Workflow Breakdown",
    niche: "Filmmaking & Tech",
    aspectRatio: "16:9",
    targetFrameRate: 120,
    scenes: [
      { id: "scene-1", narration: "Hook narration", durationSec: 8 },
    ],
    seoMetadata: {
      tags: ["4k120", "creator", "youtube"],
    },
    containsSyntheticMedia: true,
    selfDeclaredMadeForKids: false,
    originalityScore: 92,
    adSuitabilityPassed: true,
    status: "DRAFT",
    createdAt: now,
    updatedAt: now,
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Default Deny & Unauthenticated Access rejected across all paths", async () => {
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(anonDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    anonDb.collection("users").doc(ALICE_UID).set({
      displayName: "Anon",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    anonDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj-1").get()
  );
  await assertFails(
    anonDb.collection("arbitrary_collection").doc("doc-1").set({ hello: "world" })
  );
});

test("User Profile (/users/{userId}): owner CRUD, immutable createdAt, rejects future timestamp & cross-user", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      displayName: "Alice Creator",
      email: "alice@example.com",
      ageAssured: true,
      preferredFormat: "16:9",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredFormat: "9:16",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost privilege field
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      displayName: "Bob",
      isAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read/write/delete rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijacked", updatedAt: now }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());
});

test("Projects (/users/{userId}/projects/{projectId}): 4K 120/60 FPS lifecycle and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const projRef = aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("proj-1");

  await assertSucceeds(projRef.set(validProjectPayload()));
  await assertSucceeds(projRef.get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertSucceeds(
    projRef.update({
      targetFrameRate: 60,
      status: "RENDERED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unsupported frame rate (must be 60 or 120)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("bad-fps")
      .set(validProjectPayload({ targetFrameRate: 30 }))
  );

  // Missing explicit COPPA selfDeclaredMadeForKids flag
  const missingCoppa = validProjectPayload();
  delete missingCoppa.selfDeclaredMadeForKids;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("no-coppa")
      .set(missingCoppa)
  );

  // Originality score > 100
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").doc("bad-score")
      .set(validProjectPayload({ originalityScore: 105 }))
  );

  // Cross-user write rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").doc("bob-inject")
      .set(validProjectPayload())
  );

  await assertSucceeds(projRef.delete());
});

test("Append-Only Compliance Trails (rights_ledger, consent_logs, cost_metering)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // 1. rights_ledger
  const rightsRef = aliceDb.collection("users").doc(ALICE_UID).collection("rights_ledger").doc("entry-1");
  await assertSucceeds(
    rightsRef.set({
      projectId: "proj-1",
      assetType: "VOICE",
      sourceModelOrLicense: "gemini-3.8-flash-tts (Commercial API Terms)",
      commercialRightsAttested: true,
      assetSha256: "a".repeat(64),
      createdAt: now,
    })
  );
  await assertFails(rightsRef.update({ commercialRightsAttested: false }));
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("rights_ledger").doc("bad-sha").set({
      assetType: "IMAGE",
      sourceModelOrLicense: "gemini-nano-banana-2.1",
      commercialRightsAttested: true,
      assetSha256: "too-short",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("rights_ledger").doc("entry-1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("rights_ledger").doc("entry-1").delete());
  await assertSucceeds(rightsRef.delete());

  // 2. consent_logs
  const consentRef = aliceDb.collection("users").doc(ALICE_UID).collection("consent_logs").doc("log-1");
  await assertSucceeds(
    consentRef.set({
      biometricVoiceConsent: true,
      processorDisclosureVersion: "2026.12",
      consentAction: "GRANTED",
      consentScope: "voice_synthesis",
      createdAt: now,
    })
  );
  await assertFails(consentRef.update({ biometricVoiceConsent: false }));
  await assertSucceeds(consentRef.delete());

  // 3. cost_metering (USD fiat only)
  const meterRef = aliceDb.collection("users").doc(ALICE_UID).collection("cost_metering").doc("meter-1");
  await assertSucceeds(
    meterRef.set({
      projectId: "proj-1",
      currency: "USD",
      textTokensUsd: 0.04,
      ttsAudioUsd: 0.12,
      imageRendersUsd: 0.25,
      computeTimeUsd: 0.08,
      totalEstimatedUsd: 0.49,
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("cost_metering").doc("bad-currency").set({
      currency: "GEMS",
      textTokensUsd: 0,
      ttsAudioUsd: 0,
      imageRendersUsd: 0,
      computeTimeUsd: 0,
      totalEstimatedUsd: 0,
      createdAt: now,
    })
  );
  await assertFails(meterRef.update({ totalEstimatedUsd: 0 }));
  await assertSucceeds(meterRef.delete());
});

test("Server-Managed Collections (entitlements, media_jobs, private_tokens)", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("play_pro").set({
      tier: "PRO",
      active: true,
      verifiedAt: new Date(Date.now() - 1000),
    });
    await adminDb.collection("users").doc(ALICE_UID).collection("media_jobs").doc("job-1").set({
      status: "COMPLETED",
      outputPath: "users/alice_123/media/clip-1.mp4",
    });
    await adminDb.collection("users").doc(ALICE_UID).collection("private_tokens").doc("youtube").set({
      encryptedRefreshToken: "kms-ciphertext-blob",
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Owner read-only on entitlements and media_jobs
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("play_pro").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("media_jobs").doc("job-1").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("forged").set({ tier: "PRO", active: true })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("play_pro").update({ tier: "ULTRA" })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("play_pro").delete()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("media_jobs").doc("job-1").update({ status: "HACKED" })
  );

  // Cross-user read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("play_pro").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("media_jobs").doc("job-1").get());

  // Zero client access on private_tokens
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("private_tokens").doc("youtube").get());
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("private_tokens").doc("youtube").set({ encryptedRefreshToken: "x" })
  );
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("private_tokens").doc("youtube").delete());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private_tokens").doc("youtube").get());
});
