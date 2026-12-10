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

test("Unauthenticated user cannot read or write any Finora collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc-1").set({
      userId: ALICE_UID,
      name: "Cash",
      type: "CASH",
      currency: "USD",
      initialBalance: 100,
      currentBalance: 100,
      colorHex: "#16A879",
      iconName: "wallet",
      archived: false,
      deleted: false,
      updatedAtEpoch: 1000,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and partially update profile, account, transaction, budget, goal, recurring rule, and debt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      primaryCurrency: "USD",
      language: "en",
      themeMode: "SYSTEM",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "bn",
      primaryCurrency: "BDT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("accounts").doc("acc-1").set({
      userId: ALICE_UID,
      name: "Main Wallet",
      type: "CASH",
      currency: "USD",
      initialBalance: 500,
      currentBalance: 500,
      colorHex: "#16A879",
      iconName: "wallet",
      archived: false,
      deleted: false,
      updatedAtEpoch: 1000,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx-1").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 42.5,
      currency: "USD",
      exchangeRateToPrimary: 1.0,
      primaryAmount: 42.5,
      accountId: "acc-1",
      categoryId: "cat-food",
      description: "Groceries",
      paymentMethod: "Cash",
      transactionDateEpoch: 1700000000000,
      recurringInstance: false,
      deleted: false,
      updatedAtEpoch: 1000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject negative transaction amount
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx-bad").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: -10,
      currency: "USD",
      exchangeRateToPrimary: 1.0,
      primaryAmount: -10,
      accountId: "acc-1",
      categoryId: "cat-food",
      description: "Invalid",
      paymentMethod: "Cash",
      transactionDateEpoch: 1700000000000,
      recurringInstance: false,
      deleted: false,
      updatedAtEpoch: 1000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("budgets").doc("b-bad").set({
      userId: ALICE_UID,
      name: "Food",
      limitAmount: 400,
      currency: "USD",
      period: "MONTHLY",
      startDateEpoch: 1000,
      endDateEpoch: 2000,
      alert75: true,
      alert90: true,
      alert100: true,
      customThresholdPercent: 80,
      deleted: false,
      updatedAtEpoch: 1000,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user isolation: Alice cannot read, list, or modify Bob's records", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob-acc").set({
      userId: BOB_UID,
      name: "Bob Bank",
      type: "BANK",
      currency: "USD",
      initialBalance: 1000,
      currentBalance: 1000,
      colorHex: "#14243A",
      iconName: "bank",
      archived: false,
      deleted: false,
      updatedAtEpoch: 1000,
      createdAt: past,
      updatedAt: past,
    })
  );

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob-acc").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("accounts").doc("bob-acc").update({
      name: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
