const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_artist_01";
const BOB_UID = "bob_artist_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfilePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    artistName: "Atelier Artist",
    totalStrokes: 0,
    activeDays: 0,
    currentStreak: 0,
    longestStreak: 0,
    lastActiveDay: "",
    hourBucket: 498000,
    strokesThisHour: 0,
    selectedTool: "graphite_pencil",
    selectedColor: 4280491804,
    lastViewportX: 0.0,
    lastViewportY: 0.0,
    lastViewportZoom: 1.0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validStrokePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    authorName: "Atelier Artist",
    visibility: "public",
    toolId: "graphite_pencil",
    colorArgb: 4280491804,
    strokeWidth: 4.2,
    opacity: 0.78,
    seed: 123456,
    chunkId: "c_0_0",
    pointsX: [10.0, 24.5, 42.0],
    pointsY: [12.0, 18.0, 31.5],
    minX: 10.0,
    minY: 12.0,
    maxX: 42.0,
    maxY: 31.5,
    createdAt: now,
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

// 1. Unauthenticated Public Read-Only Wall vs. Strict Private/Write Denial
test("Unauthenticated user can view public wall_strokes read-only, but cannot list unfiltered, write, or access private collections", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID));
    await ctx.firestore().collection("wall_strokes").doc("public_stroke_1").set(
      validStrokePayload(ALICE_UID)
    );
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Public wall read-only (Wall Gazer) MUST SUCCEED when properly filtered
  await assertSucceeds(
    unauthDb.collection("wall_strokes").where("visibility", "==", "public").limit(600).get()
  );
  await assertSucceeds(
    unauthDb.collection("wall_strokes").doc("public_stroke_1").get()
  );

  // Unfiltered wall_strokes list MUST FAIL (Query Trust Test)
  await assertFails(unauthDb.collection("wall_strokes").get());

  // All writes & deletes MUST FAIL when unauthenticated
  await assertFails(
    unauthDb.collection("wall_strokes").doc("stroke_1").set(validStrokePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("wall_strokes").doc("public_stroke_1").delete()
  );

  // Private user profiles MUST remain strictly blocked when unauthenticated
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
});

// 2. User Profile Owner Isolation, Creation & Action-Based Partial Updates
test("Authenticated owner creates profile, updates viewport/prefs, and blocks cross-user/shadow/future writes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Valid Kotlin create payload
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );

  // Owner can read own profile; Bob cannot read or list Alice's profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());

  // Valid Action 2 partial update (preferences + synced viewport)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      artistName: "Clara Etcher",
      selectedTool: "stone_scratch",
      selectedColor: 4290267698,
      lastViewportX: 480.5,
      lastViewportY: -220.25,
      lastViewportZoom: 1.75,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject equipping a locked tool (felt_marker requires 25 strokes or 3 active days)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      selectedTool: "felt_marker",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject Shadow Update (ghost field)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      artistName: "Hacker",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      artistName: "Time Traveler",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject creating profile with @DocumentId "id" field or fake starting totalStrokes
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfilePayload(BOB_UID),
      id: BOB_UID,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set(
      validProfilePayload(BOB_UID, { totalStrokes: 100 })
    )
  );
});

// 3. Atomic Stroke Commit, Hourly Quota (<= 30), and Tool Unlock Enforcement
test("Atomic batch commit enforces hourly quota <= 30 and tool unlock progression", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Create Alice's initial profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );

  // Valid atomic batch: draw graphite_pencil stroke + increment profile counters
  const batch1 = aliceDb.batch();
  batch1.set(
    aliceDb.collection("wall_strokes").doc("stroke_001"),
    validStrokePayload(ALICE_UID)
  );
  batch1.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 1,
    activeDays: 1,
    currentStreak: 1,
    longestStreak: 1,
    lastActiveDay: "2026-11-30",
    hourBucket: 498000,
    strokesThisHour: 1,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(batch1.commit());

  // Locked tool (vine_charcoal) rejected when totalStrokes < 10 and activeDays < 2
  const lockedBatch = aliceDb.batch();
  lockedBatch.set(
    aliceDb.collection("wall_strokes").doc("stroke_locked"),
    validStrokePayload(ALICE_UID, { toolId: "vine_charcoal" })
  );
  lockedBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 2,
    strokesThisHour: 2,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertFails(lockedBatch.commit());

  // Seed Alice at 10 strokes & 30/30 hourly quota to verify both unlock AND quota cap
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).update({
      totalStrokes: 10,
      strokesThisHour: 30,
    });
  });

  // Attempting 31st stroke in the same hour must FAIL
  const overQuotaBatch = aliceDb.batch();
  overQuotaBatch.set(
    aliceDb.collection("wall_strokes").doc("stroke_over_quota"),
    validStrokePayload(ALICE_UID, { toolId: "vine_charcoal" })
  );
  overQuotaBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 11,
    strokesThisHour: 31,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertFails(overQuotaBatch.commit());

  // Next hour resets strokesThisHour to 1; now vine_charcoal SUCCEEDS because totalStrokes == 10!
  const unlockedBatch = aliceDb.batch();
  unlockedBatch.set(
    aliceDb.collection("wall_strokes").doc("stroke_charcoal_ok"),
    validStrokePayload(ALICE_UID, { toolId: "vine_charcoal" })
  );
  unlockedBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 11,
    hourBucket: 498001,
    strokesThisHour: 1,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(unlockedBatch.commit());
});

// 4. Shared Wall Query Alignment, Undo Ownership, and Immutability
test("Public wall queries require visibility or userId filter; only owner can undo (delete) own strokes", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(
      validProfilePayload(ALICE_UID, { totalStrokes: 1, strokesThisHour: 1 })
    );
    await ctx.firestore().collection("wall_strokes").doc("alice_stroke_1").set(
      validStrokePayload(ALICE_UID)
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Matches Kotlin WallRepository.observePublicWallStrokes()
  await assertSucceeds(
    bobDb.collection("wall_strokes").where("visibility", "==", "public").limit(600).get()
  );

  // Matches owner-filtered query
  await assertSucceeds(
    aliceDb.collection("wall_strokes").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered top-level query MUST FAIL (Query Trust Test)
  await assertFails(bobDb.collection("wall_strokes").get());

  // Strokes are immutable (nobody can update an etched stroke)
  await assertFails(
    aliceDb.collection("wall_strokes").doc("alice_stroke_1").update({ strokeWidth: 20.0 })
  );

  // Bob CANNOT delete Alice's stroke (anti-vandalism)
  await assertFails(bobDb.collection("wall_strokes").doc("alice_stroke_1").delete());

  // Alice CAN undo (delete) her own stroke in an atomic batch with quota refund
  const undoBatch = aliceDb.batch();
  undoBatch.delete(aliceDb.collection("wall_strokes").doc("alice_stroke_1"));
  undoBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 0,
    hourBucket: 498000,
    strokesThisHour: 0,
    updatedAt: new Date(Date.now() - 400),
  });
  await assertSucceeds(undoBatch.commit());
});

// 5. UGC Safety: Guidelines Acceptance, Artist Blocking, Wall Reports, and Account Deletion
test("Users can accept guidelines, block artists, submit isolated UGC reports, and delete own data", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID));
    await ctx.firestore().collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID));
    await ctx.firestore().collection("wall_strokes").doc("bob_stroke_99").set(
      validStrokePayload(BOB_UID, { authorName: "Bob Sketcher" })
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Alice accepts guidelines & blocks Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      guidelinesAccepted: true,
      blockedUserIds: [BOB_UID],
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Alice submits a valid moderation report against Bob's existing stroke
  const validReport = {
    reporterId: ALICE_UID,
    reportedUserId: BOB_UID,
    reportedAuthorName: "Bob Sketcher",
    strokeId: "bob_stroke_99",
    chunkId: "c_0_0",
    reason: "spam_or_vandalism",
    details: "Repeated scribbles covering artwork",
    createdAt: new Date(Date.now() - 300),
  };
  await assertSucceeds(
    aliceDb.collection("wall_reports").doc("report_001").set(validReport)
  );

  // Unauthenticated and Bob CANNOT read or list Alice's reports
  await assertFails(unauthDb.collection("wall_reports").doc("report_001").get());
  await assertFails(bobDb.collection("wall_reports").doc("report_001").get());
  await assertFails(bobDb.collection("wall_reports").get());

  // Self-reporting or invalid reason or non-existent stroke MUST FAIL
  await assertFails(
    bobDb.collection("wall_reports").doc("report_self").set({
      ...validReport,
      reporterId: BOB_UID,
      reportedUserId: BOB_UID,
    })
  );
  await assertFails(
    aliceDb.collection("wall_reports").doc("report_bad_reason").set({
      ...validReport,
      reason: "invalid_reason",
    })
  );
  await assertFails(
    aliceDb.collection("wall_reports").doc("report_missing_stroke").set({
      ...validReport,
      strokeId: "does_not_exist",
    })
  );

  // Reports are immutable
  await assertFails(
    aliceDb.collection("wall_reports").doc("report_001").update({ details: "edited" })
  );

  // Account deletion: Alice can list & delete her own reports and delete her own profile
  await assertSucceeds(
    aliceDb.collection("wall_reports").where("reporterId", "==", ALICE_UID).get()
  );
  await assertSucceeds(aliceDb.collection("wall_reports").doc("report_001").delete());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

// 6. Saved Corners (/users/{userId}/bookmarks/{bookmarkId}) Owner Isolation & Validation
test("Owner can create, list, and delete Saved Corners; cross-user, unauthenticated, and invalid writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const validBookmark = {
    label: "Botanical Alcove",
    x: 420.5,
    y: -180.0,
    zoom: 1.5,
    chunkId: "c_0_-1",
    createdAt: new Date(Date.now() - 1000),
  };

  // Owner create & list & get succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").set(validBookmark)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").get()
  );

  // Unauthenticated and Bob cannot read, list, create, or delete Alice's bookmarks
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_02").set(validBookmark)
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").delete()
  );

  // Oversized label, shadow field, future timestamp, coordinate tampering, and unauthorized updates MUST FAIL
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_long").set({
      ...validBookmark,
      label: "A".repeat(40),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_shadow").set({
      ...validBookmark,
      extra: true,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_future").set({
      ...validBookmark,
      createdAt: new Date(Date.now() + 60000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").update({
      label: "Hijacked",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").update({
      label: "Moved",
      x: 999,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").update({
      label: "",
    })
  );

  // Owner label-only rename succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").update({
      label: "Renamed Alcove",
    })
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("bookmarks").doc("bm_01").delete()
  );
});

// 7. Quiet Reactions (/wall_admires/{admireId}) Deterministic ID, Anti-Self-Admire & Public Counts
test("Users can admire other artists' strokes once, read public counts, and un-admire; self/spoof/unauth writes fail", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID));
    await ctx.firestore().collection("users").doc(BOB_UID).set(validProfilePayload(BOB_UID));
    await ctx.firestore().collection("wall_strokes").doc("bob_stroke_1").set(
      validStrokePayload(BOB_UID, { authorName: "Bob Sketcher" })
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const admireId = `bob_stroke_1__${ALICE_UID}`;
  const validAdmire = {
    userId: ALICE_UID,
    strokeId: "bob_stroke_1",
    strokeAuthorId: BOB_UID,
    visibility: "public",
    createdAt: new Date(Date.now() - 1000),
  };

  // Signed-in existence check on not-yet-admired stroke succeeds; unauthenticated probe fails
  await assertSucceeds(
    aliceDb.collection("wall_admires").doc(admireId).get()
  );
  await assertFails(
    unauthDb.collection("wall_admires").doc(admireId).get()
  );

  // Alice admires Bob's stroke with deterministic ID
  await assertSucceeds(
    aliceDb.collection("wall_admires").doc(admireId).set(validAdmire)
  );

  // Public filtered read succeeds for unauthenticated Wall Gazer and signed-in users
  await assertSucceeds(
    unauthDb.collection("wall_admires").where("visibility", "==", "public").get()
  );
  await assertSucceeds(
    bobDb.collection("wall_admires").where("visibility", "==", "public").get()
  );
  await assertSucceeds(
    aliceDb.collection("wall_admires").where("userId", "==", ALICE_UID).get()
  );

  // Unfiltered list MUST FAIL (Query Trust Test)
  await assertFails(unauthDb.collection("wall_admires").get());
  await assertFails(bobDb.collection("wall_admires").get());

  // Unauthenticated write MUST FAIL
  await assertFails(
    unauthDb.collection("wall_admires").doc("bob_stroke_1__anon").set({
      ...validAdmire,
      userId: "anon",
    })
  );

  // Bob cannot admire his own stroke
  await assertFails(
    bobDb.collection("wall_admires").doc(`bob_stroke_1__${BOB_UID}`).set({
      userId: BOB_UID,
      strokeId: "bob_stroke_1",
      strokeAuthorId: BOB_UID,
      visibility: "public",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Wrong document ID (duplicate-bypass attempt) MUST FAIL
  await assertFails(
    aliceDb.collection("wall_admires").doc("custom_id_bypass").set(validAdmire)
  );

  // Spoofed strokeAuthorId or non-existent stroke MUST FAIL
  await assertFails(
    aliceDb.collection("wall_admires").doc(`missing_stroke__${ALICE_UID}`).set({
      ...validAdmire,
      strokeId: "missing_stroke",
    })
  );
  await assertFails(
    aliceDb.collection("wall_admires").doc(`bob_stroke_1__${ALICE_UID}`).set({
      ...validAdmire,
      strokeAuthorId: "someone_else",
    })
  );

  // Updates are forbidden; Bob cannot delete Alice's admire; Alice CAN delete her own admire
  await assertFails(
    aliceDb.collection("wall_admires").doc(admireId).update({ visibility: "private" })
  );
  await assertFails(
    bobDb.collection("wall_admires").doc(admireId).delete()
  );
  await assertSucceeds(
    aliceDb.collection("wall_admires").doc(admireId).delete()
  );
});

// 8. Blend Modes, Opacity Bounds, Master Pigments & Scalable Public Wall Limit
test("Wall strokes accept optional valid blendMode and opacity bounds, reject invalid blendMode, and support scaled wall fetch limit", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );

  // Valid blendMode + Master Pigment ARGB + custom opacity succeed
  const validModes = ["normal", "multiply", "screen", "overlay"];
  for (let i = 0; i < validModes.length; i++) {
    const mode = validModes[i];
    const batch = aliceDb.batch();
    batch.set(
      aliceDb.collection("wall_strokes").doc(`blend_stroke_${mode}`),
      validStrokePayload(ALICE_UID, {
        colorArgb: 4280241804, // Lapis Lazuli Master Pigment
        opacity: 0.35 + i * 0.2,
        blendMode: mode,
      })
    );
    batch.update(aliceDb.collection("users").doc(ALICE_UID), {
      totalStrokes: i + 1,
      activeDays: 1,
      currentStreak: 1,
      longestStreak: 1,
      lastActiveDay: "2026-12-03",
      hourBucket: 498000,
      strokesThisHour: i + 1,
      updatedAt: new Date(Date.now() - 300),
    });
    await assertSucceeds(batch.commit());
  }

  // Invalid blendMode MUST FAIL
  const badBlendBatch = aliceDb.batch();
  badBlendBatch.set(
    aliceDb.collection("wall_strokes").doc("blend_stroke_invalid"),
    validStrokePayload(ALICE_UID, { blendMode: "xor" })
  );
  badBlendBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 5,
    strokesThisHour: 5,
    updatedAt: new Date(Date.now() - 200),
  });
  await assertFails(badBlendBatch.commit());

  // Out-of-range opacity MUST FAIL
  const badOpacityBatch = aliceDb.batch();
  badOpacityBatch.set(
    aliceDb.collection("wall_strokes").doc("opacity_too_low"),
    validStrokePayload(ALICE_UID, { opacity: 0.05, blendMode: "multiply" })
  );
  badOpacityBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 5,
    strokesThisHour: 5,
    updatedAt: new Date(Date.now() - 200),
  });
  await assertFails(badOpacityBatch.commit());

  // Scaled live wall stream limit (1200) succeeds for both authenticated and Wall Gazer users
  await assertSucceeds(
    aliceDb.collection("wall_strokes").where("visibility", "==", "public").limit(1200).get()
  );
  await assertSucceeds(
    unauthDb.collection("wall_strokes").where("visibility", "==", "public").limit(1200).get()
  );
});

// 9. Sector-Chunked Cloud Loading (visibility + chunkId equality query alignment)
test("Sector-chunked queries return targeted sector strokes for signed-in and Wall Gazer clients while rejecting unfiltered chunk queries", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("wall_strokes").doc("historic_sector_stroke").set(
      validStrokePayload(ALICE_UID, {
        chunkId: "c_4_-3",
        pointsX: [5000.0, 5040.0],
        pointsY: [-3400.0, -3380.0],
        minX: 5000.0,
        minY: -3400.0,
        maxX: 5040.0,
        maxY: -3380.0,
      })
    );
    await ctx.firestore().collection("wall_strokes").doc("origin_sector_stroke").set(
      validStrokePayload(BOB_UID, { chunkId: "c_0_0" })
    );
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  // Signed-in sector query (matches WallRepository.fetchSectorStrokes & observeSectorStrokes)
  const aliceSnap = await assertSucceeds(
    aliceDb
      .collection("wall_strokes")
      .where("visibility", "==", "public")
      .where("chunkId", "==", "c_4_-3")
      .limit(400)
      .get()
  );
  if (aliceSnap.size !== 1 || aliceSnap.docs[0].id !== "historic_sector_stroke") {
    throw new Error(`Expected 1 historic stroke in c_4_-3, got ${aliceSnap.size}`);
  }

  // Read-only / Wall Gazer sector query MUST SUCCEED
  const guestSnap = await assertSucceeds(
    unauthDb
      .collection("wall_strokes")
      .where("visibility", "==", "public")
      .where("chunkId", "==", "c_4_-3")
      .limit(400)
      .get()
  );
  if (guestSnap.size !== 1 || guestSnap.docs[0].id !== "historic_sector_stroke") {
    throw new Error(`Expected 1 historic stroke for guest in c_4_-3, got ${guestSnap.size}`);
  }

  // Filtering by chunkId alone WITHOUT visibility == 'public' MUST FAIL (Query Trust Test)
  await assertFails(
    aliceDb.collection("wall_strokes").where("chunkId", "==", "c_4_-3").limit(400).get()
  );
  await assertFails(
    unauthDb.collection("wall_strokes").where("chunkId", "==", "c_4_-3").limit(400).get()
  );
});

// 10. Admin & Moderator RBAC: Stroke Moderation, Extra Hourly Quota, Staff Roles & Anti-Escalation
test("Admin and Moderator RBAC enforces stroke deletion, extraHourlyQuota boosts, report triage, and prevents privilege escalation", async () => {
  const ADMIN_UID = "admin_david_01";
  const SPOOF_UID = "spoof_unverified_01";
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ADMIN_UID).set(
      validProfilePayload(ADMIN_UID, { artistName: "David S." })
    );
    await ctx.firestore().collection("users").doc(ALICE_UID).set(
      validProfilePayload(ALICE_UID, { artistName: "Alice A.", totalStrokes: 30, strokesThisHour: 30 })
    );
    await ctx.firestore().collection("users").doc(BOB_UID).set(
      validProfilePayload(BOB_UID, { artistName: "Bob B." })
    );
    await ctx.firestore().collection("wall_strokes").doc("alice_stroke_mod").set(
      validStrokePayload(ALICE_UID, { authorName: "Alice A." })
    );
    await ctx.firestore().collection("wall_strokes").doc("bob_stroke_mod").set(
      validStrokePayload(BOB_UID, { authorName: "Bob B." })
    );
    await ctx.firestore().collection("wall_reports").doc("rep_mod_1").set({
      reporterId: BOB_UID,
      reportedUserId: ALICE_UID,
      reportedAuthorName: "Alice A.",
      strokeId: "alice_stroke_mod",
      chunkId: "c_0_0",
      reason: "spam_or_vandalism",
      details: "Test report",
      createdAt: now,
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "davidsteltz@gmail.com",
    email_verified: true,
  }).firestore();
  const spoofDb = testEnv.authenticatedContext(SPOOF_UID, {
    email: "davidsteltz@gmail.com",
    email_verified: false,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Unverified email spoof MUST NOT get admin powers
  await assertFails(spoofDb.collection("users").get());
  await assertFails(spoofDb.collection("wall_strokes").doc("alice_stroke_mod").delete());

  // Regular user (Alice) CANNOT grant herself extraHourlyQuota, list users, or create staff role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      extraHourlyQuota: 100,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    aliceDb.collection("staff_roles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      role: "admin",
      artistName: "Alice A.",
      grantedBy: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("wall_meta").doc("artist_alerts").get());

  // Bootstrap Admin CAN list all users & reports, read/write /wall_meta, and boost quotas (both Alice and self!)
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(adminDb.collection("wall_reports").get());
  await assertSucceeds(
    adminDb.collection("wall_meta").doc("artist_alerts").set({
      notifiedUserIds: [ALICE_UID],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      extraHourlyQuota: 30,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).update({
      extraHourlyQuota: 100,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Alice can now commit stroke #31 in the same hour because her effective limit is 60/hr!
  const boostedBatch = aliceDb.batch();
  boostedBatch.set(
    aliceDb.collection("wall_strokes").doc("alice_stroke_31"),
    validStrokePayload(ALICE_UID)
  );
  boostedBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    totalStrokes: 31,
    strokesThisHour: 31,
    updatedAt: new Date(Date.now() - 100),
  });
  await assertSucceeds(boostedBatch.commit());

  // Admin promotes Bob to Moderator
  await assertSucceeds(
    adminDb.collection("staff_roles").doc(BOB_UID).set({
      userId: BOB_UID,
      role: "moderator",
      artistName: "Bob B.",
      grantedBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Moderator Bob CAN delete Alice's stroke, list reports, and resolve reports
  await assertSucceeds(bobDb.collection("wall_strokes").doc("alice_stroke_mod").delete());
  await assertSucceeds(bobDb.collection("wall_reports").get());
  await assertSucceeds(bobDb.collection("wall_reports").doc("rep_mod_1").delete());

  // Moderator Bob CANNOT adjust quotas or escalate himself to Admin
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      extraHourlyQuota: 50,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    bobDb.collection("staff_roles").doc(BOB_UID).update({
      role: "admin",
      grantedBy: BOB_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Admin can delete any stroke and revoke Bob's moderator role
  await assertSucceeds(adminDb.collection("wall_strokes").doc("bob_stroke_mod").delete());
  await assertSucceeds(adminDb.collection("staff_roles").doc(BOB_UID).delete());
});

// 11. Private Studios: Lease Allowance, All-Tools Unlocked, Secret Invite Join, Roles & 90-Day Grace Read-Only
test("Private Studios enforce lease allowance, member isolation, invite joins, unlocked late-game tools, and 90-day grace read-only mode", async () => {
  const ADMIN_UID = "admin_david_studio";
  const CHARLIE_UID = "charlie_outsider_03";
  const now = new Date(Date.now() - 1000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ADMIN_UID).set(
      validProfilePayload(ADMIN_UID, { artistName: "David S." })
    );
    await ctx.firestore().collection("users").doc(ALICE_UID).set(
      validProfilePayload(ALICE_UID, { artistName: "Alice A.", totalStrokes: 0 })
    );
    await ctx.firestore().collection("users").doc(BOB_UID).set(
      validProfilePayload(BOB_UID, { artistName: "Bob B.", totalStrokes: 0 })
    );
    await ctx.firestore().collection("users").doc(CHARLIE_UID).set(
      validProfilePayload(CHARLIE_UID, { artistName: "Charlie C." })
    );
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: "davidsteltz@gmail.com",
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const studioPayload = {
    ownerId: ALICE_UID,
    ownerName: "Alice A.",
    name: "Alice's Loft",
    surfaceTone: "paper",
    leaseStatus: "active",
    memberIds: [ALICE_UID],
    memberRoles: { [ALICE_UID]: "owner" },
    memberNames: { [ALICE_UID]: "Alice A." },
    inviteEnabled: true,
    inviteCode: "ATELIER7",
    inviteDefaultRole: "collaborator",
    createdAt: now,
    updatedAt: now,
  };

  // Alice cannot self-grant studioLeaseSlots or create a studio without a lease slot
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      studioLeaseSlots: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("private_studios").doc("studio_alice_1").set(studioPayload)
  );

  // Admin grants Alice 1 studio lease slot
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      studioLeaseSlots: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice creates her Private Studio and secret invite lookup record
  await assertSucceeds(
    aliceDb.collection("private_studios").doc("studio_alice_1").set(studioPayload)
  );
  await assertSucceeds(
    aliceDb.collection("studio_invites").doc("ATELIER7").set({
      studioId: "studio_alice_1",
      studioName: "Alice's Loft",
      ownerId: ALICE_UID,
      ownerName: "Alice A.",
      defaultRole: "collaborator",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invite enumeration (list) MUST FAIL; direct get by signed-in user succeeds; unauth fails
  await assertFails(bobDb.collection("studio_invites").get());
  await assertFails(unauthDb.collection("studio_invites").doc("ATELIER7").get());
  await assertSucceeds(bobDb.collection("studio_invites").doc("ATELIER7").get());

  // Outsiders & unauthenticated users cannot read or list Alice's studio or its strokes
  await assertFails(unauthDb.collection("private_studios").doc("studio_alice_1").get());
  await assertFails(charlieDb.collection("private_studios").doc("studio_alice_1").get());
  await assertFails(charlieDb.collection("private_studios").get());
  await assertFails(
    charlieDb.collection("private_studios").doc("studio_alice_1").collection("strokes").get()
  );

  // Alice (totalStrokes == 0) can immediately draw late-game Street Kit spray_fat in her Private Studio!
  await assertSucceeds(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("strokes")
      .doc("priv_stroke_1")
      .set(validStrokePayload(ALICE_UID, { visibility: "private", toolId: "spray_fat" }))
  );

  // Public visibility stroke is rejected inside private studio subcollection
  await assertFails(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("strokes")
      .doc("priv_stroke_bad_vis")
      .set(validStrokePayload(ALICE_UID, { visibility: "public" }))
  );

  // Studio bookmark creation, label-only rename & listing work for owner
  await assertSucceeds(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("bookmarks")
      .doc("sbm_1")
      .set({
        label: "Portrait Corner",
        x: 120.0,
        y: -80.0,
        zoom: 1.4,
        chunkId: "c_0_-1",
        createdAt: now,
      })
  );
  await assertSucceeds(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("bookmarks")
      .doc("sbm_1")
      .update({ label: "Studio Portrait" })
  );
  await assertFails(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("bookmarks")
      .doc("sbm_1")
      .update({ label: "Moved", x: 500 })
  );

  // Bob joins via invite code as collaborator; cannot self-escalate to owner
  await assertFails(
    bobDb.collection("private_studios").doc("studio_alice_1").update({
      memberIds: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "owner", [BOB_UID]: "owner" },
      memberNames: { [ALICE_UID]: "Alice A.", [BOB_UID]: "Bob B." },
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertSucceeds(
    bobDb.collection("private_studios").doc("studio_alice_1").update({
      memberIds: [ALICE_UID, BOB_UID],
      memberRoles: { [ALICE_UID]: "owner", [BOB_UID]: "collaborator" },
      memberNames: { [ALICE_UID]: "Alice A.", [BOB_UID]: "Bob B." },
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Member-filtered list query succeeds for Bob & Alice
  await assertSucceeds(
    bobDb.collection("private_studios").where("memberIds", "array-contains", BOB_UID).get()
  );

  // Collaborator Bob can read strokes, draw gouache_paint (even with 0 public strokes), and undo his own stroke
  await assertSucceeds(
    bobDb.collection("private_studios").doc("studio_alice_1").collection("strokes").get()
  );
  await assertSucceeds(
    bobDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("strokes")
      .doc("bob_priv_stroke")
      .set(validStrokePayload(BOB_UID, { visibility: "private", toolId: "gouache_paint" }))
  );
  // Collaborator Bob cannot delete Alice's stroke, but Alice (studio owner) can delete Bob's stroke
  await assertFails(
    bobDb.collection("private_studios").doc("studio_alice_1").collection("strokes").doc("priv_stroke_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("private_studios").doc("studio_alice_1").collection("strokes").doc("bob_priv_stroke").delete()
  );

  // Owner downgrades Bob to read-only visitor -> Bob can still view strokes, but cannot draw
  await assertSucceeds(
    aliceDb.collection("private_studios").doc("studio_alice_1").update({
      memberRoles: { [ALICE_UID]: "owner", [BOB_UID]: "visitor" },
      updatedAt: new Date(Date.now() - 250),
    })
  );
  await assertSucceeds(
    bobDb.collection("private_studios").doc("studio_alice_1").collection("strokes").get()
  );
  await assertFails(
    bobDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("strokes")
      .doc("bob_visitor_blocked")
      .set(validStrokePayload(BOB_UID, { visibility: "private" }))
  );

  // Bob can voluntarily leave the studio
  await assertSucceeds(
    bobDb.collection("private_studios").doc("studio_alice_1").update({
      memberIds: [ALICE_UID],
      memberRoles: { [ALICE_UID]: "owner" },
      memberNames: { [ALICE_UID]: "Alice A." },
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Admin transitions studio to 90-day read-only grace period
  const graceEndsAt = new Date(Date.now() + 90 * 24 * 60 * 60 * 1000);
  await assertSucceeds(
    adminDb.collection("private_studios").doc("studio_alice_1").update({
      leaseStatus: "grace",
      graceEndsAt,
      updatedAt: new Date(Date.now() - 150),
    })
  );

  // During grace: Alice can STILL read her studio & strokes (for viewing & exporting), but CANNOT draw or delete strokes!
  await assertSucceeds(aliceDb.collection("private_studios").doc("studio_alice_1").get());
  await assertSucceeds(
    aliceDb.collection("private_studios").doc("studio_alice_1").collection("strokes").get()
  );
  await assertFails(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("strokes")
      .doc("grace_blocked_stroke")
      .set(validStrokePayload(ALICE_UID, { visibility: "private" }))
  );
  await assertFails(
    aliceDb
      .collection("private_studios")
      .doc("studio_alice_1")
      .collection("strokes")
      .doc("priv_stroke_1")
      .delete()
  );

  // Alice cannot self-reactivate leaseStatus from grace to active
  await assertFails(
    aliceDb.collection("private_studios").doc("studio_alice_1").update({
      leaseStatus: "active",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});






