const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_123";
const BOB_UID = "bob_other_456";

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

function validVehiclePayload(userId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    registrationNumber: "WP NB-1234",
    category: "BUS",
    firstVisitDate: "2026-12-21",
    firstArrivalTime: "08:30",
    notes: "Kandy - Galewela express",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validVisitPayload(userId, vehicleId, overrides = {}) {
  return {
    userId,
    vehicleId,
    registrationNumber: "WP NB-1234",
    category: "BUS",
    visitDate: "2026-12-21",
    arrivalTime: "08:30",
    notes: "Morning stop",
    createdAt: new Date(Date.now() - 2000),
    ...overrides,
  };
}

function validPaymentPayload(userId, vehicleId, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId,
    vehicleId,
    registrationNumber: "WP NB-1234",
    category: "BUS",
    parcelsGiven: 5,
    cashPaidLkr: 2000,
    paymentDate: "2026-12-21",
    paymentTime: "08:35",
    notes: "Standard parcel bonus",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated users are denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("visits").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("payments").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("veh_1").set(validVehiclePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_1").set(validPaymentPayload(ALICE_UID, "veh_1"))
  );
});

test("Cross-user isolation blocks reading, updating, and deleting another user's records", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).collection("vehicles").doc("veh_bob").set(validVehiclePayload(BOB_UID));
    await db.collection("users").doc(BOB_UID).collection("visits").doc("vis_bob").set(validVisitPayload(BOB_UID, "veh_bob"));
    await db.collection("users").doc(BOB_UID).collection("payments").doc("pay_bob").set(validPaymentPayload(BOB_UID, "veh_bob"));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("vehicles").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("vehicles").doc("veh_bob").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("vehicles").doc("veh_bob").delete());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("payments").doc("pay_bob").update({
      cashPaidLkr: 99999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can list empty subcollections without PERMISSION_DENIED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("visits").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("payments").get());
});

test("Owner vehicle create, partial update, delete, and immutability guards", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const vehRef = aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("veh_1");

  await assertSucceeds(vehRef.set(validVehiclePayload(ALICE_UID)));

  // Valid partial update matching Kotlin repository
  await assertSucceeds(
    vehRef.update({
      registrationNumber: "CP CAB-5678",
      category: "VAN",
      notes: "Updated route note",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("veh_2").set(
      validVehiclePayload(ALICE_UID, { id: "veh_2" })
    )
  );
  await assertFails(
    vehRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject createdAt mutation
  await assertFails(
    vehRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("veh_future").set(
      validVehiclePayload(ALICE_UID, { createdAt: new Date(Date.now() + 120000) })
    )
  );

  // Reject invalid category enum casing
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("vehicles").doc("veh_cat").set(
      validVehiclePayload(ALICE_UID, { category: "bus" })
    )
  );

  await assertSucceeds(vehRef.delete());
});

test("Owner payment create, update, validation bounds, and visit meta sync", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const payRef = aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_1");
  const visRef = aliceDb.collection("users").doc(ALICE_UID).collection("visits").doc("vis_1");

  await assertSucceeds(visRef.set(validVisitPayload(ALICE_UID, "veh_1")));
  await assertSucceeds(
    visRef.update({
      registrationNumber: "WP NB-9999",
      category: "VAN",
    })
  );

  await assertSucceeds(payRef.set(validPaymentPayload(ALICE_UID, "veh_1")));
  await assertSucceeds(
    payRef.update({
      parcelsGiven: 7,
      cashPaidLkr: 3500.5,
      paymentDate: "2026-12-21",
      paymentTime: "10:15",
      notes: "Corrected count",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject zero or negative cashPaidLkr
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_zero").set(
      validPaymentPayload(ALICE_UID, "veh_1", { cashPaidLkr: 0 })
    )
  );
  // Reject negative parcelsGiven
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_neg_parcel").set(
      validPaymentPayload(ALICE_UID, "veh_1", { parcelsGiven: -1 })
    )
  );
  // Reject extra @DocumentId field inside body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_id_body").set(
      validPaymentPayload(ALICE_UID, "veh_1", { id: "pay_id_body" })
    )
  );
  // Reject invalid date format
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").doc("pay_bad_date").set(
      validPaymentPayload(ALICE_UID, "veh_1", { paymentDate: "21/12/2026" })
    )
  );
  // Reject mutating vehicleId on update
  await assertFails(
    payRef.update({
      vehicleId: "veh_other",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
