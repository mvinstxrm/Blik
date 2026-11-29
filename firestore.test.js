const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const EVE_UID = "eve_uid_303";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function deterministicPairId(uid1, uid2) {
  return uid1 <= uid2 ? `${uid1}__${uid2}` : `${uid2}__${uid1}`;
}

function sortedParticipants(uid1, uid2) {
  return uid1 <= uid2 ? [uid1, uid2] : [uid2, uid1];
}

async function seedUsers(context) {
  const db = context.firestore();
  const ts = new Date(Date.now() - 10000);

  await db.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    bID: "bID_alice",
    bIDLower: "alice",
    nickname: "Alice",
    email: "alice@example.com",
    status: "Online",
    identityKey: "alice_pub_key_base64",
    online: true,
    createdAt: ts,
    updatedAt: ts,
  });

  await db.collection("bids").doc("alice").set({
    userId: ALICE_UID,
    bID: "bID_alice",
    bIDLower: "alice",
    nickname: "Alice",
    status: "Online",
    identityKey: "alice_pub_key_base64",
    online: true,
    createdAt: ts,
    updatedAt: ts,
  });

  await db.collection("users").doc(BOB_UID).set({
    userId: BOB_UID,
    bID: "bID_bob42",
    bIDLower: "bob42",
    nickname: "Bob",
    status: "Chilling",
    identityKey: "bob_pub_key_base64",
    online: true,
    createdAt: ts,
    updatedAt: ts,
  });

  await db.collection("bids").doc("bob42").set({
    userId: BOB_UID,
    bID: "bID_bob42",
    bIDLower: "bob42",
    nickname: "Bob",
    status: "Chilling",
    identityKey: "bob_pub_key_base64",
    online: true,
    createdAt: ts,
    updatedAt: ts,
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

// 1. UNAUTHENTICATED ACCESS DENIAL
test("Unauthenticated users cannot read or write any collection", async () => {
  await testEnv.withSecurityRulesDisabled(seedUsers);
  const unauth = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("bids").doc("alice").get());
  await assertFails(unauth.collection("bids").get());
  await assertFails(
    unauth.collection("friend_requests").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    unauth.collection("chats").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    unauth.collection("calls").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    unauth.collection("users").doc("unauth_user").set({
      userId: "unauth_user",
      bID: "bID_hacker",
      bIDLower: "hacker",
      nickname: "Hacker",
      status: "",
      identityKey: "k",
      online: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// 2. USERS & BIDS CLAIMING, LOOKUP & ISOLATION
test("Users can claim profile + unique bID atomically, look up exact bID, and cannot list bids or read other PII", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 1000);

  // Batch claim mirrors FirestoreMessengerRepository.claimProfileAndBid
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("users").doc(ALICE_UID), {
    userId: ALICE_UID,
    bID: "bID_alice",
    bIDLower: "alice",
    nickname: "Alice",
    email: "alice@example.com",
    status: "",
    identityKey: "alice_key",
    online: true,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(aliceDb.collection("bids").doc("alice"), {
    userId: ALICE_UID,
    bID: "bID_alice",
    bIDLower: "alice",
    nickname: "Alice",
    status: "",
    identityKey: "alice_key",
    online: true,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  // Exact get lookup by another user succeeds (without leaking email)
  const bobLookup = await assertSucceeds(bobDb.collection("bids").doc("alice").get());
  if (!bobLookup.exists || bobLookup.data().userId !== ALICE_UID) {
    throw new Error("Expected exact bID lookup to resolve Alice");
  }

  // Listing /bids collection must fail to prevent directory scraping
  await assertFails(bobDb.collection("bids").get());

  // Cross-user private PII read or profile overwrite must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("bids").doc("alice").set({
      userId: BOB_UID,
      bID: "bID_alice",
      bIDLower: "alice",
      nickname: "Hijacker",
      status: "",
      identityKey: "bob_key",
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid partial profile update succeeds; immutable field changes & future timestamps fail
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      nickname: "Alice Prime",
      status: "Encrypted",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bIDLower: "alice_new",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      nickname: "Future Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

// 3. EMPTY-COLLECTION SCOPED QUERIES
test("Scoped whereArrayContains queries succeed on empty collections and unfiltered queries fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("friend_requests").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("chats").where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    aliceDb.collection("calls").where("participantUids", "array-contains", ALICE_UID).get()
  );

  // Unfiltered queries must be rejected
  await assertFails(aliceDb.collection("friend_requests").get());
  await assertFails(aliceDb.collection("chats").get());
  await assertFails(aliceDb.collection("calls").get());
});

// 4. FRIEND REQUEST FLOW (CREATE, ACCEPT, DECLINE, RE-SEND, ISOLATION)
test("Cross-device friend request lifecycle works between Alice and Bob while isolating Eve", async () => {
  await testEnv.withSecurityRulesDisabled(seedUsers);

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  const reqId = deterministicPairId(ALICE_UID, BOB_UID);
  const participants = sortedParticipants(ALICE_UID, BOB_UID);
  const ts = new Date(Date.now() - 2000);

  // Alice sends pending request to Bob
  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).set({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      participantUids: participants,
      fromBid: "bID_alice",
      fromNickname: "Alice",
      fromIdentityKey: "alice_pub_key_base64",
      toBid: "bID_bob42",
      toNickname: "Bob",
      toIdentityKey: "bob_pub_key_base64",
      status: "pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice cannot self-accept her own outgoing request
  await assertFails(
    aliceDb.collection("friend_requests").doc(reqId).update({
      status: "accepted",
      toNickname: "Bob",
      toIdentityKey: "bob_pub_key_base64",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Eve cannot read or tamper with Alice/Bob request
  await assertFails(eveDb.collection("friend_requests").doc(reqId).get());
  await assertFails(
    eveDb.collection("friend_requests").where("participantUids", "array-contains", ALICE_UID).get()
  );

  // Bob queries incoming requests and declines, then Alice re-sends, then Bob accepts
  const bobQuery = await assertSucceeds(
    bobDb.collection("friend_requests").where("participantUids", "array-contains", BOB_UID).get()
  );
  if (bobQuery.size !== 1) {
    throw new Error(`Expected 1 friend request for Bob, got ${bobQuery.size}`);
  }

  await assertSucceeds(
    bobDb.collection("friend_requests").doc(reqId).update({
      status: "declined",
      toNickname: "Bob",
      toIdentityKey: "bob_pub_key_base64",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Alice re-sends after decline
  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).update({
      fromUid: ALICE_UID,
      toUid: BOB_UID,
      fromBid: "bID_alice",
      fromNickname: "Alice",
      fromIdentityKey: "alice_pub_key_base64",
      toBid: "bID_bob42",
      toNickname: "Bob",
      toIdentityKey: "bob_pub_key_base64",
      status: "pending",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Bob accepts
  await assertSucceeds(
    bobDb.collection("friend_requests").doc(reqId).update({
      status: "accepted",
      toNickname: "Bob",
      toIdentityKey: "bob_pub_key_base64",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

// 5. SHARED CHATS & REAL-TIME MESSAGES (CREATE, BATCH SEND, EDIT, REACTION, FLASH SHRED, DELETE)
test("Shared 1:1 chat and message operations sync across participants and block third parties", async () => {
  await testEnv.withSecurityRulesDisabled(seedUsers);

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  const chatId = deterministicPairId(ALICE_UID, BOB_UID);
  const participants = sortedParticipants(ALICE_UID, BOB_UID);
  const ts = new Date(Date.now() - 5000);

  // Create deterministic 1:1 chat
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantUids: participants,
      p1Uid: participants[0],
      p1Bid: "bID_alice",
      p1Name: "Alice",
      p2Uid: participants[1],
      p2Bid: "bID_bob42",
      p2Name: "Bob",
      lastMessagePreview: "End-to-end encrypted chat started",
      lastSenderUid: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Query empty messages subcollection with participant filter succeeds
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );

  // Alice sends a normal message + chat preview batch update (mirrors sendMessage)
  const msgId = "msg_1001";
  const sendTs = new Date(Date.now() - 4000);
  const msgBatch = aliceDb.batch();
  msgBatch.set(aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId), {
    chatId,
    senderUid: ALICE_UID,
    senderBid: "bID_alice",
    participantUids: participants,
    contentType: "text",
    plaintextPreview: "Hello Bob from real Firestore!",
    ciphertextBase64: "ZW5jcnlwdGVk",
    ratchetHeaderBase64: "aGVhZGVy",
    reactionsJson: "",
    blinkCount: 0,
    state: "sent",
    viewOnce: false,
    viewed: false,
    silent: false,
    edited: false,
    pinned: false,
    createdAt: sendTs,
    updatedAt: sendTs,
  });
  msgBatch.update(aliceDb.collection("chats").doc(chatId), {
    lastMessagePreview: "Hello Bob from real Firestore!",
    lastSenderUid: ALICE_UID,
    updatedAt: sendTs,
  });
  await assertSucceeds(msgBatch.commit());

  // Bob lists & updates read state + reaction + blink
  const bobMsgs = await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );
  if (bobMsgs.size !== 1) {
    throw new Error(`Expected 1 message for Bob, got ${bobMsgs.size}`);
  }

  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      state: "read",
      reactionsJson: '{"🔥":1}',
      blinkCount: 1,
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Bob CANNOT edit Alice's message text; Alice CAN edit her own message text
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      plaintextPreview: "Tampered by Bob",
      ciphertextBase64: "dGFtcGVy",
      ratchetHeaderBase64: "aGVhZGVy",
      edited: true,
      updatedAt: new Date(Date.now() - 2500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      plaintextPreview: "Hello Bob (edited)",
      ciphertextBase64: "ZW5jcnlwdGVkMg==",
      ratchetHeaderBase64: "aGVhZGVy",
      edited: true,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Alice sends view-once Flash message & Bob shreds it
  const flashId = "msg_flash_1002";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(flashId).set({
      chatId,
      senderUid: ALICE_UID,
      senderBid: "bID_alice",
      participantUids: participants,
      contentType: "flash",
      plaintextPreview: "Top secret code 7742",
      ciphertextBase64: "c2VjcmV0",
      ratchetHeaderBase64: "aGVhZGVy",
      reactionsJson: "",
      blinkCount: 0,
      state: "sent",
      viewOnce: true,
      viewed: false,
      silent: false,
      edited: false,
      pinned: false,
      createdAt: new Date(Date.now() - 1500),
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(flashId).update({
      viewed: true,
      plaintextPreview: "",
      ciphertextBase64: "",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Eve cannot read chat, list Alice/Bob messages, fetch a message, or write spoofed messages
  await assertFails(eveDb.collection("chats").doc(chatId).get());
  await assertFails(
    eveDb.collection("chats").doc(chatId).collection("messages").get()
  );
  await assertFails(
    eveDb.collection("chats").doc(chatId).collection("messages")
      .where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    eveDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get()
  );
  await assertFails(
    eveDb.collection("chats").doc(chatId).collection("messages").doc("eve_spoof").set({
      chatId,
      senderUid: EVE_UID,
      senderBid: "bID_eve",
      participantUids: [ALICE_UID, EVE_UID],
      contentType: "text",
      plaintextPreview: "Spoof",
      ciphertextBase64: "cw==",
      ratchetHeaderBase64: "aA==",
      reactionsJson: "",
      blinkCount: 0,
      state: "sent",
      viewOnce: false,
      viewed: false,
      silent: false,
      edited: false,
      pinned: false,
      createdAt: sendTs,
      updatedAt: sendTs,
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("bad_doc_id_field").set({
      id: "bad_doc_id_field", // @DocumentId must never be written into fields
      chatId,
      senderUid: ALICE_UID,
      senderBid: "bID_alice",
      participantUids: participants,
      contentType: "text",
      plaintextPreview: "Bad",
      ciphertextBase64: "Yg==",
      ratchetHeaderBase64: "aA==",
      reactionsJson: "",
      blinkCount: 0,
      state: "sent",
      viewOnce: false,
      viewed: false,
      silent: false,
      edited: false,
      pinned: false,
      createdAt: sendTs,
      updatedAt: sendTs,
    })
  );

  // Alice deletes her message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).delete()
  );
});

// 6. REAL-TIME CALL SIGNALING
test("Call signaling enforces valid status transitions and locks terminal states", async () => {
  await testEnv.withSecurityRulesDisabled(seedUsers);

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  const chatId = deterministicPairId(ALICE_UID, BOB_UID);
  const participants = sortedParticipants(ALICE_UID, BOB_UID);
  const callId = "call_9001";
  const ts = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).set({
      callerUid: ALICE_UID,
      calleeUid: BOB_UID,
      participantUids: participants,
      callerBid: "bID_alice",
      callerName: "Alice",
      calleeBid: "bID_bob42",
      calleeName: "Bob",
      chatId,
      video: true,
      status: "ringing",
      durationSec: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Eve cannot access call
  await assertFails(eveDb.collection("calls").doc(callId).get());

  // Bob accepts, then ends call
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).update({
      status: "accepted",
      durationSec: 0,
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).update({
      status: "ended",
      durationSec: 42,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state ('ended') cannot be re-opened
  await assertFails(
    bobDb.collection("calls").doc(callId).update({
      status: "ringing",
      durationSec: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
