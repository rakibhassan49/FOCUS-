const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const nowDate = () => new Date();

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const LEADER_UID = "leader_001";
const ADMIN_UID = "admin_001";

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

test("Unauthenticated user cannot read or list prospects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("prospects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
});

test("Owner can create and read their own user profile; stranger cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      email: "arif@example.com",
      leaderCode: "FC1001",
      isActive: false,
      ancestorUids: [LEADER_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  const leaderDb = testEnv.authenticatedContext(LEADER_UID).firestore();
  await assertSucceeds(leaderDb.collection("users").doc(ALICE_UID).get());

  // Owner and upline ancestor can update challengeStats; stranger or unexpected field fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      challengeStats: { bestProgressPct: 88.5, trophyEarned: true },
      updatedAt: nowDate(),
    })
  );
  await assertSucceeds(
    leaderDb.collection("users").doc(ALICE_UID).update({
      challengeStats: { bestProgressPct: 91.0, trophyEarned: true },
      updatedAt: nowDate(),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      challengeStats: { bestProgressPct: 99.0, trophyEarned: true },
      updatedAt: nowDate(),
    })
  );
  await assertFails(
    leaderDb.collection("users").doc(ALICE_UID).update({
      name: "Tampered by leader",
      updatedAt: nowDate(),
    })
  );
});

test("Prospect creation, upline read, stranger denial, and ghost field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  const validProspect = {
    ownerUid: ALICE_UID,
    ownerName: "আরিফ রহমান",
    ancestorUids: [LEADER_UID],
    namePrimary: "মোঃ করিম",
    phones: ["01812-345678"],
    normalizedPhones: ["01812345678"],
    status: "LEAD",
    createdDateBdt: "2026-11-15",
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(aliceDb.collection("prospects").doc("p_1").set(validProspect));

  // Ghost field rejection
  await assertFails(
    aliceDb.collection("prospects").doc("p_2").set({
      ...validProspect,
      ghostField: "hack",
    })
  );

  // Stranger Bob cannot read Alice's prospect
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("prospects").doc("p_1").get());
  await assertFails(bobDb.collection("prospects").get());

  // Upline Leader can read & query downline prospects
  const leaderDb = testEnv.authenticatedContext(LEADER_UID).firestore();
  await assertSucceeds(leaderDb.collection("prospects").doc("p_1").get());
  await assertSucceeds(
    leaderDb.collection("prospects").where("ancestorUids", "array-contains", LEADER_UID).get()
  );
});

test("Phone registry allows exact lookup by signed-in user and blocks list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  await assertSucceeds(
    aliceDb.collection("phone_registry").doc("01812345678").set({
      normalizedPhone: "01812345678",
      ownerUid: ALICE_UID,
      ownerName: "আরিফ রহমান",
      prospectId: "p_1",
      createdDateBdt: "2026-11-15",
      status: "LEAD",
      updatedAt: now,
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("phone_registry").doc("01812345678").get());
  await assertFails(bobDb.collection("phone_registry").get());
});

test("Admin-only school content enforces admin check and verified email check", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("school_tips").doc("t_1").set({
      title: "Fake Tip",
      details: "Details",
      createdByUid: ALICE_UID,
      createdAt: nowDate(),
    })
  );

  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: "moshiurrahaman2013@gmail.com",
    email_verified: false,
  }).firestore();
  await assertFails(
    spoofAdminDb.collection("school_tips").doc("t_2").set({
      title: "Spoof Tip",
      details: "Details",
      createdByUid: "spoof_uid",
      createdAt: nowDate(),
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    adminDb.collection("school_tips").doc("t_1").set({
      title: "Real Tip",
      details: "Valid coaching details",
      createdByUid: ADMIN_UID,
      publishDateBdt: "2026-12-13",
      isPublished: false,
      staggerPerUser: true,
      userDeliveryDates: { [ALICE_UID]: "2026-12-13", [BOB_UID]: "2026-12-14" },
      notifiedUids: [ALICE_UID],
      createdAt: nowDate(),
      updatedAt: nowDate(),
    })
  );
  await assertSucceeds(aliceDb.collection("school_tips").get());

  // Admin can edit and delete tips; non-admin cannot
  await assertFails(
    aliceDb.collection("school_tips").doc("t_1").update({
      title: "Hacked Tip",
      updatedAt: nowDate(),
    })
  );
  await assertSucceeds(
    adminDb.collection("school_tips").doc("t_1").update({
      title: "Edited Real Tip",
      updatedAt: nowDate(),
    })
  );
  await assertFails(aliceDb.collection("school_tips").doc("t_1").delete());
  await assertSucceeds(adminDb.collection("school_tips").doc("t_1").delete());
});

test("Prospect allows occupationDetail and app_config restricts OTA update fields to Admin", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = nowDate();
  await assertSucceeds(
    aliceDb.collection("prospects").doc("p_occ").set({
      ownerUid: ALICE_UID,
      ownerName: "আরিফ রহমান",
      ancestorUids: [LEADER_UID],
      namePrimary: "তানভীর হাসান",
      occupation: "চাকরী",
      occupationDetail: "ব্যাংক কর্মকর্তা",
      phones: ["01712-345678"],
      normalizedPhones: ["01712345678"],
      status: "LEAD",
      createdDateBdt: "2026-11-15",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin cannot publish app_config updates
  await assertFails(
    aliceDb.collection("app_config").doc("global").set({
      cycleEndDay: 15,
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateUrl: "https://example.com/focus.apk",
      releaseNotes: "নতুন ফিচার",
      liveNoticeBanner: "আপডেট প্রকাশিত",
      configSyncVersion: 1,
      updatedByUid: ALICE_UID,
      updatedAt: now,
    })
  );

  // Admin can publish OTA update & custom accounting cycle config, and signed-in agents can read it
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      cycleEndDay: 15,
      currentCycleStartDateBdt: "2026-12-16",
      currentCycleEndDateBdt: "2027-01-15",
      lastCycleClosedAtMs: 1797336000000,
      lastCycleClosedDateBdt: "2026-12-15",
      lastCycleClosedEndDateBdt: "2026-12-15",
      cycleHistory: [{ startDateBdt: "2026-11-16", endDateBdt: "2026-12-15", monthKey: "2026-11", closedAtEpochMs: 1797336000000, closedDateBdt: "2026-12-15", autoClosed: false }],
      latestVersionCode: 2,
      latestVersionName: "1.1",
      updateUrl: "https://example.com/focus.apk",
      releaseNotes: "নতুন ফিচার",
      liveNoticeBanner: "আপডেট প্রকাশিত",
      configSyncVersion: 1,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("app_config").doc("global").get());
});

test("User directory and team meetings enforce participant scoping and join-only updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const leaderDb = testEnv.authenticatedContext(LEADER_UID).firestore();
  const now = nowDate();

  // Signed-in user can publish own user_directory entry, cannot spoof another uid
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      branch: "ঢাকা",
      leaderCode: "10001",
      isActive: true,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "হ্যাক",
      designation: "AM",
      leaderCode: "10001",
      isActive: true,
      updatedAt: now,
    })
  );

  // Alice creates a selected meeting inviting LEADER_UID only (not BOB_UID)
  const meetingDoc = {
    title: "সাপ্তাহিক টিম মিটিং",
    meetingType: "MEETING",
    description: "লক্ষ্যমাত্রা পর্যালোচনা",
    dateBdt: "2026-12-06",
    timeBdt: "সকাল ১০:০০",
    startTime24: "10:00",
    placeOrLink: "জুম লিংক",
    audienceType: "SELECTED",
    organizerUid: ALICE_UID,
    organizerName: "আরিফ রহমান",
    organizerDesignation: "UM",
    invitedUids: [LEADER_UID],
    participantUids: [ALICE_UID, LEADER_UID],
    joinedUids: [],
    joinedNames: [],
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(aliceDb.collection("meetings").doc("m_1").set(meetingDoc));

  // Uninvited Bob cannot read SELECTED meeting
  await assertFails(bobDb.collection("meetings").doc("m_1").get());

  // Invited Leader can read and join (updating only joinedUids, joinedNames, updatedAt), but cannot edit title
  await assertSucceeds(leaderDb.collection("meetings").doc("m_1").get());
  await assertSucceeds(
    leaderDb.collection("meetings").doc("m_1").update({
      joinedUids: [LEADER_UID],
      joinedNames: ["লিডার"],
      updatedAt: now,
    })
  );
  await assertFails(
    leaderDb.collection("meetings").doc("m_1").update({
      title: "পরিবর্তিত শিরোনাম",
      updatedAt: now,
    })
  );
});

test("Permanent numeric leaderCode is locked against non-admin overwrite and school_tips reads enforce strict owner/admin access", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = nowDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      email: "arif@example.com",
      leaderCode: "10005",
      isActive: true,
      ancestorUids: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin user cannot overwrite permanent numeric leaderCode (>= 10000)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      leaderCode: "10099",
      updatedAt: nowDate(),
    })
  );

  // Non-admin can update other profile fields while keeping leaderCode unchanged
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      leaderCode: "10005",
      phone: "01712345678",
      updatedAt: nowDate(),
    })
  );

  // Admin can publish scheduled school_tip + global mandatory update + cycle history
  await assertSucceeds(
    adminDb.collection("school_tips").doc("tip_sched").set({
      title: "আগামীকালের টিপস",
      details: "বিস্তারিত কৌশল",
      createdByUid: ADMIN_UID,
      publishDateBdt: "2026-12-20",
      isPublished: false,
      publishedAtMs: 0,
      publishedAtBdt: "",
      createdAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      cycleEndDay: 15,
      currentCycleStartDateBdt: "2026-11-16",
      currentCycleEndDateBdt: "2026-12-15",
      cycleHistory: [{ startDateBdt: "2026-10-16", endDateBdt: "2026-11-15", monthKey: "2026-11" }],
      latestVersionCode: 2,
      latestVersionName: "1.0.1",
      previousVersionCode: 1,
      previousVersionName: "1.0.0",
      updateUrl: "https://github.com/rakibhassan49/FOCUS/releases/download/v1.0.0/FOCUS.apk",
      releaseNotes: "জরুরি বাগ ফিক্স",
      liveNoticeBanner: "",
      mandatoryUpdate: true,
      updateAnnouncedAtMs: 1765000000000,
      updateReleaseNonce: 2,
      configSyncVersion: 2,
      updatedByUid: ADMIN_UID,
      updatedAt: now,
    })
  );

  // Alice records read receipt under /school_tips/tip_sched/reads/ALICE_UID; Bob cannot list or spoof
  await assertSucceeds(
    aliceDb.collection("school_tips").doc("tip_sched").collection("reads").doc(ALICE_UID).set({
      tipId: "tip_sched",
      uid: ALICE_UID,
      userName: "আরিফ রহমান",
      email: "arif@example.com",
      phone: "01712345678",
      seenAtBdt: "১২/১২/২০২৬, সকাল ১০:০০",
      seenAtMs: 1765000001000,
    })
  );
  await assertFails(
    bobDb.collection("school_tips").doc("tip_sched").collection("reads").doc(ALICE_UID).set({
      tipId: "tip_sched",
      uid: ALICE_UID,
      userName: "Fake",
      seenAtBdt: "now",
      seenAtMs: 1,
    })
  );
  await assertFails(bobDb.collection("school_tips").doc("tip_sched").collection("reads").get());
  await assertSucceeds(adminDb.collection("school_tips").doc("tip_sched").collection("reads").get());

  // User directory supports email, phone, photoUrl
  await assertSucceeds(
    aliceDb.collection("user_directory").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      branch: "ঢাকা",
      leaderCode: "10005",
      email: "arif@example.com",
      phone: "01712345678",
      photoUrl: "https://example.com/photo.jpg",
      isActive: true,
      updatedAt: now,
    })
  );

  // Admin can permanently delete user attendance, logs, notifications, and profile
  await assertSucceeds(
    aliceDb.collection("attendance").doc(`${ALICE_UID}_2026-12-12`).set({
      uid: ALICE_UID,
      dateBdt: "2026-12-12",
      isCheckedIn: true,
      totalMinutes: 10,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("attendance").doc(`${ALICE_UID}_2026-12-12`).delete());
  await assertSucceeds(
    aliceDb.collection("activity_logs").doc("log_revert_1").set({
      actorUid: ALICE_UID,
      prospectOwnerUid: ALICE_UID,
      prospectId: "p_revert_1",
      ancestorUids: [],
      type: "PLAN_SHOWN",
      dateBdt: "2026-12-12",
      minutes: 0,
      note: "প্ল্যান শো",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("activity_logs").doc("log_revert_1").delete());
  await assertSucceeds(aliceDb.collection("activity_logs").doc("log_revert_1").delete());

  await assertSucceeds(adminDb.collection("attendance").doc(`${ALICE_UID}_2026-12-12`).delete());
  await assertSucceeds(adminDb.collection("user_directory").doc(ALICE_UID).delete());
  await assertSucceeds(adminDb.collection("users").doc(ALICE_UID).delete());
});

test("UserProfile gender field and Gwen Gemini teacher-student collections enforce zero-trust rules", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = nowDate();

  // Valid gender values succeed; invalid gender rejected
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      name: "আরিফ রহমান",
      designation: "FA",
      gender: "MALE",
      email: "arif@example.com",
      leaderCode: "10011",
      isActive: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      uid: BOB_UID,
      name: "তানিয়া আক্তার",
      designation: "FA",
      gender: "INVALID_VAL",
      email: "tania@example.com",
      leaderCode: "10012",
      isActive: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin writes global Gwen system state and template; Alice can read, cannot write
  await assertSucceeds(
    adminDb.collection("gwen_system").doc("global_state").set({
      level: 2,
      ageMonths: 4,
      iqScore: 68.5,
      successRatePct: 71.0,
      totalTrackedUsers: 10,
      totalCollectedRecords: 120,
      usersOver1MonthCount: 4,
      lastRunDateBdt: "2026-12-17",
      lastRunId: "2026-12-17",
      dailyCallCount: 3,
      quotaDateBdt: "2026-12-17",
      detectedDailyLimit: 50,
      safeDailyTarget: 40,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_system").doc("global_state").get());
  await assertFails(
    aliceDb.collection("gwen_system").doc("global_state").set({
      level: 4,
      ageMonths: 20,
      iqScore: 99.0,
      successRatePct: 99.0,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.collection("gwen_templates").doc("tmpl_1").set({
      id: "tmpl_1",
      kind: "EASTER_EGG",
      minLevel: 1,
      maxLevel: 3,
      targetGender: "MALE",
      triggerType: "TAP_STAGE_2",
      title: "গোয়েন",
      body: "ভাইয়া, আজকের ফলো-আপ শেষ হলে একটা সারপ্রাইজ দেব!",
      easterStage: 2,
      createdDateBdt: "2026-12-17",
      isActive: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_templates").get());
  await assertFails(
    aliceDb.collection("gwen_templates").doc("tmpl_hack").set({
      id: "tmpl_hack",
      kind: "EASTER_EGG",
      minLevel: 1,
      maxLevel: 4,
      targetGender: "ALL",
      triggerType: "CUSTOM",
      title: "Hack",
      body: "Fake",
      createdDateBdt: "2026-12-17",
      isActive: true,
      updatedAt: now,
    })
  );

  // Alice updates only own analytics + GWEN self audit log; cannot access Bob or Admin collections
  await assertSucceeds(
    aliceDb.collection("gwen_user_analytics").doc(ALICE_UID).set({
      uid: ALICE_UID,
      userName: "আরিফ রহমান",
      gender: "MALE",
      seenEasterIds: ["tmpl_1"],
      easterTapDateBdt: "2026-12-17",
      easterTapCountToday: 1,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("gwen_user_analytics").doc(ALICE_UID).get());
  await assertSucceeds(adminDb.collection("gwen_user_analytics").get());

  await assertSucceeds(
    aliceDb.collection("gwen_audit_logs").doc("audit_alice_1").set({
      id: "audit_alice_1",
      dateBdt: "2026-12-17",
      timeBdt: "সকাল ১০:০০",
      what: "গোয়েন ফলো-আপ রিমাইন্ডার পাঠিয়েছে",
      why: "ফলো-আপ অসম্পূর্ণ ছিল",
      count: 1,
      actor: "GWEN",
      targetUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("gwen_audit_logs").doc("audit_spoof").set({
      id: "audit_spoof",
      dateBdt: "2026-12-17",
      timeBdt: "সকাল ১০:০০",
      what: "Spoof Gemini",
      why: "Hack",
      count: 1,
      actor: "GEMINI",
      targetUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("gwen_audit_logs").get());
  await assertSucceeds(adminDb.collection("gwen_audit_logs").get());

  // Admin-only collections: gwen_daily_runs, gwen_feedback, gwen_admin_chat
  await assertFails(aliceDb.collection("gwen_daily_runs").doc("2026-12-17").get());
  await assertSucceeds(
    adminDb.collection("gwen_daily_runs").doc("2026-12-17").set({
      runId: "2026-12-17",
      runDateBdt: "2026-12-17",
      executedAtBdt: "সকাল ১২:০৫",
      status: "COMPLETED",
      actorUid: ADMIN_UID,
      apiCallsUsed: 2,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("gwen_feedback").get());
  await assertSucceeds(
    adminDb.collection("gwen_feedback").doc("fb_1").set({
      id: "fb_1",
      targetUid: ALICE_UID,
      targetUserName: "আরিফ রহমান",
      verdict: "CORRECT",
      note: "সঠিক নির্দেশনা",
      dateBdt: "2026-12-17",
      adminUid: ADMIN_UID,
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("gwen_admin_chat").get());
  await assertSucceeds(
    adminDb.collection("gwen_admin_chat").doc("msg_1").set({
      id: "msg_1",
      sender: "ADMIN",
      text: "আজকের ফলাফল কী?",
      dateBdt: "2026-12-17",
      timeBdt: "রাত ১২:১০",
      createdAt: now,
    })
  );
});

test("Centralized G.W.E.N brain, dictionary, dialogues, rules, verification queue, and telemetry rules enforce zero-trust access", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: "admin@focus.bd",
      createdAt: nowDate(),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = nowDate();

  // gwen_brain/meta: signed-in read, admin write only
  await assertSucceeds(
    adminDb.collection("gwen_brain").doc("meta").set({
      brainVersion: 1,
      lastTrainedAt: now,
      lastTrainedAtBdt: "2026-12-20 12:00 AM BDT",
      lastTrainedByUid: ADMIN_UID,
      dailyApiLimit: 20,
      todayApiUsed: 2,
      autoBudget: 16,
      quotaDateBdt: "2026-12-20",
      iqScore: 0.23,
      totalPoints: 2.3,
      wordsLearnedCount: 5,
      sentencesLearnedCount: 3,
      selfApprovedCount: 1,
      selfRejectedCount: 0,
      sentNotificationsCount: 2,
      successfulNotificationsCount: 1,
      bufferSuccessCount: 0,
      dismissedMuteCount: 0,
      successRatePct: 50.0,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_brain").doc("meta").get());
  await assertFails(
    aliceDb.collection("gwen_brain").doc("meta").update({ iqScore: 99.0, updatedAt: now })
  );

  // gwen_dictionary: signed-in read, admin write only
  await assertSucceeds(
    adminDb.collection("gwen_dictionary").doc("word_1").set({
      id: "word_1",
      word: "ফলোআপ",
      role: "verb",
      mood: "Normal",
      usage: "সময়মতো ফলোআপ করা",
      isApproved: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_dictionary").get());
  await assertFails(aliceDb.collection("gwen_dictionary").doc("word_1").delete());

  // gwen_dialogues: signed-in read, admin write only
  await assertSucceeds(
    adminDb.collection("gwen_dialogues").doc("dlg_1").set({
      id: "dlg_1",
      text: "আজকের ফলোআপ লিস্ট দেখে নিন।",
      mood: "Normal",
      allowedSituations: ["HOME_IDLE"],
      reusable: true,
      kind: "TAP",
      status: "approved",
      createdBy: "ADMIN",
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_dialogues").get());
  await assertFails(
    aliceDb.collection("gwen_dialogues").doc("dlg_hack").set({
      id: "dlg_hack",
      text: "হ্যাক",
      mood: "Normal",
      status: "approved",
      updatedAt: now,
    })
  );

  // gwen_rules: signed-in read, admin write only
  await assertSucceeds(
    adminDb.collection("gwen_rules").doc("rule_1").set({
      id: "rule_1",
      title: "মিসড ফলোআপ রুল",
      pattern: "IF followUpDue > 0 THEN remind",
      isActive: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_rules").get());
  await assertFails(aliceDb.collection("gwen_rules").doc("rule_1").delete());

  // gwen_verification_queue: admin-only read and write
  await assertSucceeds(
    adminDb.collection("gwen_verification_queue").doc("vq_1").set({
      id: "vq_1",
      text: "নতুন খসড়া বাক্য",
      mood: "Happy",
      status: "pending",
      createdBy: "GEMINI",
      createdDateBdt: "2026-12-20",
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("gwen_verification_queue").get());
  await assertFails(aliceDb.collection("gwen_verification_queue").doc("vq_1").get());

  // gwen_user_telemetry: owner create/update/get own, admin read all, stranger denied
  await assertSucceeds(
    aliceDb.collection("gwen_user_telemetry").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userName: "আরিফ রহমান",
      designation: "FA",
      dateBdt: "2026-12-20",
      screenVisits: { home: 5 },
      screenDurationsSec: { home: 120 },
      followUpDoneCount: 3,
      followUpDueCount: 2,
      checkInCompletedCount: 1,
      checkInMissedCount: 0,
      statusCounts: { LEAD: 4, PLAN_SHOWN: 2 },
      notifOnTimeCount: 2,
      notifBufferCount: 1,
      notifIgnoredCount: 0,
      notifDismissedOrMutedCount: 0,
      gwenTapCount: 4,
      gwenMaxTapStreak: 2,
      gwenMoodShifts: 1,
      effectiveDialogueTypes: { TAP: 2 },
      errorCount: 0,
      recentErrors: [],
      gwenHelpScorePct: 80.0,
      gwenFrictionDetected: false,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("gwen_user_telemetry").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("gwen_user_telemetry").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("gwen_user_telemetry").get());
  await assertSucceeds(adminDb.collection("gwen_user_telemetry").get());

  // gwen_activity_logs: owner create own, admin read all, user cannot read/list/update
  await assertSucceeds(
    aliceDb.collection("gwen_activity_logs").doc("alog_1").set({
      id: "alog_1",
      userId: ALICE_UID,
      eventType: "SCREEN_VISIT",
      route: "home",
      durationSec: 45,
      reactionType: "ON_TIME",
      mood: "Normal",
      dialogueType: "TAP",
      summary: "হোম স্ক্রিন ভিজিট",
      dateBdt: "2026-12-20",
      timeBdt: "সকাল ১০:০০",
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("gwen_activity_logs").get());
  await assertFails(
    aliceDb.collection("gwen_activity_logs").doc("alog_spoof").set({
      id: "alog_spoof",
      userId: BOB_UID,
      eventType: "SCREEN_VISIT",
      dateBdt: "2026-12-20",
      createdAt: now,
    })
  );
  await assertSucceeds(adminDb.collection("gwen_activity_logs").get());
});


