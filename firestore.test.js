const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const PSO_UID = "pso_uid_001";
const DGGO_UID = "dggo_uid_002";
const SOGO1_UID = "sogo1_uid_003";
const SOGO2_UID = "sogo2_uid_004";
const SOGO7_UID = "sogo7_uid_005";
const PENDING_UID = "pending_uid_006";

const pastTs = () => new Date(Date.now() - 2000);
const futureTs = () => new Date(Date.now() + 60000);

function makeUser(uid, email, apptId, abbr, role, status) {
  return {
    userId: uid,
    fullName: `Officer ${abbr}`,
    email,
    appointmentId: apptId,
    appointmentAbbr: abbr,
    contactNumber: "0771234567",
    role,
    approvalStatus: status,
    themeMode: "SYSTEM",
    createdAt: pastTs(),
    updatedAt: pastTs(),
  };
}

function makeTask(taskId, assignedIds, createdBy = PSO_UID, version = 1) {
  return {
    taskId,
    kraId: "kra_1",
    title: "Test Task Title",
    description: "Official task description",
    assignedAppointmentIds: assignedIds,
    supportingOfficerIds: [],
    dateAssigned: "2026-12-27",
    originalTargetDate: "2027-01-31",
    activeTargetDate: "2027-01-31",
    priority: "HIGH",
    expectedOutput: "Report submitted",
    evidenceRequired: "",
    remarksInstructions: "",
    progressPercentage: 20,
    status: "IN_PROGRESS",
    ragStatus: "GREEN",
    archived: false,
    officerReportedComplete: false,
    version,
    createdBy,
    updatedBy: createdBy,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  };
}

async function seedBaseUsersAndTask() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(PSO_UID).set(makeUser(PSO_UID, "psotodggo@gmail.com", "PSO", "PSO", "SUPER_ADMIN", "APPROVED"));
    await db.collection("users").doc(DGGO_UID).set(makeUser(DGGO_UID, "dggo@slaf.lk", "DGGO", "DGGO", "SUPER_ADMIN", "APPROVED"));
    await db.collection("users").doc(SOGO1_UID).set(makeUser(SOGO1_UID, "sogo1@slaf.lk", "SOGO_1", "SOGO 1", "STAFF_OFFICER", "APPROVED"));
    await db.collection("users").doc(SOGO2_UID).set(makeUser(SOGO2_UID, "sogo2@slaf.lk", "SOGO_2", "SOGO 2", "STAFF_OFFICER", "APPROVED"));
    await db.collection("users").doc(SOGO7_UID).set(makeUser(SOGO7_UID, "sogo7@slaf.lk", "SOGO_7", "SOGO 7", "STAFF_OFFICER", "APPROVED"));
    await db.collection("users").doc(PENDING_UID).set(makeUser(PENDING_UID, "new@slaf.lk", "SOGO_3", "SOGO 3", "STAFF_OFFICER", "PENDING"));
    await db.collection("tasks").doc("TSK-15").set(makeTask("TSK-15", ["SOGO_1", "SOGO_2"]));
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied access to tasks, users, and audit logs", async () => {
  await seedBaseUsersAndTask();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("tasks").get());
  await assertFails(unauthDb.collection("tasks").doc("TSK-15").get());
  await assertFails(unauthDb.collection("users").doc(PSO_UID).get());
  await assertFails(unauthDb.collection("auditLogs").get());
});

test("Registration: public user can register as PENDING STAFF_OFFICER only, never SUPER_ADMIN", async () => {
  const newUid = "new_officer_99";
  const db = testEnv.authenticatedContext(newUid, { email: "officer@slaf.lk", email_verified: true }).firestore();

  // Attempting self-assigned SUPER_ADMIN must FAIL
  await assertFails(
    db.collection("users").doc(newUid).set(makeUser(newUid, "officer@slaf.lk", "SOGO_4", "SOGO 4", "SUPER_ADMIN", "APPROVED"))
  );

  // Valid PENDING STAFF_OFFICER registration succeeds
  await assertSucceeds(
    db.collection("users").doc(newUid).set(makeUser(newUid, "officer@slaf.lk", "SOGO_4", "SOGO 4", "STAFF_OFFICER", "PENDING"))
  );
});

test("Bootstrap PSO admin with verified email can self-create approved SUPER_ADMIN profile; unverified spoof fails", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", { email: "psotodggo@gmail.com", email_verified: false }).firestore();
  await assertFails(
    spoofDb.collection("users").doc("spoof_uid").set(makeUser("spoof_uid", "psotodggo@gmail.com", "PSO", "PSO", "SUPER_ADMIN", "APPROVED"))
  );

  const psoDb = testEnv.authenticatedContext(PSO_UID, { email: "psotodggo@gmail.com", email_verified: true }).firestore();
  await assertSucceeds(
    psoDb.collection("users").doc(PSO_UID).set(makeUser(PSO_UID, "psotodggo@gmail.com", "PSO", "PSO", "SUPER_ADMIN", "APPROVED"))
  );
});

test("Pending user cannot read tasks; cannot update own role or approvalStatus", async () => {
  await seedBaseUsersAndTask();
  const pendingDb = testEnv.authenticatedContext(PENDING_UID).firestore();
  await assertFails(pendingDb.collection("tasks").get());
  await assertFails(pendingDb.collection("users").doc(PENDING_UID).update({
    approvalStatus: "APPROVED",
    role: "SUPER_ADMIN",
    updatedAt: pastTs(),
  }));
  // Can update theme preference
  await assertSucceeds(pendingDb.collection("users").doc(PENDING_UID).update({
    themeMode: "DARK",
    updatedAt: pastTs(),
  }));
});

test("Shared task progress: assigned SOGO 1 and SOGO 2 can update progress; unassigned SOGO 7 is denied", async () => {
  await seedBaseUsersAndTask();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const sogo2Db = testEnv.authenticatedContext(SOGO2_UID).firestore();
  const sogo7Db = testEnv.authenticatedContext(SOGO7_UID).firestore();

  // SOGO 1 updates shared progress to 40%
  await assertSucceeds(sogo1Db.collection("tasks").doc("TSK-15").update({
    progressPercentage: 40,
    version: 2,
    updatedBy: SOGO1_UID,
    updatedAt: pastTs(),
  }));

  // SOGO 2 updates shared progress to 65%
  await assertSucceeds(sogo2Db.collection("tasks").doc("TSK-15").update({
    progressPercentage: 65,
    version: 3,
    updatedBy: SOGO2_UID,
    updatedAt: pastTs(),
  }));

  // Unassigned SOGO 7 is denied
  await assertFails(sogo7Db.collection("tasks").doc("TSK-15").update({
    progressPercentage: 90,
    version: 4,
    updatedBy: SOGO7_UID,
    updatedAt: pastTs(),
  }));

  // Officer reporting 100% CANNOT mark official status COMPLETED
  await assertFails(sogo1Db.collection("tasks").doc("TSK-15").update({
    progressPercentage: 100,
    status: "COMPLETED",
    officerReportedComplete: true,
    version: 4,
    updatedBy: SOGO1_UID,
    updatedAt: pastTs(),
  }));

  // Officer reporting 100% with officerReportedComplete=true and non-COMPLETED status succeeds
  await assertSucceeds(sogo1Db.collection("tasks").doc("TSK-15").update({
    progressPercentage: 100,
    status: "IN_PROGRESS",
    officerReportedComplete: true,
    version: 4,
    updatedBy: SOGO1_UID,
    updatedAt: pastTs(),
  }));
});

test("Equal Super Admin authority: both PSO and DGGO can create tasks, mark COMPLETED, and reopen", async () => {
  await seedBaseUsersAndTask();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();

  // PSO marks TSK-15 officially COMPLETED
  await assertSucceeds(psoDb.collection("tasks").doc("TSK-15").update({
    status: "COMPLETED",
    progressPercentage: 100,
    completionByUid: PSO_UID,
    completionByName: "Officer PSO",
    completionByAbbr: "PSO",
    completionRemarks: "Verified",
    completedAt: pastTs(),
    version: 2,
    updatedBy: PSO_UID,
    updatedAt: pastTs(),
  }));

  // DGGO reopens TSK-15
  await assertSucceeds(dggoDb.collection("tasks").doc("TSK-15").update({
    status: "IN_PROGRESS",
    progressPercentage: 80,
    version: 3,
    updatedBy: DGGO_UID,
    updatedAt: pastTs(),
  }));

  // Future timestamp must FAIL
  await assertFails(dggoDb.collection("tasks").doc("TSK-15").update({
    progressPercentage: 85,
    version: 4,
    updatedBy: DGGO_UID,
    updatedAt: futureTs(),
  }));
});

test("Shadow update & KRA-based task ID rejection", async () => {
  await seedBaseUsersAndTask();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();

  // Reject non-TSK task ID format
  await assertFails(psoDb.collection("tasks").doc("KRA-1-01").set(makeTask("KRA-1-01", ["SOGO_1"])));

  // Reject ghost field injection
  const withGhost = { ...makeTask("TSK-16", ["SOGO_1"]), isAdminVerified: true };
  await assertFails(psoDb.collection("tasks").doc("TSK-16").set(withGhost));

  // Reject @DocumentId "id" key in body
  const withId = { ...makeTask("TSK-17", ["SOGO_1"]), id: "TSK-17" };
  await assertFails(psoDb.collection("tasks").doc("TSK-17").set(withId));
});

test("Notifications: recipient-scoped read/list; actor cannot notify self; auditLogs immutable", async () => {
  await seedBaseUsersAndTask();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const sogo2Db = testEnv.authenticatedContext(SOGO2_UID).firestore();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();

  const notif = {
    recipientUid: SOGO2_UID,
    taskId: "TSK-15",
    taskTitle: "Test Task Title",
    actorUid: SOGO1_UID,
    actorName: "Officer SOGO 1",
    actorAppointment: "SOGO 1",
    activityType: "PROGRESS_UPDATE",
    previousProgress: 20,
    newProgress: 40,
    summary: "Updated to 40%",
    readFlag: false,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  };

  // Self-notification denied
  await assertFails(sogo1Db.collection("notifications").doc("n1").set({ ...notif, recipientUid: SOGO1_UID }));

  // Valid targeted notification succeeds
  await assertSucceeds(sogo1Db.collection("notifications").doc("n1").set(notif));

  // Recipient query matches rule
  await assertSucceeds(sogo2Db.collection("notifications").where("recipientUid", "==", SOGO2_UID).get());
  await assertFails(sogo1Db.collection("notifications").doc("n1").get());

  // Audit logs: SOGO 1 cannot read; PSO can read; nobody can update/delete
  await assertSucceeds(sogo1Db.collection("auditLogs").doc("log1").set({
    userId: SOGO1_UID,
    fullName: "Officer SOGO 1",
    email: "sogo1@slaf.lk",
    appointment: "SOGO 1",
    taskId: "TSK-15",
    actionType: "PROGRESS_UPDATE",
    previousValue: "20%",
    newValue: "40%",
    referenceInfo: "Shared progress",
    createdAt: pastTs(),
  }));
  await assertFails(sogo1Db.collection("auditLogs").get());
  await assertSucceeds(psoDb.collection("auditLogs").get());
  await assertFails(psoDb.collection("auditLogs").doc("log1").update({ newValue: "tampered" }));
  await assertFails(psoDb.collection("auditLogs").doc("log1").delete());
});

test("User deactivation blocks access, preserves history; reactivation restores; self-deactivation/delete blocked", async () => {
  await seedBaseUsersAndTask();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();

  // PSO cannot deactivate self or delete self
  await assertFails(psoDb.collection("users").doc(PSO_UID).update({
    approvalStatus: "INACTIVE",
    updatedAt: pastTs(),
  }));
  await assertFails(psoDb.collection("users").doc(PSO_UID).delete());

  // DGGO cannot delete primary bootstrap PSO account
  await assertFails(dggoDb.collection("users").doc(PSO_UID).delete());

  // PSO deactivates SOGO 1
  await assertSucceeds(psoDb.collection("users").doc(SOGO1_UID).update({
    approvalStatus: "INACTIVE",
    previousApprovalStatus: "APPROVED",
    removedFromActiveList: true,
    deactivationReason: "Transferred",
    deactivatedByUid: PSO_UID,
    deactivatedByName: "Officer PSO",
    deactivatedByAbbr: "PSO",
    deactivatedAt: pastTs(),
    updatedAt: pastTs(),
  }));

  // Deactivated SOGO 1 is blocked from reading tasks and updating tasks
  await assertFails(sogo1Db.collection("tasks").get());
  await assertFails(sogo1Db.collection("tasks").doc("TSK-15").update({
    progressPercentage: 80,
    version: 2,
    updatedBy: SOGO1_UID,
    updatedAt: pastTs(),
  }));

  // DGGO reactivates SOGO 1 back to APPROVED
  await assertSucceeds(dggoDb.collection("users").doc(SOGO1_UID).update({
    approvalStatus: "APPROVED",
    removedFromActiveList: false,
    reactivatedByUid: DGGO_UID,
    reactivatedByName: "Officer DGGO",
    reactivatedAt: pastTs(),
    updatedAt: pastTs(),
  }));

  // Reactivated SOGO 1 regains access
  await assertSucceeds(sogo1Db.collection("tasks").doc("TSK-15").get());

  // Deactivated/pending user with no records can be deleted by admin
  await assertSucceeds(psoDb.collection("users").doc(PENDING_UID).delete());
});

test("Messaging security: private inbox/sent, non-participating admin isolation, group/announcement RBAC, immutable messages", async () => {
  await seedBaseUsersAndTask();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const sogo2Db = testEnv.authenticatedContext(SOGO2_UID).firestore();
  const sogo7Db = testEnv.authenticatedContext(SOGO7_UID).firestore();

  // Private DIRECT conversation between SOGO 1 and SOGO 2
  const convId = "conv_private_1";
  const msgId = "msg_private_1";
  await assertSucceeds(sogo1Db.collection("conversations").doc(convId).set({
    subject: "Coordination Note",
    messageType: "DIRECT",
    participantUids: [SOGO1_UID, SOGO2_UID],
    appointmentIds: [],
    createdByUid: SOGO1_UID,
    createdByName: "Officer SOGO 1",
    createdByAppointment: "SOGO 1",
    lastMessagePreview: "Please confirm status",
    lastMessageAt: pastTs(),
    messageCount: 1,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));
  await assertSucceeds(sogo1Db.collection("messages").doc(msgId).set({
    conversationId: convId,
    senderUid: SOGO1_UID,
    senderName: "Officer SOGO 1",
    senderAppointment: "SOGO 1",
    recipientUids: [SOGO2_UID],
    targetAppointmentIds: [],
    subject: "Coordination Note",
    body: "Please confirm status",
    messageType: "DIRECT",
    attachmentIds: [],
    attachmentSummary: "",
    replyToMessageId: "",
    createdAt: pastTs(),
  }));
  await assertSucceeds(sogo1Db.collection("messageRecipients").doc(`${msgId}_${SOGO2_UID}`).set({
    messageId: msgId,
    conversationId: convId,
    recipientUid: SOGO2_UID,
    senderUid: SOGO1_UID,
    senderName: "Officer SOGO 1",
    senderAppointment: "SOGO 1",
    subject: "Coordination Note",
    messagePreview: "Please confirm status",
    messageType: "DIRECT",
    deliveryStatus: "DELIVERED",
    readFlag: false,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));

  // SOGO 2 can read & mark as read; SOGO 7 and non-participating PSO cannot read private message
  await assertSucceeds(sogo2Db.collection("messages").doc(msgId).get());
  await assertFails(sogo7Db.collection("messages").doc(msgId).get());
  await assertFails(psoDb.collection("messages").doc(msgId).get());
  await assertFails(psoDb.collection("conversations").doc(convId).get());
  await assertSucceeds(sogo2Db.collection("messageRecipients").doc(`${msgId}_${SOGO2_UID}`).update({
    readFlag: true,
    deliveryStatus: "READ",
    readAt: pastTs(),
    updatedAt: pastTs(),
  }));

  // Messages are immutable (cannot edit or delete)
  await assertFails(sogo1Db.collection("messages").doc(msgId).update({ body: "Tampered" }));
  await assertFails(sogo1Db.collection("messages").doc(msgId).delete());
  await assertFails(psoDb.collection("messages").doc(msgId).delete());

  // Ordinary officer CANNOT send an ANNOUNCEMENT
  await assertFails(sogo1Db.collection("conversations").doc("conv_ann_bad").set({
    subject: "Unauthorized Broadcast",
    messageType: "ANNOUNCEMENT",
    participantUids: [SOGO1_UID, SOGO2_UID],
    appointmentIds: [],
    createdByUid: SOGO1_UID,
    createdByName: "Officer SOGO 1",
    createdByAppointment: "SOGO 1",
    lastMessagePreview: "Bad",
    lastMessageAt: pastTs(),
    messageCount: 1,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));

  // DGGO sends GROUP message; PSO sends ANNOUNCEMENT
  await assertSucceeds(dggoDb.collection("conversations").doc("conv_grp_1").set({
    subject: "Weekly Brief",
    messageType: "GROUP",
    participantUids: [DGGO_UID, SOGO1_UID, SOGO2_UID],
    appointmentIds: ["SOGO_1", "SOGO_2"],
    createdByUid: DGGO_UID,
    createdByName: "Officer DGGO",
    createdByAppointment: "DGGO",
    lastMessagePreview: "Briefing at 0900",
    lastMessageAt: pastTs(),
    messageCount: 1,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));
  await assertSucceeds(psoDb.collection("conversations").doc("conv_ann_1").set({
    subject: "Official Notice",
    messageType: "ANNOUNCEMENT",
    participantUids: [PSO_UID, SOGO1_UID, SOGO2_UID, SOGO7_UID],
    appointmentIds: [],
    createdByUid: PSO_UID,
    createdByName: "Officer PSO",
    createdByAppointment: "PSO",
    lastMessagePreview: "Notice to all active users",
    lastMessageAt: pastTs(),
    messageCount: 1,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));
});

test("Push notification security: private device tokens, preferences mandatory lock, test requests, and unified notifications", async () => {
  await seedBaseUsersAndTask();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const sogo2Db = testEnv.authenticatedContext(SOGO2_UID).firestore();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const deviceDoc = {
    fcmToken: "fcm_sample_token_1234567890_abcdef",
    platform: "android",
    deviceName: "Pixel 8 Pro",
    isActive: true,
    notificationPermissionStatus: "GRANTED",
    createdAt: pastTs(),
    lastUpdatedAt: pastTs(),
  };

  // Owner can register and read own device token
  await assertSucceeds(sogo1Db.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").set(deviceDoc));
  await assertSucceeds(sogo1Db.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").get());

  // Unauthenticated, other officers, and even Super Admins CANNOT read private FCM tokens
  await assertFails(unauthDb.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").get());
  await assertFails(sogo2Db.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").get());
  await assertFails(psoDb.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").get());
  await assertFails(psoDb.collection("users").doc(SOGO1_UID).collection("devices").get());

  // Super Admin CAN revoke (set isActive: false only), cannot reactivate or modify token
  await assertFails(psoDb.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").update({
    fcmToken: "fcm_hijacked_token_1234567890",
    lastUpdatedAt: pastTs(),
  }));
  await assertSucceeds(psoDb.collection("users").doc(SOGO1_UID).collection("devices").doc("dev_1").update({
    isActive: false,
    lastUpdatedAt: pastTs(),
  }));

  // Notification preferences: ordinary user CANNOT disable mandatorySecurityEnabled
  const prefs = {
    pushEnabled: true,
    taskUpdatesEnabled: true,
    progressUpdatesEnabled: true,
    deadlineRemindersEnabled: true,
    messagesEnabled: true,
    announcementsEnabled: true,
    adminUpdatesEnabled: true,
    vibrationEnabled: true,
    soundPreference: "DEFAULT",
    hideLockScreenContent: false,
    reminderDays: [7, 3, 1, 0],
    mandatorySecurityEnabled: true,
    updatedAt: pastTs(),
  };
  await assertFails(
    sogo1Db.collection("users").doc(SOGO1_UID).collection("notificationSettings").doc("preferences").set({
      ...prefs,
      mandatorySecurityEnabled: false,
    })
  );
  await assertSucceeds(
    sogo1Db.collection("users").doc(SOGO1_UID).collection("notificationSettings").doc("preferences").set(prefs)
  );
  await assertFails(
    sogo2Db.collection("users").doc(SOGO1_UID).collection("notificationSettings").doc("preferences").get()
  );

  // Test notification requests: owner creates PENDING only, cannot spoof SENT or mutate
  await assertFails(sogo1Db.collection("testNotificationRequests").doc("req_bad").set({
    userId: SOGO1_UID,
    status: "SENT",
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));
  await assertSucceeds(sogo1Db.collection("testNotificationRequests").doc("req_ok").set({
    userId: SOGO1_UID,
    deviceId: "dev_1",
    status: "PENDING",
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));
  await assertFails(sogo2Db.collection("testNotificationRequests").doc("req_ok").get());
  await assertFails(sogo1Db.collection("testNotificationRequests").doc("req_ok").update({ status: "SENT" }));

  // Unified notification with extended optional fields & readAt update
  await assertSucceeds(psoDb.collection("notifications").doc("n_ext").set({
    recipientUid: SOGO1_UID,
    taskId: "TSK-15",
    taskTitle: "Test Task Title",
    actorUid: PSO_UID,
    actorName: "Officer PSO",
    actorAppointment: "PSO",
    activityType: "TASK_ASSIGNED",
    eventType: "TASK_ASSIGNED",
    channelId: "task_assignments",
    title: "New Task TSK-15",
    body: "You have been assigned a new task.",
    deepLink: "dggo://tasks/TSK-15",
    deliveryStatus: "PENDING",
    summary: "New task TSK-15 assigned",
    readFlag: false,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));
  await assertSucceeds(sogo1Db.collection("notifications").doc("n_ext").update({
    readFlag: true,
    readAt: pastTs(),
    updatedAt: pastTs(),
  }));
});

test("Rejected user re-application: creates new PENDING application and resets REJECTED -> PENDING without escalating role", async () => {
  await seedBaseUsersAndTask();
  const rejectedUid = "rejected_uid_100";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(rejectedUid).set({
      ...makeUser(rejectedUid, "applicant@slaf.lk", "SOGO_4", "SOGO 4", "STAFF_OFFICER", "REJECTED"),
      normalizedEmail: "applicant@slaf.lk",
      rejectionReason: "Incomplete appointment info",
    });
  });

  const applicantDb = testEnv.authenticatedContext(rejectedUid).firestore();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();

  // Rejected user cannot access tasks
  await assertFails(applicantDb.collection("tasks").get());

  // Rejected user CANNOT self-approve or escalate role
  await assertFails(applicantDb.collection("users").doc(rejectedUid).update({
    approvalStatus: "APPROVED",
    role: "SUPER_ADMIN",
    updatedAt: pastTs(),
  }));
  await assertFails(applicantDb.collection("users").doc(rejectedUid).update({
    approvalStatus: "PENDING",
    role: "DIRECTOR",
    updatedAt: pastTs(),
  }));

  // Rejected user submits corrected new registration application
  await assertSucceeds(applicantDb.collection("registrationApplications").doc("app_attempt_2").set({
    userId: rejectedUid,
    email: "applicant@slaf.lk",
    normalizedEmail: "applicant@slaf.lk",
    fullName: "Corrected Officer Name",
    appointmentId: "SOGO_5",
    appointmentAbbr: "SOGO 5",
    contactNumber: "0779998888",
    status: "PENDING",
    attemptNumber: 2,
    isResubmission: true,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  }));

  // Rejected user transitions own profile REJECTED -> PENDING STAFF_OFFICER
  await assertSucceeds(applicantDb.collection("users").doc(rejectedUid).update({
    fullName: "Corrected Officer Name",
    normalizedEmail: "applicant@slaf.lk",
    appointmentId: "SOGO_5",
    appointmentAbbr: "SOGO 5",
    contactNumber: "0779998888",
    approvalStatus: "PENDING",
    previousApprovalStatus: "REJECTED",
    rejectionReason: "",
    removedFromActiveList: false,
    role: "STAFF_OFFICER",
    updatedAt: pastTs(),
  }));

  // Still cannot read tasks while PENDING
  await assertFails(applicantDb.collection("tasks").get());

  // Ordinary officer cannot list registrationApplications
  await assertFails(sogo1Db.collection("registrationApplications").get());

  // Both PSO and DGGO can read and review application
  await assertSucceeds(psoDb.collection("registrationApplications").doc("app_attempt_2").get());
  await assertSucceeds(dggoDb.collection("registrationApplications").doc("app_attempt_2").update({
    status: "APPROVED",
    reviewedByUid: DGGO_UID,
    reviewedByName: "Officer DGGO",
    reviewedByAbbr: "DGGO",
    reviewedAt: pastTs(),
    updatedAt: pastTs(),
  }));
});

test("Permanent deletion requests require DELETE confirmation and SUPER_ADMIN; deletedAccountRecords admin-only", async () => {
  await seedBaseUsersAndTask();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();

  const baseReq = {
    targetUserId: SOGO7_UID,
    targetName: "Officer SOGO 7",
    targetEmail: "sogo7@slaf.lk",
    targetAppointmentId: "SOGO_7",
    targetAppointmentAbbr: "SOGO 7",
    confirmationText: "DELETE",
    requestedByUid: PSO_UID,
    requestedByName: "Officer PSO",
    requestedByAbbr: "PSO",
    hasHistoricalRecords: true,
    recordBreakdown: ["2 progress history entries"],
    status: "PENDING",
    authDeleted: false,
    personalDataRemoved: false,
    recordsAnonymized: false,
    createdAt: pastTs(),
    updatedAt: pastTs(),
  };

  // Staff officer denied
  await assertFails(sogo1Db.collection("userDeletionRequests").doc("del_1").set({ ...baseReq, requestedByUid: SOGO1_UID }));

  // Wrong confirmation text denied
  await assertFails(psoDb.collection("userDeletionRequests").doc("del_bad_txt").set({ ...baseReq, confirmationText: "delete" }));

  // Self-delete denied
  await assertFails(psoDb.collection("userDeletionRequests").doc("del_self").set({ ...baseReq, targetUserId: PSO_UID }));

  // Valid deletion request succeeds for PSO
  await assertSucceeds(psoDb.collection("userDeletionRequests").doc("del_ok").set(baseReq));

  // Bootstrap PSO email cannot be targeted even by DGGO
  await assertFails(dggoDb.collection("userDeletionRequests").doc("del_pso").set({
    ...baseReq,
    requestedByUid: DGGO_UID,
    targetUserId: PSO_UID,
    targetEmail: "psotodggo@gmail.com",
  }));

  // Deleted account audit records: SUPER_ADMIN only & immutable
  await assertSucceeds(dggoDb.collection("deletedAccountRecords").doc("rec_1").set({
    targetUserId: SOGO7_UID,
    displayName: "Officer SOGO 7",
    appointmentAbbr: "SOGO 7",
    previousRole: "STAFF_OFFICER",
    deletedByUid: DGGO_UID,
    deletedByName: "Officer DGGO",
    deletedByAbbr: "DGGO",
    deletionStatus: "PENDING_AUTH_DELETION",
    officialRecordsRetained: true,
    retainedSummary: "2 progress history entries preserved",
    erasedSummary: "Contact info & directory removed",
    createdAt: pastTs(),
  }));
  await assertFails(sogo1Db.collection("deletedAccountRecords").get());
  await assertSucceeds(psoDb.collection("deletedAccountRecords").get());
  await assertFails(dggoDb.collection("deletedAccountRecords").doc("rec_1").delete());
});

test("Equal DGGO & PSO Official Instructions: both DGGO and PSO allowed, Directors/Staff Officers DENIED, unrelated users denied, acknowledge & response allowed", async () => {
  await seedBaseUsersAndTask();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();
  const psoDb = testEnv.authenticatedContext(PSO_UID, { email: "psotodggo@gmail.com", email_verified: true }).firestore();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const sogo2Db = testEnv.authenticatedContext(SOGO2_UID).firestore();
  const sogo7Db = testEnv.authenticatedContext(SOGO7_UID).firestore();

  const instructionDoc = {
    taskId: "TSK-15",
    taskTitle: "Test Task Title",
    kraCode: "KRA 1",
    senderUserId: DGGO_UID,
    senderName: "Officer DGGO",
    senderAppointment: "DGGO",
    recipientUserIds: [SOGO1_UID, SOGO2_UID],
    recipientAppointments: ["SOGO 1", "SOGO 2"],
    subject: "Immediate Directive",
    instructionBody: "Submit revised draft before Friday 1200 hrs.",
    attachmentSummary: "directive_note.pdf",
    status: "ISSUED",
    createdAt: pastTs(),
    updatedAt: pastTs(),
  };

  // PSO CANNOT spoof senderAppointment == "DGGO"
  await assertFails(psoDb.collection("taskOfficialInstructions").doc("inst_pso_spoof").set({
    ...instructionDoc,
    senderUserId: PSO_UID,
    senderAppointment: "DGGO",
  }));

  // Staff Officer denied
  await assertFails(sogo1Db.collection("taskOfficialInstructions").doc("inst_sogo_bad").set({
    ...instructionDoc,
    senderUserId: SOGO1_UID,
  }));

  // BOTH DGGO and PSO can create official instructions
  await assertSucceeds(dggoDb.collection("taskOfficialInstructions").doc("inst_1").set(instructionDoc));
  await assertSucceeds(psoDb.collection("taskOfficialInstructions").doc("inst_pso_ok").set({
    ...instructionDoc,
    senderUserId: PSO_UID,
    senderName: "Officer PSO",
    senderAppointment: "PSO",
    subject: "PSO Coordination Directive",
  }));

  // DGGO creates per-recipient status records
  await assertSucceeds(
    dggoDb.collection("taskOfficialInstructions").doc("inst_1").collection("recipientStatuses").doc(SOGO1_UID).set({
      instructionId: "inst_1",
      taskId: "TSK-15",
      senderUserId: DGGO_UID,
      recipientUserId: SOGO1_UID,
      recipientName: "Officer SOGO 1",
      recipientAppointment: "SOGO 1",
      isRead: false,
      isAcknowledged: false,
      updatedAt: pastTs(),
    })
  );

  // Assigned recipient SOGO 1 and equal command PSO can read; unrelated SOGO 7 CANNOT read
  await assertSucceeds(sogo1Db.collection("taskOfficialInstructions").doc("inst_1").get());
  await assertSucceeds(sogo1Db.collection("taskOfficialInstructions").where("recipientUserIds", "array-contains", SOGO1_UID).get());
  await assertSucceeds(psoDb.collection("taskOfficialInstructions").doc("inst_1").get());
  await assertFails(sogo7Db.collection("taskOfficialInstructions").doc("inst_1").get());

  // Original instruction is immutable (even DGGO/PSO cannot alter or delete after sending)
  await assertFails(sogo1Db.collection("taskOfficialInstructions").doc("inst_1").update({ subject: "Edited" }));
  await assertFails(dggoDb.collection("taskOfficialInstructions").doc("inst_1").update({ subject: "Edited" }));
  await assertFails(psoDb.collection("taskOfficialInstructions").doc("inst_1").delete());

  // SOGO 1 can mark own status as read & acknowledged; SOGO 2 cannot modify SOGO 1's status
  await assertFails(
    sogo2Db.collection("taskOfficialInstructions").doc("inst_1").collection("recipientStatuses").doc(SOGO1_UID).update({
      isRead: true,
      isAcknowledged: true,
      updatedAt: pastTs(),
    })
  );
  await assertSucceeds(
    sogo1Db.collection("taskOfficialInstructions").doc("inst_1").collection("recipientStatuses").doc(SOGO1_UID).update({
      isRead: true,
      readAt: pastTs(),
      isAcknowledged: true,
      acknowledgedAt: pastTs(),
      updatedAt: pastTs(),
    })
  );

  // Assigned recipient SOGO 1 can submit linked response; unrelated SOGO 7 cannot
  await assertFails(
    sogo7Db.collection("taskOfficialInstructions").doc("inst_1").collection("responses").doc("resp_bad").set({
      instructionId: "inst_1",
      taskId: "TSK-15",
      senderUserId: SOGO7_UID,
      senderName: "Officer SOGO 7",
      senderAppointment: "SOGO 7",
      body: "Unauthorized reply",
      recipientUserIds: [DGGO_UID, PSO_UID, SOGO1_UID, SOGO2_UID],
      createdAt: pastTs(),
    })
  );
  await assertSucceeds(
    sogo1Db.collection("taskOfficialInstructions").doc("inst_1").collection("responses").doc("resp_ok").set({
      instructionId: "inst_1",
      taskId: "TSK-15",
      senderUserId: SOGO1_UID,
      senderName: "Officer SOGO 1",
      senderAppointment: "SOGO 1",
      body: "Noted and actioned. Revised draft ready for review.",
      recipientUserIds: [DGGO_UID, PSO_UID, SOGO1_UID, SOGO2_UID],
      createdAt: pastTs(),
    })
  );
  await assertSucceeds(dggoDb.collection("taskOfficialInstructions").doc("inst_1").collection("responses").doc("resp_ok").get());
  await assertSucceeds(psoDb.collection("taskOfficialInstructions").doc("inst_1").collection("responses").doc("resp_ok").get());
  await assertFails(sogo1Db.collection("taskOfficialInstructions").doc("inst_1").collection("responses").doc("resp_ok").delete());
});

test("WhatsApp-style message deletion & leave group: Delete for Me owner-only, Delete for Everyone sender-only (no admin override), Leave Group self-only", async () => {
  await seedBaseUsersAndTask();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const sogo2Db = testEnv.authenticatedContext(SOGO2_UID).firestore();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();

  const convId = "conv_del_grp";
  const msgId = "msg_del_1";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("conversations").doc(convId).set({
      subject: "Ops Coordination",
      messageType: "GROUP",
      participantUids: [SOGO1_UID, SOGO2_UID, DGGO_UID],
      appointmentIds: ["SOGO_1", "SOGO_2", "DGGO"],
      createdByUid: DGGO_UID,
      createdByName: "Officer DGGO",
      createdByAppointment: "DGGO",
      lastMessagePreview: "Sensitive info",
      lastMessageAt: pastTs(),
      messageCount: 1,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    });
    await db.collection("messages").doc(msgId).set({
      conversationId: convId,
      senderUid: SOGO1_UID,
      senderName: "Officer SOGO 1",
      senderAppointment: "SOGO 1",
      recipientUids: [SOGO2_UID, DGGO_UID],
      targetAppointmentIds: ["SOGO_2", "DGGO"],
      subject: "Ops Coordination",
      body: "Original confidential message",
      messageType: "GROUP",
      attachmentIds: ["att_1"],
      attachmentSummary: "draft.pdf",
      replyToMessageId: "",
      deletedForEveryone: false,
      createdAt: pastTs(),
    });
    await db.collection("messageRecipients").doc(`${msgId}_${SOGO2_UID}`).set({
      messageId: msgId,
      conversationId: convId,
      recipientUid: SOGO2_UID,
      senderUid: SOGO1_UID,
      senderName: "Officer SOGO 1",
      senderAppointment: "SOGO 1",
      subject: "Ops Coordination",
      messagePreview: "Original confidential message",
      messageType: "GROUP",
      deliveryStatus: "DELIVERED",
      readFlag: false,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    });
    await db.collection("messageAttachments").doc("att_1").set({
      messageId: msgId,
      conversationId: convId,
      fileName: "draft.pdf",
      mimeType: "application/pdf",
      sizeBytes: 1200,
      uploadedByUid: SOGO1_UID,
      allowedUids: [SOGO1_UID, SOGO2_UID, DGGO_UID],
      storageNote: "Metadata",
      revoked: false,
      createdAt: pastTs(),
    });
  });

  // Delete for Me is strictly owner-only
  await assertSucceeds(sogo2Db.collection("messageUserStates").doc(SOGO2_UID).collection("messages").doc(msgId).set({
    isDeletedForMe: true,
    deletedAt: pastTs(),
  }));
  await assertFails(sogo1Db.collection("messageUserStates").doc(SOGO2_UID).collection("messages").doc(msgId).get());
  await assertFails(psoDb.collection("messageUserStates").doc(SOGO2_UID).collection("messages").doc(msgId).get());

  // Delete entire conversation for me is strictly owner-only
  await assertSucceeds(sogo2Db.collection("messageUserStates").doc(SOGO2_UID).collection("conversations").doc(convId).set({
    isHidden: true,
    hiddenAt: pastTs(),
    clearedBeforeAt: pastTs(),
  }));
  await assertFails(dggoDb.collection("messageUserStates").doc(SOGO2_UID).collection("conversations").doc(convId).get());

  // Delete for Everyone: recipient SOGO 2, group admin DGGO, and SUPER_ADMIN PSO MUST ALL BE DENIED!
  const deletePayload = {
    body: "This message was deleted.",
    attachmentIds: [],
    attachmentSummary: "",
    deletedForEveryone: true,
    deletedAt: pastTs(),
    deletionActorId: SOGO1_UID,
  };
  await assertFails(sogo2Db.collection("messages").doc(msgId).update({ ...deletePayload, deletionActorId: SOGO2_UID }));
  await assertFails(dggoDb.collection("messages").doc(msgId).update({ ...deletePayload, deletionActorId: DGGO_UID }));
  await assertFails(psoDb.collection("messages").doc(msgId).update({ ...deletePayload, deletionActorId: PSO_UID }));

  // Sender cannot inject arbitrary text on Delete for Everyone
  await assertFails(sogo1Db.collection("messages").doc(msgId).update({ ...deletePayload, body: "Edited text!" }));

  // Original sender SOGO 1 CAN delete for everyone and scrub preview + revoke attachment
  await assertSucceeds(sogo1Db.collection("messages").doc(msgId).update(deletePayload));
  await assertSucceeds(sogo1Db.collection("messageRecipients").doc(`${msgId}_${SOGO2_UID}`).update({
    messagePreview: "This message was deleted.",
    updatedAt: pastTs(),
  }));
  await assertSucceeds(sogo1Db.collection("messageAttachments").doc("att_1").update({
    revoked: true,
    revokedAt: pastTs(),
    allowedUids: [],
  }));

  // Once deleted for everyone, sender cannot modify it again
  await assertFails(sogo1Db.collection("messages").doc(msgId).update(deletePayload));

  // Leave Group: SOGO 2 can remove ONLY self, NOT remove another user
  await assertFails(sogo2Db.collection("conversations").doc(convId).update({
    participantUids: [SOGO2_UID, DGGO_UID],
    updatedAt: pastTs(),
  }));
  await assertSucceeds(sogo2Db.collection("conversations").doc(convId).update({
    participantUids: [SOGO1_UID, DGGO_UID],
    updatedAt: pastTs(),
  }));
});

test("User-controlled message & conversation deletion acceptance suite (all 15 scenarios across Director, Staff Officer, Rec Co DofGO, DGGO & PSO)", async () => {
  await seedBaseUsersAndTask();
  const DIR_UID = "dir_uid_008";
  const RECCO_UID = "recco_uid_009";
  const directConv = "conv_dir_so";
  const dirMsg1 = "msg_dir_1";
  const dirMsg2 = "msg_dir_2";
  const grpConv = "conv_all_grp";
  const grpSenderMsg = "msg_grp_recco";
  const grpPsoMsg = "msg_grp_pso";
  const grpDggoMsg = "msg_grp_dggo";
  const deletedText = "This message was deleted.";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(DIR_UID).set(makeUser(DIR_UID, "dirpp@slaf.lk", "DGO_PP", "DGO P&P", "DIRECTOR", "APPROVED"));
    await db.collection("users").doc(RECCO_UID).set(makeUser(RECCO_UID, "recco@slaf.lk", "REC_CO", "Rec Co DofGO", "STAFF_OFFICER", "APPROVED"));

    // Direct conversation: Director <-> Staff Officer (SOGO 1)
    await db.collection("conversations").doc(directConv).set({
      subject: "Directorate Coordination",
      messageType: "DIRECT",
      participantUids: [DIR_UID, SOGO1_UID],
      appointmentIds: ["DGO_PP", "SOGO_1"],
      createdByUid: DIR_UID,
      createdByName: "Officer DGO P&P",
      createdByAppointment: "DGO P&P",
      lastMessagePreview: "Confirm draft",
      lastMessageAt: pastTs(),
      messageCount: 2,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    });
    for (const [mId, body] of [[dirMsg1, "First direct message"], [dirMsg2, "Second direct message"]]) {
      await db.collection("messages").doc(mId).set({
        conversationId: directConv,
        senderUid: DIR_UID,
        senderName: "Officer DGO P&P",
        senderAppointment: "DGO P&P",
        recipientUids: [SOGO1_UID],
        targetAppointmentIds: ["SOGO_1"],
        subject: "Directorate Coordination",
        body,
        messageType: "DIRECT",
        attachmentIds: [],
        attachmentSummary: "",
        replyToMessageId: "",
        deletedForEveryone: false,
        createdAt: pastTs(),
      });
      await db.collection("messageRecipients").doc(`${mId}_${SOGO1_UID}`).set({
        messageId: mId,
        conversationId: directConv,
        recipientUid: SOGO1_UID,
        senderUid: DIR_UID,
        senderName: "Officer DGO P&P",
        senderAppointment: "DGO P&P",
        subject: "Directorate Coordination",
        messagePreview: body,
        messageType: "DIRECT",
        deliveryStatus: "DELIVERED",
        readFlag: false,
        createdAt: pastTs(),
        updatedAt: pastTs(),
      });
    }

    // Group conversation: DGGO, PSO, Director, SOGO 1, Rec Co DofGO
    await db.collection("conversations").doc(grpConv).set({
      subject: "Joint Command Group",
      messageType: "GROUP",
      participantUids: [DGGO_UID, PSO_UID, DIR_UID, SOGO1_UID, RECCO_UID],
      appointmentIds: ["DGGO", "PSO", "DGO_PP", "SOGO_1", "REC_CO"],
      createdByUid: DGGO_UID,
      createdByName: "Officer DGGO",
      createdByAppointment: "DGGO",
      lastMessagePreview: "Update ready",
      lastMessageAt: pastTs(),
      messageCount: 3,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    });
    for (const [mId, sender, appt, recips, body] of [
      [grpSenderMsg, RECCO_UID, "Rec Co DofGO", [DGGO_UID, PSO_UID, DIR_UID, SOGO1_UID], "Recruitment brief"],
      [grpPsoMsg, PSO_UID, "PSO", [DGGO_UID, DIR_UID, SOGO1_UID, RECCO_UID], "PSO schedule update"],
      [grpDggoMsg, DGGO_UID, "DGGO", [PSO_UID, DIR_UID, SOGO1_UID, RECCO_UID], "DGGO note"],
    ]) {
      await db.collection("messages").doc(mId).set({
        conversationId: grpConv,
        senderUid: sender,
        senderName: `Officer ${appt}`,
        senderAppointment: appt,
        recipientUids: recips,
        targetAppointmentIds: [],
        subject: "Joint Command Group",
        body,
        messageType: "GROUP",
        attachmentIds: [],
        attachmentSummary: "",
        replyToMessageId: "",
        deletedForEveryone: false,
        createdAt: pastTs(),
      });
      for (const r of recips) {
        await db.collection("messageRecipients").doc(`${mId}_${r}`).set({
          messageId: mId,
          conversationId: grpConv,
          recipientUid: r,
          senderUid: sender,
          senderName: `Officer ${appt}`,
          senderAppointment: appt,
          subject: "Joint Command Group",
          messagePreview: body,
          messageType: "GROUP",
          deliveryStatus: "DELIVERED",
          readFlag: false,
          createdAt: pastTs(),
          updatedAt: pastTs(),
        });
      }
    }
  });

  const dirDb = testEnv.authenticatedContext(DIR_UID).firestore();
  const sogo1Db = testEnv.authenticatedContext(SOGO1_UID).firestore();
  const reccoDb = testEnv.authenticatedContext(RECCO_UID).firestore();
  const psoDb = testEnv.authenticatedContext(PSO_UID).firestore();
  const dggoDb = testEnv.authenticatedContext(DGGO_UID).firestore();

  // Scenarios 1-2: Director deletes own direct msg FOR ME -> recipient still reads original
  await assertSucceeds(dirDb.collection("messageUserStates").doc(DIR_UID).collection("messages").doc(dirMsg1).set({
    isDeletedForMe: true,
    deletedAt: pastTs(),
  }));
  const sogoRead1 = await assertSucceeds(sogo1Db.collection("messages").doc(dirMsg1).get());
  if (sogoRead1.data().body !== "First direct message") throw new Error("Recipient lost message after sender Delete for Me");

  // Scenarios 3-4: Director deletes own direct msg FOR EVERYONE -> both read deleted placeholder
  await assertSucceeds(dirDb.collection("messages").doc(dirMsg2).update({
    body: deletedText,
    attachmentIds: [],
    attachmentSummary: "",
    deletedForEveryone: true,
    deletedAt: pastTs(),
    deletionActorId: DIR_UID,
  }));
  await assertSucceeds(dirDb.collection("messageRecipients").doc(`${dirMsg2}_${SOGO1_UID}`).update({
    messagePreview: deletedText,
    updatedAt: pastTs(),
  }));
  const sogoRead2 = await assertSucceeds(sogo1Db.collection("messages").doc(dirMsg2).get());
  if (sogoRead2.data().body !== deletedText) throw new Error("Delete for Everyone did not sync placeholder");

  // Scenarios 5-6: Staff Officer deletes entire direct conversation FOR ME -> Director unaffected
  await assertSucceeds(sogo1Db.collection("messageUserStates").doc(SOGO1_UID).collection("conversations").doc(directConv).set({
    isHidden: true,
    hiddenAt: pastTs(),
    clearedBeforeAt: pastTs(),
  }));
  await assertSucceeds(dirDb.collection("conversations").doc(directConv).get());
  await assertFails(dirDb.collection("messageUserStates").doc(SOGO1_UID).collection("conversations").doc(directConv).get());

  // Scenarios 7-8: Rec Co DofGO deletes group msg FOR ME -> other group members still read original
  await assertSucceeds(reccoDb.collection("messageUserStates").doc(RECCO_UID).collection("messages").doc(grpPsoMsg).set({
    isDeletedForMe: true,
    deletedAt: pastTs(),
  }));
  const dirReadGrp = await assertSucceeds(dirDb.collection("messages").doc(grpPsoMsg).get());
  if (dirReadGrp.data().body !== "PSO schedule update") throw new Error("Other group member affected by Delete for Me");

  // Scenarios 9-10: Original group sender (Rec Co DofGO) deletes own group msg FOR EVERYONE -> all participants see placeholder
  await assertSucceeds(reccoDb.collection("messages").doc(grpSenderMsg).update({
    body: deletedText,
    attachmentIds: [],
    attachmentSummary: "",
    deletedForEveryone: true,
    deletedAt: pastTs(),
    deletionActorId: RECCO_UID,
  }));
  for (const viewerDb of [dirDb, sogo1Db, psoDb, dggoDb]) {
    const snap = await assertSucceeds(viewerDb.collection("messages").doc(grpSenderMsg).get());
    if (snap.data().body !== deletedText) throw new Error("Group Delete for Everyone did not sync to all participants");
  }

  // Scenarios 11-12: Group participant CLEARS conversation (isHidden: false) and DELETES conversation (isHidden: true) -> group & members unaffected
  await assertSucceeds(dirDb.collection("messageUserStates").doc(DIR_UID).collection("conversations").doc(grpConv).set({
    isHidden: false,
    hiddenAt: pastTs(),
    clearedBeforeAt: pastTs(),
  }));
  await assertSucceeds(sogo1Db.collection("messageUserStates").doc(SOGO1_UID).collection("conversations").doc(grpConv).set({
    isHidden: true,
    hiddenAt: pastTs(),
    clearedBeforeAt: pastTs(),
  }));
  const grpAfter = await assertSucceeds(reccoDb.collection("conversations").doc(grpConv).get());
  if (grpAfter.data().participantUids.length !== 5) throw new Error("Personal clear/delete altered group membership");

  // Scenarios 13-14: DGGO and PSO independently perform personal deletion actions (no admin approval)
  await assertSucceeds(dggoDb.collection("messageUserStates").doc(DGGO_UID).collection("messages").doc(grpPsoMsg).set({
    isDeletedForMe: true,
    deletedAt: pastTs(),
  }));
  await assertSucceeds(dggoDb.collection("messageUserStates").doc(DGGO_UID).collection("conversations").doc(grpConv).set({
    isHidden: false,
    hiddenAt: pastTs(),
    clearedBeforeAt: pastTs(),
  }));
  await assertSucceeds(dggoDb.collection("messages").doc(grpDggoMsg).update({
    body: deletedText,
    attachmentIds: [],
    attachmentSummary: "",
    deletedForEveryone: true,
    deletedAt: pastTs(),
    deletionActorId: DGGO_UID,
  }));
  await assertSucceeds(psoDb.collection("messageUserStates").doc(PSO_UID).collection("conversations").doc(grpConv).set({
    isHidden: true,
    hiddenAt: pastTs(),
    clearedBeforeAt: pastTs(),
  }));
  await assertSucceeds(psoDb.collection("messages").doc(grpPsoMsg).update({
    body: deletedText,
    attachmentIds: [],
    attachmentSummary: "",
    deletedForEveryone: true,
    deletedAt: pastTs(),
    deletionActorId: PSO_UID,
  }));

  // Scenario 15: Unauthorized Delete for Everyone by recipient, Director, Staff Officer, DGGO or PSO on someone else's msg is REJECTED
  const badPayload = (uid) => ({
    body: deletedText,
    attachmentIds: [],
    attachmentSummary: "",
    deletedForEveryone: true,
    deletedAt: pastTs(),
    deletionActorId: uid,
  });
  await assertFails(sogo1Db.collection("messages").doc(dirMsg1).update(badPayload(SOGO1_UID)));
  await assertFails(reccoDb.collection("messages").doc(dirMsg1).update(badPayload(RECCO_UID)));
  await assertFails(dggoDb.collection("messages").doc(dirMsg1).update(badPayload(DGGO_UID)));
  await assertFails(psoDb.collection("messages").doc(dirMsg1).update(badPayload(PSO_UID)));
});
