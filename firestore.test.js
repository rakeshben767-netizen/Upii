const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_buyer_1";
const BOB_UID = "bob_buyer_2";
const OWNER_UID = "owner_admin_1";
const OWNER_EMAIL = "rakeshben35@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

function ownerCtx() {
  return testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  });
}

function unverifiedSpoofCtx() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: OWNER_EMAIL,
    email_verified: false,
  });
}

test("Unauthenticated users cannot read or write any PayLite collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("sessions").get());
  await assertFails(db.collection("payment_links").get());
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("utr_claims").doc("123456789012").set({
    userId: ALICE_UID,
    targetId: "sess_1",
    kind: "SESSION",
    amountPaise: 49900,
    createdAt: new Date(Date.now() - 1000),
  }));
});

test("Buyer cannot mark own session PAID; only verified owner admin can approve", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("sessions").doc("sess_1").set({
      userId: ALICE_UID,
      orderId: "ORD-1001",
      productTitle: "UPI Handbook",
      amountPaise: 49900,
      merchantUpiId: "paylite@upi",
      payeeName: "PayLite Store",
      mode: "UPI",
      state: "ACTIVE",
      queuePosition: 0,
      bankAlertMatched: false,
      expiresAtEpochMs: Date.now() + 300000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Buyer tries to self-approve -> MUST FAIL
  await assertFails(
    aliceDb.collection("sessions").doc("sess_1").update({
      state: "PAID",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Buyer moves to UNDER_REVIEW with 12-digit UTR -> SUCCEEDS
  await assertSucceeds(
    aliceDb.collection("sessions").doc("sess_1").update({
      state: "UNDER_REVIEW",
      utr: "412345678901",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Unverified spoofed owner email -> MUST FAIL
  await assertFails(
    unverifiedSpoofCtx().firestore().collection("sessions").doc("sess_1").update({
      state: "PAID",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Verified owner admin approves -> SUCCEEDS
  await assertSucceeds(
    ownerCtx().firestore().collection("sessions").doc("sess_1").update({
      state: "PAID",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("UTR claims are create-only and cannot be reused or overwritten", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("utr_claims").doc("987654321012").set({
      userId: ALICE_UID,
      targetId: "sess_1",
      kind: "SESSION",
      amountPaise: 49900,
      createdAt: now,
    })
  );

  await assertFails(
    bobDb.collection("utr_claims").doc("987654321012").set({
      userId: BOB_UID,
      targetId: "sess_2",
      kind: "SESSION",
      amountPaise: 49900,
      createdAt: now,
    })
  );

  await assertFails(aliceDb.collection("utr_claims").doc("987654321012").delete());
});

test("Payment link privacy: get by ID allowed, unfiltered list denied, amount/UPI immutable", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("payment_links").doc("lnk_abc123").set({
      userId: ALICE_UID,
      upiId: "alice@okaxis",
      payeeName: "Alice Shop",
      amountPaise: 150000,
      note: "Invoice 42",
      expiryEpochMs: Date.now() + 86400000,
      creatorStatus: "PENDING",
      buyerClaimState: "NONE",
      reportedCount: 0,
      disabled: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Bob can get a single link by ID, but cannot list Alice's links or mutate amount/UPI
  await assertSucceeds(bobDb.collection("payment_links").doc("lnk_abc123").get());
  await assertFails(bobDb.collection("payment_links").get());
  await assertSucceeds(bobDb.collection("payment_links").where("userId", "==", BOB_UID).get());

  await assertFails(
    aliceDb.collection("payment_links").doc("lnk_abc123").update({
      amountPaise: 200000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("payment_links").doc("lnk_abc123").update({
      upiId: "other@upi",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Payer submits UTR claim
  await assertSucceeds(
    bobDb.collection("payment_links").doc("lnk_abc123").update({
      buyerUtr: "112233445566",
      buyerClaimState: "UNDER_REVIEW",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User cannot self-upgrade planStatus or role; owner admin can approve plan", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "merchant",
      planStatus: "TRIAL",
      trialStartedAtEpochMs: Date.now(),
      trialLinksUsed: 0,
      planExpiresAtEpochMs: 0,
      languageCode: "en",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planStatus: "ACTIVE",
      planExpiresAtEpochMs: Date.now() + 365 * 86400000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    ownerCtx().firestore().collection("users").doc(ALICE_UID).update({
      planStatus: "ACTIVE",
      planExpiresAtEpochMs: Date.now() + 365 * 86400000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
