const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_001";
const ADMIN_EMAIL = "harshtiwaripalamu2010@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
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

test("Unauthenticated users are denied across all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("asset_catalog").where("status", "==", "active").get());
  await assertFails(db.collection("upload_history").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("files").get());
});

test("User profile: owner can register as user/active, cannot self-escalate to admin, cannot read others", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();

  const created = pastDate(10000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      accountCode: "USR-1001",
      role: "user",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Self-escalation blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "admin",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      active: false,
      updatedAt: pastDate(1000),
    })
  );

  // Owner displayName update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Updated",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user read & list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Cannot create profile with admin role
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      email: "bob@example.com",
      role: "admin",
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Email spoofing test: unverified admin email is rejected", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_999", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofDb.collection("users").get());
  await assertFails(
    spoofDb.collection("asset_catalog").doc("bundle_1").set({
      category: "date",
      fileName: "spoof.bundle",
      version: 1,
      sizeBytes: 1024,
      sha256: "abc123",
      status: "active",
      uploadedBy: "spoof_999",
      createdAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );
});

test("Admin RBAC: verified admin can manage users, catalog bundles, and immutable history", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();

  const t0 = pastDate(10000);

  // Admin creates managed user record
  await assertSucceeds(
    adminDb.collection("users").doc("managed_user_01").set({
      userId: "managed_user_01",
      displayName: "Field Operator",
      email: "operator@example.com",
      accountCode: "OP-01",
      role: "user",
      active: true,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Admin can list users and deactivate
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc("managed_user_01").update({
      active: false,
      updatedAt: pastDate(1000),
    })
  );

  // Admin publishes active and archived catalog bundles
  await assertSucceeds(
    adminDb.collection("asset_catalog").doc("date_v1").set({
      category: "date",
      fileName: "date_pack.bundle",
      version: 1,
      sizeBytes: 20480,
      sha256: "deadbeef",
      status: "active",
      notes: "Initial release",
      uploadedBy: ADMIN_UID,
      createdAt: t0,
      updatedAt: t0,
    })
  );
  await assertSucceeds(
    adminDb.collection("asset_catalog").doc("year_old").set({
      category: "year",
      fileName: "year_old.bundle",
      version: 1,
      sizeBytes: 4096,
      sha256: "cafebabe",
      status: "archived",
      uploadedBy: ADMIN_UID,
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Regular user: filtered active catalog query succeeds; unfiltered & archived reads fail
  await assertSucceeds(
    aliceDb.collection("asset_catalog").where("status", "==", "active").get()
  );
  await assertFails(aliceDb.collection("asset_catalog").get());
  await assertFails(aliceDb.collection("asset_catalog").doc("year_old").get());
  await assertFails(aliceDb.collection("asset_catalog").doc("date_v1").delete());

  // Admin writes immutable upload history
  await assertSucceeds(
    adminDb.collection("upload_history").doc("hist_01").set({
      action: "UPLOAD",
      category: "date",
      targetName: "date_pack.bundle",
      version: 1,
      sizeBytes: 20480,
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      details: "Published date bundle v1",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(
    adminDb.collection("upload_history").doc("hist_01").update({
      details: "Tampered",
    })
  );
  await assertFails(adminDb.collection("upload_history").doc("hist_01").delete());
  await assertFails(aliceDb.collection("upload_history").get());
});

test("User files subcollection: strictly isolated to owner & validates schema", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const t0 = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_date_1").set({
      category: "date",
      fileName: "avatar_date.bundle",
      sizeBytes: 4096,
      sha256: "0123456789abcdef",
      localPath: "AssetInjector/gameassetbundles/avatar/date/avatar_date.bundle",
      applied: true,
      version: 1,
      source: "local",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // List own files succeeds (even unfiltered on subcollection)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").get()
  );

  // Partial update toggle applied flag succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_date_1").update({
      applied: false,
      updatedAt: pastDate(1000),
    })
  );

  // Extra @DocumentId "id" field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_bad").set({
      id: "file_bad",
      category: "year",
      fileName: "bad.bundle",
      sizeBytes: 100,
      sha256: "aaa",
      localPath: "AssetInjector/gameassetbundles/avatar/year/bad.bundle",
      applied: false,
      version: 1,
      source: "local",
      createdAt: t0,
      updatedAt: t0,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("files").doc("file_future").set({
      category: "year",
      fileName: "future.bundle",
      sizeBytes: 100,
      sha256: "aaa",
      localPath: "AssetInjector/gameassetbundles/avatar/year/future.bundle",
      applied: false,
      version: 1,
      source: "local",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot read or mutate Alice's files
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("files").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("files").doc("file_date_1").delete()
  );
});
