const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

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

test("Unauthenticated user: cannot read or write demo_accounts, tasks, cases, or units", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("demo_accounts").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("demo_collector_tasks").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("demo_zonal_cases").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("demo_zonal_units").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("collector_demo").set({
      userId: ALICE_UID,
      email: "collector.demo@nammanagara.gov.in",
      accessCode: "Collector@2026",
      displayName: "Ramesh Kumar",
      role: "driver",
      zoneCode: "BLR-SOUTH",
      zonalOfficeName: "Koramangala Zonal Office",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Authenticated owner: creates and lists demo_accounts for Collector and Zonal Office", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("collector_demo").set({
      userId: ALICE_UID,
      email: "collector.demo@nammanagara.gov.in",
      accessCode: "Collector@2026",
      displayName: "Ramesh Kumar (Unit KA-01-G-402)",
      role: "driver",
      zoneCode: "BLR-SOUTH",
      zonalOfficeName: "Koramangala Zonal Office",
      unitCode: "KA-01-G-402",
      vehicleReg: "KA-01-G-4021",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("zonal_demo").set({
      userId: ALICE_UID,
      email: "zonal.demo@nammanagara.gov.in",
      accessCode: "Zonal@2026",
      displayName: "Priya Nair (Zonal Manager)",
      role: "manager",
      zoneCode: "BLR-SOUTH",
      zonalOfficeName: "Koramangala Zonal Office",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").get()
  );
});

test("Security bounds: blocks cross-user reads/writes, role escalation, @DocumentId key injection, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("collector_demo").set({
      userId: ALICE_UID,
      email: "collector.demo@nammanagara.gov.in",
      accessCode: "Collector@2026",
      displayName: "Ramesh Kumar",
      role: "driver",
      zoneCode: "BLR-SOUTH",
      zonalOfficeName: "Koramangala Zonal Office",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user PII read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("demo_accounts").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("collector_demo").update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Role escalation / immutable role change blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("collector_demo").update({
      role: "super_admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // @DocumentId `id` injection blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("bad_doc").set({
      id: "bad_doc",
      userId: ALICE_UID,
      email: "x@nammanagara.gov.in",
      accessCode: "Test@1234",
      displayName: "Bad Key",
      role: "driver",
      zoneCode: "BLR-SOUTH",
      zonalOfficeName: "Koramangala",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("demo_accounts").doc("future_doc").set({
      userId: ALICE_UID,
      email: "future@nammanagara.gov.in",
      accessCode: "Future@2026",
      displayName: "Future User",
      role: "driver",
      zoneCode: "BLR-SOUTH",
      zonalOfficeName: "Koramangala",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Collector tasks: supports Kotlin status progression and locks completed terminal tasks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("demo_collector_tasks").doc("task_104");
  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      complaintNumber: "BLR-2026-104",
      priority: "high",
      wasteCategory: "mixed",
      address: "80 Feet Road, Koramangala 4th Block",
      description: "Overflowing roadside waste bin near Sony Signal",
      status: "assigned",
      latitude: 12.9352,
      longitude: 77.6245,
      citizenName: "Ananya Rao",
      collectionAreaName: "Koramangala Ward 151",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    taskRef.update({
      status: "completed",
      completionNotes: "Cleared and sanitized spot",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: once completed, further client mutations fail
  await assertFails(
    taskRef.update({
      status: "assigned",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Zonal cases & units: allows area assignment, dispute adjudication, and duty toggles", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const caseRef = aliceDb.collection("users").doc(ALICE_UID).collection("demo_zonal_cases").doc("case_201");
  await assertSucceeds(
    caseRef.set({
      userId: ALICE_UID,
      complaintNumber: "BLR-2026-201",
      status: "pending",
      priority: "high",
      wasteCategory: "organic",
      address: "HSR Layout Sector 2 Main Rd",
      citizenName: "Karthik Shetty",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    caseRef.update({
      status: "assigned",
      collectionAreaId: "area_hsr_2",
      collectionAreaName: "HSR Sector 2",
      assignedUnitName: "Unit KA-01-G-402",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  const unitRef = aliceDb.collection("users").doc(ALICE_UID).collection("demo_zonal_units").doc("unit_402");
  await assertSucceeds(
    unitRef.set({
      userId: ALICE_UID,
      unitCode: "KA-01-G-402",
      unitName: "South Zone Unit 402",
      driverName: "Ramesh Kumar",
      dutyStatus: "off_duty",
      vehicleReg: "KA-01-G-4021",
      activeTaskCount: 2,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    unitRef.update({
      dutyStatus: "on_duty",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
