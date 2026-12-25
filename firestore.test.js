const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_EMAIL = "garmarmar293@gmail.com";
const OWNER_UID = "owner_uid_pinned_01";
const VALID_KEY = "MAMO-9F4K-7X2Q-8B1M";
const LEGACY_KEY = "MAMO-LEGC-1122-3344";
const SHORT_KEY = "MAMO-123";
const FP_HEX_A = "a".repeat(64);
const FP_HEX_B = "b".repeat(64);
const SIG_HEX = "c".repeat(64);
const APP_PKG = "com.aistudio.mamoaccounting.k7m2px";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function ownerDbWithRegistry(uid = OWNER_UID, claims = {}) {
  return testEnv
    .authenticatedContext(uid, {
      email: OWNER_EMAIL,
      email_verified: true,
      ...claims,
    })
    .firestore();
}

async function seedOwnerRegistry(uid = OWNER_UID, active = true) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("app_config").doc("owner_registry").set({
      ownerUid: uid,
      ownerEmail: OWNER_EMAIL,
      role: "SUPER_OWNER",
      active,
      registeredAt: new Date(Date.now() - 5000),
    });
  });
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

test("Owner registry can be bootstrapped once by verified owner and cannot be hijacked, updated, listed, or deleted", async () => {
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const customerDb = testEnv
    .authenticatedContext("customer_uid", {
      email: "customer@gmail.com",
      email_verified: true,
    })
    .firestore();
  const ownerDb = ownerDbWithRegistry(OWNER_UID);

  // Non-owners cannot create or read owner_registry
  await assertFails(
    anonDb.collection("app_config").doc("owner_registry").set({
      ownerUid: "anon",
      ownerEmail: OWNER_EMAIL,
      role: "SUPER_OWNER",
      active: true,
      registeredAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(customerDb.collection("app_config").doc("owner_registry").get());

  // Verified owner bootstraps owner_registry once
  await assertSucceeds(
    ownerDb.collection("app_config").doc("owner_registry").set({
      ownerUid: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      role: "SUPER_OWNER",
      active: true,
      registeredAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(ownerDb.collection("app_config").doc("owner_registry").get());

  // Overwriting, updating, deleting, or listing owner_registry fails even for owner
  await assertFails(ownerDb.collection("app_config").get());
  await assertFails(
    ownerDb.collection("app_config").doc("owner_registry").update({ active: false })
  );
  await assertFails(ownerDb.collection("app_config").doc("owner_registry").delete());

  // Different UID even with matching email claim fails to read or recreate registry
  const impostorOwnerDb = ownerDbWithRegistry("impostor_uid_999");
  await assertFails(impostorOwnerDb.collection("app_config").doc("owner_registry").get());
  await assertFails(impostorOwnerDb.collection("licenses").get());
});

test("Email alone without UID pin or custom claim, and revoked active=false owner registry, are denied", async () => {
  await seedOwnerRegistry(OWNER_UID, true);

  // Different UID claiming same email (without custom claim) is denied
  const spoofedEmailDb = ownerDbWithRegistry("wrong_uid");
  await assertFails(spoofedEmailDb.collection("licenses").get());
  await assertFails(
    spoofedEmailDb.collection("licenses").doc(VALID_KEY).set({
      used: false,
      createdAt: new Date(Date.now() - 1000),
      createdBy: OWNER_EMAIL,
    })
  );

  // Revoke owner in registry -> pinned UID immediately loses admin access
  await seedOwnerRegistry(OWNER_UID, false);
  const revokedOwnerDb = ownerDbWithRegistry(OWNER_UID);
  await assertFails(revokedOwnerDb.collection("licenses").get());
  await assertFails(revokedOwnerDb.collection("admin_audit_logs").get());

  // Custom claim { admin: true } works for the verified owner email
  const claimOwnerDb = ownerDbWithRegistry(OWNER_UID, { admin: true });
  await assertSucceeds(claimOwnerDb.collection("licenses").get());
});

test("Unauthenticated clients and non-owner Google users cannot list, create, or delete license documents or audit logs", async () => {
  await seedOwnerRegistry(OWNER_UID, true);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("licenses").doc(VALID_KEY).set({
      used: false,
      note: "زبون حلب",
    });
  });

  const anonDb = testEnv.unauthenticatedContext().firestore();
  const otherUserDb = testEnv
    .authenticatedContext("customer_uid", {
      email: "customer@gmail.com",
      email_verified: true,
    })
    .firestore();
  const unverifiedOwnerDb = testEnv
    .authenticatedContext(OWNER_UID, {
      email: OWNER_EMAIL,
      email_verified: false,
    })
    .firestore();

  for (const db of [anonDb, otherUserDb, unverifiedOwnerDb]) {
    await assertFails(db.collection("licenses").get());
    await assertFails(
      db.collection("licenses").doc("MAMO-FORGED-KEY-9999").set({
        used: false,
        createdAt: new Date(Date.now() - 1000),
      })
    );
    await assertFails(db.collection("licenses").doc(VALID_KEY).delete());
    await assertFails(db.collection("admin_audit_logs").get());
    await assertFails(
      db.collection("admin_audit_logs").doc("log_forged_01").set({
        action: "GENERATE_LICENSE",
        details: "forged",
        actorUid: "x",
        actorEmail: OWNER_EMAIL,
        createdAt: new Date(Date.now() - 1000),
      })
    );
  }
});

test("Verified owner can create typed licenses, monitor list, revoke/restore used licenses, log immutable audit events, and delete unused keys", async () => {
  await seedOwnerRegistry(OWNER_UID, true);
  const ownerDb = ownerDbWithRegistry(OWNER_UID);
  const generatedRef = ownerDb.collection("licenses").doc(VALID_KEY);

  await assertSucceeds(
    generatedRef.set({
      used: false,
      createdAt: new Date(Date.now() - 1000),
      note: "ورشة النور",
      createdBy: OWNER_EMAIL,
      licenseType: "ANNUAL",
      durationDays: 365,
      revoked: false,
    })
  );

  // Append-only audit log
  const logRef = ownerDb.collection("admin_audit_logs").doc("audit_log_001");
  await assertSucceeds(
    logRef.set({
      action: "GENERATE_LICENSE",
      licenseKey: VALID_KEY,
      details: "توليد مفتاح سنوي لورشة النور",
      actorUid: OWNER_UID,
      actorEmail: OWNER_EMAIL,
      createdAt: new Date(Date.now() - 900),
    })
  );
  await assertSucceeds(ownerDb.collection("admin_audit_logs").get());
  await assertFails(logRef.update({ details: "tampered" }));
  await assertFails(logRef.delete());

  // Customer redeems the generated key once
  const customerDb = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(
    customerDb.collection("licenses").doc(VALID_KEY).update({
      used: true,
      deviceFingerprint: FP_HEX_A,
      activatedAt: new Date(Date.now() - 500),
      lastSeenAt: new Date(Date.now() - 500),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
      note: "ورشة النور",
      createdBy: OWNER_EMAIL,
      licenseType: "ANNUAL",
      durationDays: 365,
      revoked: false,
    })
  );

  // Heartbeat with matching fingerprint succeeds; mismatched fingerprint fails
  await assertSucceeds(
    customerDb.collection("licenses").doc(VALID_KEY).update({
      deviceFingerprint: FP_HEX_A,
      lastSeenAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    customerDb.collection("licenses").doc(VALID_KEY).update({
      deviceFingerprint: FP_HEX_B,
      lastSeenAt: new Date(Date.now() - 200),
    })
  );

  // Owner revokes the activated license -> customer heartbeat immediately denied
  await assertSucceeds(
    generatedRef.update({
      revoked: true,
      revokedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    customerDb.collection("licenses").doc(VALID_KEY).update({
      deviceFingerprint: FP_HEX_A,
      lastSeenAt: new Date(Date.now() - 50),
    })
  );

  // Non-owner cannot revoke or restore
  await assertFails(
    customerDb.collection("licenses").doc(VALID_KEY).update({
      revoked: false,
      revokedAt: new Date(Date.now() - 50),
    })
  );

  // Owner cannot delete activated key, can delete unused key
  await assertFails(generatedRef.delete());
  const unusedRef = ownerDb.collection("licenses").doc("MAMO-TEMP-1122-3344");
  await assertSucceeds(
    unusedRef.set({
      used: false,
      createdAt: new Date(Date.now() - 500),
      createdBy: OWNER_EMAIL,
    })
  );
  await assertSucceeds(unusedRef.delete());
});

test("Legacy customer keys without licenseType/durationDays/revoked remain redeemable once and locked afterward", async () => {
  await seedOwnerRegistry(OWNER_UID, true);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("licenses").doc(LEGACY_KEY).set({
      used: false,
      note: "عميل قديم",
      createdAt: new Date(Date.now() - 2000),
      createdBy: OWNER_EMAIL,
    });
  });

  const clientDb = testEnv.unauthenticatedContext().firestore();
  const docRef = clientDb.collection("licenses").doc(LEGACY_KEY);

  const snap = await assertSucceeds(docRef.get());
  if (!snap.exists || snap.data().used !== false) {
    throw new Error("Expected unused legacy license document");
  }

  await assertSucceeds(
    docRef.update({
      used: true,
      deviceFingerprint: FP_HEX_A,
      activatedAt: new Date(Date.now() - 1000),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
    })
  );

  await assertFails(docRef.get());
  await assertFails(
    docRef.update({
      used: true,
      deviceFingerprint: FP_HEX_B,
      activatedAt: new Date(Date.now() - 500),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
    })
  );

  // Owner cannot reset used back to false
  const ownerDb = ownerDbWithRegistry(OWNER_UID);
  await assertFails(
    ownerDb.collection("licenses").doc(LEGACY_KEY).update({
      used: false,
      deviceFingerprint: FP_HEX_B,
      activatedAt: new Date(Date.now() - 500),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
    })
  );
});

test("Short IDs, shadow fields, wrong package ID, or future timestamp fail", async () => {
  await seedOwnerRegistry(OWNER_UID, true);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("licenses").doc(VALID_KEY).set({
      used: false,
      note: "عميل حلب",
    });
  });

  const clientDb = testEnv.unauthenticatedContext().firestore();
  const docRef = clientDb.collection("licenses").doc(VALID_KEY);

  await assertFails(clientDb.collection("licenses").doc(SHORT_KEY).get());
  await assertFails(
    docRef.update({
      used: true,
      deviceFingerprint: FP_HEX_A,
      activatedAt: new Date(Date.now() - 1000),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
      isAdmin: true,
    })
  );
  await assertFails(
    docRef.update({
      used: true,
      deviceFingerprint: FP_HEX_A,
      activatedAt: new Date(Date.now() - 1000),
      appPackage: "com.cloned.fakeapp",
      appSignatureSha256: SIG_HEX,
    })
  );
  await assertFails(
    docRef.update({
      used: true,
      deviceFingerprint: FP_HEX_A,
      activatedAt: new Date(Date.now() + 60000),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
    })
  );
});

test("Zero-PII owner_gate: single-doc get is readable pre-auth, writes/list/delete are strictly owner-admin only with strict schema", async () => {
  await seedOwnerRegistry(OWNER_UID, true);
  const ownerDb = ownerDbWithRegistry(OWNER_UID);
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const customerDb = testEnv
    .authenticatedContext("customer_uid", {
      email: "customer@gmail.com",
      email_verified: true,
    })
    .firestore();
  const impostorDb = ownerDbWithRegistry("wrong_uid_spoof");

  const ownerGateRef = ownerDb.collection("app_config").doc("owner_gate");

  // Non-owners cannot create, update, delete, or list owner_gate
  for (const db of [anonDb, customerDb, impostorDb]) {
    await assertFails(
      db.collection("app_config").doc("owner_gate").set({
        ownerSessionActive: false,
        updatedAt: new Date(Date.now() - 1000),
      })
    );
    await assertFails(db.collection("app_config").get());
    await assertFails(db.collection("app_config").doc("owner_gate").delete());
  }

  // Verified owner locks gate upon signing in
  await assertSucceeds(
    ownerGateRef.set({
      ownerSessionActive: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unauthenticated client can get the single boolean flag (zero PII)
  const snap = await assertSucceeds(anonDb.collection("app_config").doc("owner_gate").get());
  if (!snap.exists || snap.data().ownerSessionActive !== true) {
    throw new Error("Expected ownerSessionActive == true on owner_gate");
  }

  // Customer cannot mutate owner_gate once created
  await assertFails(
    customerDb.collection("app_config").doc("owner_gate").update({
      ownerSessionActive: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost fields, future timestamps, and deletion even by verified owner
  await assertFails(
    ownerGateRef.set({
      ownerSessionActive: true,
      updatedAt: new Date(Date.now() - 500),
      extraEmailLeak: OWNER_EMAIL,
    })
  );
  await assertFails(
    ownerGateRef.set({
      ownerSessionActive: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(ownerGateRef.delete());

  // Verified owner unlocks gate explicitly before signing out
  await assertSucceeds(
    ownerGateRef.set({
      ownerSessionActive: false,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Valid SHA-256 ownerDeviceFingerprint is accepted; invalid format rejected
  await assertSucceeds(
    ownerGateRef.set({
      ownerSessionActive: true,
      ownerDeviceFingerprint: FP_HEX_A,
      updatedAt: new Date(Date.now() - 50),
    })
  );
  await assertFails(
    ownerGateRef.set({
      ownerSessionActive: true,
      ownerDeviceFingerprint: "not-a-sha256",
      updatedAt: new Date(Date.now() - 50),
    })
  );
});

test("Owner can renew and transfer-reset activated licenses, and license_sync mirror is exact-key get only", async () => {
  await seedOwnerRegistry(OWNER_UID, true);
  const ownerDb = ownerDbWithRegistry(OWNER_UID);
  const anonDb = testEnv.unauthenticatedContext().firestore();
  const licRef = ownerDb.collection("licenses").doc(VALID_KEY);
  const syncRef = ownerDb.collection("license_sync").doc(VALID_KEY);

  // Owner creates license + sync mirror
  await assertSucceeds(
    licRef.set({
      used: false,
      createdAt: new Date(Date.now() - 3000),
      note: "عميل حماة",
      createdBy: OWNER_EMAIL,
      licenseType: "MONTHLY",
      durationDays: 30,
      revoked: false,
    })
  );
  await assertSucceeds(
    syncRef.set({
      licenseType: "MONTHLY",
      durationDays: 30,
      expiresAtMillis: 0,
      revoked: false,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Customer can read exact license_sync doc, never list or write
  await assertSucceeds(anonDb.collection("license_sync").doc(VALID_KEY).get());
  await assertFails(anonDb.collection("license_sync").get());
  await assertFails(
    anonDb.collection("license_sync").doc(VALID_KEY).set({
      licenseType: "PERMANENT",
      durationDays: 0,
      revoked: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Customer activates license
  await assertSucceeds(
    anonDb.collection("licenses").doc(VALID_KEY).update({
      used: true,
      deviceFingerprint: FP_HEX_A,
      activatedAt: new Date(Date.now() - 2000),
      lastSeenAt: new Date(Date.now() - 2000),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
      note: "عميل حماة",
      createdBy: OWNER_EMAIL,
      licenseType: "MONTHLY",
      durationDays: 30,
      revoked: false,
    })
  );

  // Non-owner cannot renew or transfer
  await assertFails(
    anonDb.collection("licenses").doc(VALID_KEY).update({
      licenseType: "ANNUAL",
      durationDays: 365,
      renewedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner remotely renews duration
  await assertSucceeds(
    licRef.update({
      licenseType: "MONTHLY",
      durationDays: 120,
      renewedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner transfers license to a new device by clearing hardware binding fields
  const firebaseCompat = require("firebase/compat/app");
  require("firebase/compat/firestore");
  await assertSucceeds(
    licRef.update({
      used: false,
      revoked: false,
      deviceFingerprint: firebaseCompat.firestore.FieldValue.delete(),
      activatedAt: firebaseCompat.firestore.FieldValue.delete(),
      lastSeenAt: firebaseCompat.firestore.FieldValue.delete(),
      appPackage: firebaseCompat.firestore.FieldValue.delete(),
      appSignatureSha256: firebaseCompat.firestore.FieldValue.delete(),
      revokedAt: firebaseCompat.firestore.FieldValue.delete(),
      transferCount: 1,
      transferredAt: new Date(Date.now() - 500),
    })
  );

  // Customer can re-redeem transferred license on new device FP_HEX_B
  await assertSucceeds(
    anonDb.collection("licenses").doc(VALID_KEY).update({
      used: true,
      deviceFingerprint: FP_HEX_B,
      activatedAt: new Date(Date.now() - 200),
      lastSeenAt: new Date(Date.now() - 200),
      appPackage: APP_PKG,
      appSignatureSha256: SIG_HEX,
      note: "عميل حماة",
      createdBy: OWNER_EMAIL,
      licenseType: "MONTHLY",
      durationDays: 120,
      revoked: false,
      transferCount: 1,
      transferredAt: new Date(Date.now() - 500),
    })
  );
});
