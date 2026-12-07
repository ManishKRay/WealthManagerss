const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HUSBAND_UID = "husband_uid_101";
const WIFE_UID = "wife_uid_202";
const STRANGER_UID = "stranger_uid_999";
const HOUSEHOLD_ID = "FAM7K9P2";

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

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function validUserProfile(uid, label = "Husband", householdId = "") {
  const now = pastDate(2000);
  return {
    userId: uid,
    displayName: label,
    deviceMemberLabel: label,
    activeHouseholdId: householdId,
    createdAt: now,
    updatedAt: now,
  };
}

function validHousehold(ownerUid, memberUids = [ownerUid], labels = { [ownerUid]: "Husband" }, joinOpen = true) {
  const now = pastDate(2000);
  return {
    name: "Our Family",
    ownerId: ownerUid,
    memberUids,
    memberLabels: labels,
    joinOpen,
    createdAt: now,
    updatedAt: now,
  };
}

function validExpense(authorUid, memberUids, memberLabel = "Husband", amount = 450.5) {
  const now = pastDate(2000);
  return {
    householdId: HOUSEHOLD_ID,
    authorUid,
    memberUids,
    type: "EXPENSE",
    amount,
    category: "Groceries",
    merchantOrNote: "Fresh Vegetables",
    dateMillis: Date.now() - 1000,
    profileTag: "Personal",
    familyMember: memberLabel,
    tags: "#Home",
    reimbursementStatus: "NONE",
    deleted: false,
    createdAt: now,
    updatedAt: now,
  };
}

// --- 1. Unauthenticated Denials ---
test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(HUSBAND_UID).get());
  await assertFails(unauth.collection("users").doc(HUSBAND_UID).set(validUserProfile(HUSBAND_UID)));
  await assertFails(unauth.collection("households").doc(HOUSEHOLD_ID).get());
  await assertFails(unauth.collection("households").get());
  await assertFails(unauth.collection("households").doc(HOUSEHOLD_ID).collection("expenses").get());
});

// --- 2. User Profile Ownership & Shadow Update Defense ---
test("User can manage only their own profile and cannot inject ghost fields", async () => {
  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const wifeDb = testEnv.authenticatedContext(WIFE_UID).firestore();

  await assertSucceeds(husbandDb.collection("users").doc(HUSBAND_UID).set(validUserProfile(HUSBAND_UID, "Husband", HOUSEHOLD_ID)));
  await assertSucceeds(husbandDb.collection("users").doc(HUSBAND_UID).get());
  await assertSucceeds(
    husbandDb.collection("users").doc(HUSBAND_UID).update({
      deviceMemberLabel: "Dad",
      updatedAt: pastDate(500),
    })
  );

  // Cross-user profile read/write blocked
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).get());
  await assertFails(wifeDb.collection("users").doc(HUSBAND_UID).update({ deviceMemberLabel: "Hacked", updatedAt: pastDate(500) }));

  // Listing /users blocked
  await assertFails(husbandDb.collection("users").get());

  // Shadow update with ghost field blocked
  await assertFails(
    husbandDb.collection("users").doc(HUSBAND_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt change blocked
  await assertFails(
    husbandDb.collection("users").doc(HUSBAND_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );
});

// --- 3. Household Creation, Wife Joining, Locking & Cross-User Isolation ---
test("Husband creates household, Wife joins via code, Owner locks invites blocking strangers", async () => {
  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const wifeDb = testEnv.authenticatedContext(WIFE_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  // Husband creates household
  await assertSucceeds(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).set(validHousehold(HUSBAND_UID))
  );

  // Filtered list query matching Kotlin repository succeeds; unfiltered list fails
  await assertSucceeds(
    husbandDb.collection("households").where("memberUids", "array-contains", HUSBAND_UID).get()
  );
  await assertFails(husbandDb.collection("households").get());

  // Wife joins open household by adding ONLY her own UID
  await assertSucceeds(wifeDb.collection("households").doc(HOUSEHOLD_ID).get());
  await assertSucceeds(
    wifeDb.collection("households").doc(HOUSEHOLD_ID).update({
      memberUids: [HUSBAND_UID, WIFE_UID],
      memberLabels: { [HUSBAND_UID]: "Husband", [WIFE_UID]: "Wife" },
      updatedAt: pastDate(1000),
    })
  );

  // Wife cannot change ownerId or remove Husband
  await assertFails(
    wifeDb.collection("households").doc(HOUSEHOLD_ID).update({
      ownerId: WIFE_UID,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    wifeDb.collection("households").doc(HOUSEHOLD_ID).update({
      memberUids: [WIFE_UID],
      memberLabels: { [WIFE_UID]: "Wife" },
      updatedAt: pastDate(500),
    })
  );

  // Husband locks invites
  await assertSucceeds(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).update({
      joinOpen: false,
      updatedAt: pastDate(500),
    })
  );

  // Stranger cannot read or join locked household
  await assertFails(strangerDb.collection("households").doc(HOUSEHOLD_ID).get());
  await assertFails(
    strangerDb.collection("households").doc(HOUSEHOLD_ID).update({
      memberUids: [HUSBAND_UID, WIFE_UID, STRANGER_UID],
      memberLabels: { [HUSBAND_UID]: "Husband", [WIFE_UID]: "Wife", [STRANGER_UID]: "Intruder" },
      updatedAt: pastDate(300),
    })
  );
});

// --- 4. Husband & Wife Real-Time Shared Expenses CRUD & Query Alignment ---
test("Husband and Wife can create, list, edit, and soft-delete shared expenses; Stranger is blocked", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("households").doc(HOUSEHOLD_ID).set(
      validHousehold(HUSBAND_UID, [HUSBAND_UID, WIFE_UID], { [HUSBAND_UID]: "Husband", [WIFE_UID]: "Wife" }, false)
    );
  });

  const husbandDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const wifeDb = testEnv.authenticatedContext(WIFE_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const expRefHusband = husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_husband_1");
  const expRefWife = wifeDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_wife_1");

  // Husband adds expense; Wife adds expense (NO `id` field in body, matching @DocumentId)
  await assertSucceeds(expRefHusband.set(validExpense(HUSBAND_UID, [HUSBAND_UID, WIFE_UID], "Husband", 1200)));
  await assertSucceeds(expRefWife.set(validExpense(WIFE_UID, [HUSBAND_UID, WIFE_UID], "Wife", 350)));

  // Both phones run filtered realtime query matching Kotlin repository
  await assertSucceeds(
    wifeDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses")
      .where("memberUids", "array-contains", WIFE_UID).get()
  );
  await assertSucceeds(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses")
      .where("memberUids", "array-contains", HUSBAND_UID).get()
  );

  // Unfiltered list query MUST fail
  await assertFails(
    wifeDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").get()
  );

  // Husband edits Wife's shared expense & soft-deletes cleanly
  await assertSucceeds(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_wife_1").update({
      amount: 375,
      merchantOrNote: "Milk & Bread",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    wifeDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_wife_1").update({
      deleted: true,
      updatedAt: pastDate(400),
    })
  );

  // Stranger cannot read, list unfiltered, query Husband's UID, create, or edit expenses
  await assertFails(
    strangerDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_husband_1").get()
  );
  await assertFails(
    strangerDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").get()
  );
  await assertFails(
    strangerDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses")
      .where("memberUids", "array-contains", HUSBAND_UID).get()
  );
  const strangerOwnSnap = await assertSucceeds(
    strangerDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses")
      .where("memberUids", "array-contains", STRANGER_UID).get()
  );
  if (!strangerOwnSnap.empty) {
    throw new Error("Stranger unexpectedly saw household expenses!");
  }
  await assertFails(
    strangerDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_stranger_1")
      .set(validExpense(STRANGER_UID, [STRANGER_UID], "Stranger", 100))
  );

  // Reject future timestamp, negative amount, ghost `id` key, and authorUid spoofing
  const badFuture = validExpense(HUSBAND_UID, [HUSBAND_UID, WIFE_UID], "Husband", 500);
  badFuture.createdAt = new Date(Date.now() + 60000);
  await assertFails(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_bad_ts").set(badFuture)
  );

  const badAmount = validExpense(HUSBAND_UID, [HUSBAND_UID, WIFE_UID], "Husband", -10);
  await assertFails(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_bad_amt").set(badAmount)
  );

  const badWithId = { ...validExpense(HUSBAND_UID, [HUSBAND_UID, WIFE_UID], "Husband", 200), id: "exp_bad_id" };
  await assertFails(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_bad_id").set(badWithId)
  );

  await assertFails(
    husbandDb.collection("households").doc(HOUSEHOLD_ID).collection("expenses").doc("exp_spoof")
      .set(validExpense(WIFE_UID, [HUSBAND_UID, WIFE_UID], "Wife", 200))
  );
});

// --- 5. Private Gmail-Linked AES-256 Wealth Cloud Backup Isolation ---
test("Owner can create, update, read, list, and delete private wealth_backups; other users and invalid payloads are blocked", async () => {
  const ownerDb = testEnv.authenticatedContext(HUSBAND_UID).firestore();
  const familyDb = testEnv.authenticatedContext(WIFE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const now = pastDate(2000);
  const validBackup = {
    ownerUid: HUSBAND_UID,
    backupVersion: 1,
    sizeBytes: 42000,
    recordCount: 128,
    deviceLabel: "Pixel 9",
    encryptedPayload: "REhBTlYyNTZfZW5jcnlwdGVkX3BheWxvYWQ=",
    updatedAtMillis: Date.now() - 1000,
    createdAt: now,
    updatedAt: now,
  };

  const ownerDoc = ownerDb.collection("users").doc(HUSBAND_UID).collection("wealth_backups").doc("latest");
  await assertSucceeds(ownerDoc.set(validBackup));
  await assertSucceeds(ownerDoc.get());
  await assertSucceeds(ownerDb.collection("users").doc(HUSBAND_UID).collection("wealth_backups").get());

  // Owner partial update succeeds
  await assertSucceeds(
    ownerDoc.update({
      sizeBytes: 45120,
      recordCount: 135,
      encryptedPayload: "REhBTlYyNTZfdXBkYXRlZF9wYXlsb2Fk",
      updatedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Separate family member / unauthenticated user strictly blocked
  await assertFails(familyDb.collection("users").doc(HUSBAND_UID).collection("wealth_backups").doc("latest").get());
  await assertFails(familyDb.collection("users").doc(HUSBAND_UID).collection("wealth_backups").get());
  await assertFails(
    familyDb.collection("users").doc(HUSBAND_UID).collection("wealth_backups").doc("latest").update({
      sizeBytes: 10,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(unauthDb.collection("users").doc(HUSBAND_UID).collection("wealth_backups").doc("latest").get());

  // Ghost field & immutable ownerUid/createdAt change blocked
  await assertFails(
    ownerDoc.update({
      extraHackField: true,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    ownerDoc.update({
      ownerUid: WIFE_UID,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    ownerDoc.update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Owner delete succeeds
  await assertSucceeds(ownerDoc.delete());
});
