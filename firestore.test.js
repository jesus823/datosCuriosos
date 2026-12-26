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
const MALLORY_UID = "mallory_uid_003";
const SAMPLE_PUB_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE" + "A".repeat(48);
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("invite_codes").doc("DT-ABC123").get());
  await assertFails(
    unauth.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get()
  );
});

test("User profile PII isolation and partial update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      inviteCode: "DT-ALICE1",
      publicKeyBase64: SAMPLE_PUB_KEY,
      keyFingerprint: "A1B2-C3D4-E5F6",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice M",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  // Immutable inviteCode mutation denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      inviteCode: "DT-OTHER9",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  // Shadow ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Invite code exact lookup works; list scraping and hijacking fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("invite_codes").doc("DT-ALICE1").set({
      ownerId: ALICE_UID,
      displayName: "Alice",
      publicKeyBase64: SAMPLE_PUB_KEY,
      keyFingerprint: "A1B2-C3D4-E5F6",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can look up exact code
  await assertSucceeds(bobDb.collection("invite_codes").doc("DT-ALICE1").get());
  // Bob cannot list/scrape codes
  await assertFails(bobDb.collection("invite_codes").get());
  // Bob cannot overwrite Alice's code
  await assertFails(
    bobDb.collection("invite_codes").doc("DT-ALICE1").update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Encrypted conversation & messages enforce member isolation and immutable ciphertext", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const convId = `${ALICE_UID}_${BOB_UID}`;
  const members = [ALICE_UID, BOB_UID];

  // Before creation, participants can check their own deterministic conversation ID; Mallory cannot
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).get());
  await assertSucceeds(bobDb.collection("conversations").doc(convId).get());
  await assertSucceeds(aliceDb.collection("conversations").doc(`self_${ALICE_UID}`).get());
  await assertFails(malloryDb.collection("conversations").doc(convId).get());
  await assertFails(malloryDb.collection("conversations").doc(`self_${ALICE_UID}`).get());

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      creatorUid: ALICE_UID,
      peerUid: BOB_UID,
      memberUids: members,
      creatorName: "Alice",
      peerName: "Bob",
      creatorPubKey: SAMPLE_PUB_KEY,
      peerPubKey: SAMPLE_PUB_KEY,
      lastCoverFactId: "fact_01",
      lastSenderUid: ALICE_UID,
      hasUnreadCover: true,
      hasCustomSalt: false,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered member query succeeds for Alice & Bob
  await assertSucceeds(
    aliceDb.collection("conversations").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("conversations").where("memberUids", "array-contains", BOB_UID).get()
  );
  // Unfiltered list fails
  await assertFails(aliceDb.collection("conversations").get());
  // Mallory cannot read conversation
  await assertFails(malloryDb.collection("conversations").doc(convId).get());

  // Alice sends encrypted message
  const msgRef = aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_001");
  await assertSucceeds(
    msgRef.set({
      conversationId: convId,
      memberUids: members,
      senderUid: ALICE_UID,
      ciphertextBase64: "dGhpcy1pcy1jaXBoZXJ0ZXh0",
      ivBase64: "MTIzNDU2Nzg5MDEy",
      coverFactId: "fact_01",
      coverCategory: "Espacio",
      messageType: "TEXT",
      readByPeer: false,
      createdAt: now,
    })
  );

  // Bob can query messages with memberUids filter
  await assertSucceeds(
    bobDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .where("memberUids", "array-contains", BOB_UID)
      .get()
  );
  // Bob can mark readByPeer = true
  await assertSucceeds(
    bobDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .doc("msg_001")
      .update({ readByPeer: true })
  );
  // Bob cannot tamper ciphertext
  await assertFails(
    bobDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .doc("msg_001")
      .update({ ciphertextBase64: "dGFtcGVyZWQ=" })
  );
  // Mallory cannot read or send messages
  await assertFails(
    malloryDb
      .collection("conversations")
      .doc(convId)
      .collection("messages")
      .where("memberUids", "array-contains", MALLORY_UID)
      .get()
  );
});
