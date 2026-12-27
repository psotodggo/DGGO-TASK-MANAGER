/**
 * DGGO Task Manager — System-Wide Real-Time Push Notification Backend
 *
 * Targets the named Firestore Enterprise database configured in firebase_applet_config.xml:
 *   ai-studio-android-dggotask-ede6dedc-d6af-4311-9549-cb9a9023be08
 *
 * Covers:
 *   A. Task Management (created, assigned, edited, priority, status, ON_HOLD/BLOCKED, complete, reopen, archive)
 *   B. Progress Updates (shared authoritative fan-out via progressHistory)
 *   C. Feedback (task ID + safe preview)
 *   D. Deadline Extensions (requested, approved, rejected, clarification requested, target date changed)
 *   E. Internal Messaging (direct, group, appointment, all-user announcements — strictly privacy-scoped)
 *   F. User Management (approved, rejected, appointment changed, deactivated + token revocation, reactivated)
 *   G. System & Administrative (document uploads, import batches, KRA/appointment updates)
 *   H. Scheduled Daily Deadline Reminders (7d, 3d, 1d, due date, overdue — idempotent)
 *   I. Backend Test Push Requests (testNotificationRequests/{reqId})
 */

const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const logger = require("firebase-functions/logger");

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-dggotask-ede6dedc-d6af-4311-9549-cb9a9023be08";

const db = getFirestore(DATABASE_ID);
const adminAuth = getAuth();
const messaging = getMessaging();

const BOOTSTRAP_PSO_EMAIL = "psotodggo@gmail.com";

const CHANNELS = {
  GENERAL: "general_updates",
  DIRECT_MESSAGES: "direct_messages",
  GROUP_MESSAGES: "group_messages",
  ANNOUNCEMENTS: "official_announcements",
  DGGO_INSTRUCTIONS: "dggo_task_instructions",
  PSO_INSTRUCTIONS: "pso_task_instructions",
  TASKS: "task_assignments",
  PROGRESS: "task_progress",
  DEADLINES: "deadline_alerts",
  FEEDBACK: "feedback_responses",
  ADMIN: "administrative_updates",
  SECURITY: "security_notifications",
  // Legacy alias
  MESSAGES: "direct_messages",
};

const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
  "messaging/invalid-argument",
]);

function isActiveApprovedUser(u) {
  return u && u.approvalStatus === "APPROVED" && u.removedFromActiveList !== true;
}

// Equal DGGO & PSO command authority for Official Task Instructions
function isVerifiedDggoOrPso(u) {
  if (!isActiveApprovedUser(u)) return false;
  const email = String(u.email || "").toLowerCase();
  if (email === BOOTSTRAP_PSO_EMAIL) return true;
  return (
    u.role === "SUPER_ADMIN" &&
    (u.appointmentId === "DGGO" || u.appointmentId === "PSO")
  );
}

async function getActiveDggoAndPsoUids() {
  const snap = await db.collection("users").where("role", "==", "SUPER_ADMIN").get();
  return snap.docs
    .filter((d) => isVerifiedDggoOrPso(d.data()))
    .map((d) => d.id);
}

function prefKeyForChannel(channelId) {
  switch (channelId) {
    case CHANNELS.TASKS:
      return "taskUpdatesEnabled";
    case CHANNELS.PROGRESS:
    case CHANNELS.FEEDBACK:
      return "progressUpdatesEnabled";
    case CHANNELS.DEADLINES:
      return "deadlineRemindersEnabled";
    case CHANNELS.DIRECT_MESSAGES:
    case CHANNELS.GROUP_MESSAGES:
      return "messagesEnabled";
    case CHANNELS.ANNOUNCEMENTS:
    case CHANNELS.DGGO_INSTRUCTIONS:
    case CHANNELS.PSO_INSTRUCTIONS:
      return "announcementsEnabled";
    case CHANNELS.ADMIN:
      return "adminUpdatesEnabled";
    case CHANNELS.SECURITY:
      return "mandatorySecurityEnabled";
    default:
      return "pushEnabled";
  }
}

async function resolveTaskRecipients(task, excludeUid) {
  const snap = await db.collection("users").get();
  const assignedAppts = new Set(task.assignedAppointmentIds || []);
  const supportingUids = new Set(task.supportingOfficerIds || []);
  const recipients = [];
  const seen = new Set();

  for (const doc of snap.docs) {
    const u = doc.data();
    const uid = u.userId || doc.id;
    if (!uid || uid === excludeUid || seen.has(uid)) continue;
    if (!isActiveApprovedUser(u)) continue;
    const isAdmin = u.role === "SUPER_ADMIN";
    if (isAdmin || assignedAppts.has(u.appointmentId) || supportingUids.has(uid)) {
      seen.add(uid);
      recipients.push({ uid, user: u });
    }
  }
  return recipients;
}

async function resolveActiveAdmins(excludeUid) {
  const snap = await db.collection("users").where("role", "==", "SUPER_ADMIN").get();
  const out = [];
  const seen = new Set();
  for (const doc of snap.docs) {
    const u = doc.data();
    const uid = u.userId || doc.id;
    if (!uid || uid === excludeUid || seen.has(uid)) continue;
    if (!isActiveApprovedUser(u)) continue;
    seen.add(uid);
    out.push({ uid, user: u });
  }
  return out;
}

async function getUserPrefs(uid) {
  const doc = await db
    .collection("users")
    .doc(uid)
    .collection("notificationSettings")
    .doc("preferences")
    .get();
  return doc.exists
    ? doc.data()
    : {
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
        reminderDays: [7, 3, 1, 0, -1],
        mandatorySecurityEnabled: true,
      };
}

async function disableAllUserDevices(uid) {
  const snap = await db
    .collection("users")
    .doc(uid)
    .collection("devices")
    .where("isActive", "==", true)
    .get();
  if (snap.empty) return 0;
  const batch = db.batch();
  for (const doc of snap.docs) {
    batch.update(doc.ref, {
      isActive: false,
      lastUpdatedAt: FieldValue.serverTimestamp(),
    });
  }
  await batch.commit();
  return snap.size;
}

/**
 * Core secure dispatcher:
 * - Writes ONE deduplicated central notification doc per (recipient, idempotencyKey)
 * - Checks user active status + per-category preference (mandatory security always allowed)
 * - Sends multicast FCM message with Android notification + data payload for foreground/background/closed delivery
 * - Cleans up expired/invalid tokens automatically
 */
async function dispatchToRecipients({
  recipientUids,
  actorUid = "system",
  actorName = "DGGO System",
  actorAppointment = "SYSTEM",
  taskId = "",
  taskTitle = "",
  relatedMessageId = "",
  conversationId = "",
  relatedDocumentId = "",
  eventType,
  channelId,
  title,
  body,
  deepLink,
  idempotencyBase,
  writeHistory = true,
  allowInactiveTarget = false,
  previousProgress = null,
  newProgress = null,
}) {
  const uniqueUids = [...new Set((recipientUids || []).filter((id) => id && id !== actorUid))];
  if (uniqueUids.length === 0) return { sentCount: 0, failedCount: 0 };

  const isMandatorySecurity = channelId === CHANNELS.SECURITY;
  let sentCount = 0;
  let failedCount = 0;

  for (const uid of uniqueUids) {
    const userDoc = await db.collection("users").doc(uid).get();
    if (!userDoc.exists) continue;
    const userData = userDoc.data();
    if (!allowInactiveTarget && !isActiveApprovedUser(userData)) {
      continue; // Never notify pending or deactivated accounts
    }

    const idempotencyKey = `${idempotencyBase}_${uid}`.replace(/[^a-zA-Z0-9_\-]/g, "_").slice(0, 160);
    const notifRef = db.collection("notifications").doc(idempotencyKey);

    if (writeHistory) {
      const existing = await notifRef.get();
      if (existing.exists) {
        continue; // Idempotent duplicate prevention
      }
    }

    const prefs = await getUserPrefs(uid);
    const categoryKey = prefKeyForChannel(channelId);
    const allowedByPrefs =
      isMandatorySecurity ||
      (prefs.pushEnabled !== false && prefs[categoryKey] !== false);

    const devicesSnap = await db
      .collection("users")
      .doc(uid)
      .collection("devices")
      .where("isActive", "==", true)
      .get();

    const activeDevices = devicesSnap.docs.filter((d) => {
      const data = d.data();
      return data.fcmToken && data.notificationPermissionStatus !== "DENIED";
    });

    let deliveryStatus = "SKIPPED";
    if (allowedByPrefs && activeDevices.length > 0) {
      const hideContent =
        prefs.hideLockScreenContent === true || channelId === CHANNELS.MESSAGES;
      const tokens = activeDevices.map((d) => d.data().fcmToken);

      const message = {
        tokens,
        notification: {
          title: hideContent ? "DGGO Task Manager" : title.slice(0, 140),
          body: hideContent
            ? "You have a new official notification. Unlock to view."
            : body.slice(0, 300),
        },
        data: {
          notificationId: idempotencyKey,
          eventType: String(eventType || "GENERAL"),
          channelId: String(channelId || CHANNELS.GENERAL),
          title: String(title || "").slice(0, 180),
          body: String(body || "").slice(0, 400),
          taskId: String(taskId || ""),
          conversationId: String(conversationId || ""),
          messageId: String(relatedMessageId || ""),
          deepLink: String(deepLink || ""),
          idempotencyKey,
        },
        android: {
          priority:
            isMandatorySecurity ||
            channelId === CHANNELS.TASKS ||
            channelId === CHANNELS.DEADLINES ||
            channelId === CHANNELS.MESSAGES ||
            channelId === CHANNELS.ANNOUNCEMENTS
              ? "high"
              : "normal",
          notification: {
            channelId,
            icon: "ic_stat_dggo_notification",
            color: "#0C2038",
            sound: prefs.soundPreference === "SILENT" ? undefined : "default",
            visibility: hideContent ? "private" : "public",
            tag: idempotencyKey,
          },
        },
        webpush: {
          fcmOptions: {
            link: deepLink || "/",
          },
        },
      };

      try {
        const resp = await messaging.sendEachForMulticast(message);
        sentCount += resp.successCount;
        failedCount += resp.failureCount;
        deliveryStatus = resp.successCount > 0 ? "SENT" : "FAILED";

        // Cleanup invalid or expired tokens
        const cleanupBatch = db.batch();
        let cleanups = 0;
        resp.responses.forEach((r, idx) => {
          if (!r.success && r.error && INVALID_TOKEN_CODES.has(r.error.code)) {
            cleanupBatch.update(activeDevices[idx].ref, {
              isActive: false,
              lastUpdatedAt: FieldValue.serverTimestamp(),
            });
            cleanups++;
          }
        });
        if (cleanups > 0) await cleanupBatch.commit();
      } catch (err) {
        logger.error("FCM multicast error", { uid, err: err.message });
        failedCount += activeDevices.length;
        deliveryStatus = "FAILED";
      }
    }

    if (writeHistory) {
      const payload = {
        recipientUid: uid,
        taskId: taskId || "",
        taskTitle: (taskTitle || "").slice(0, 240),
        actorUid: actorUid || "system",
        actorName: (actorName || "DGGO System").slice(0, 120),
        actorAppointment: (actorAppointment || "SYSTEM").slice(0, 40),
        activityType: String(eventType || "GENERAL").slice(0, 60),
        eventType: String(eventType || "GENERAL").slice(0, 60),
        channelId,
        title: title.slice(0, 200),
        body: body.slice(0, 600),
        summary: `${title}: ${body}`.slice(0, 600),
        relatedMessageId: relatedMessageId || "",
        relatedDocumentId: relatedDocumentId || "",
        deepLink: deepLink || "",
        deliveryStatus,
        idempotencyKey,
        readFlag: false,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      };
      if (previousProgress !== null) payload.previousProgress = Number(previousProgress);
      if (newProgress !== null) payload.newProgress = Number(newProgress);
      await notifRef.set(payload);
    }
  }

  return { sentCount, failedCount };
}

// --- A. Task Management Triggers ---

exports.onTaskCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "tasks/{taskId}" },
  async (event) => {
    const task = event.data?.data();
    if (!task) return;
    const recipients = await resolveTaskRecipients(task, task.createdBy);
    await dispatchToRecipients({
      recipientUids: recipients.map((r) => r.uid),
      actorUid: task.createdBy,
      actorName: "DGGO Command",
      actorAppointment: "ADMIN",
      taskId: task.taskId,
      taskTitle: task.title,
      eventType: "TASK_ASSIGNED",
      channelId: CHANNELS.TASKS,
      title: `New Task Assigned: ${task.taskId}`,
      body: `${task.title}`.slice(0, 180),
      deepLink: `dggo://tasks/${task.taskId}`,
      idempotencyBase: `task_create_${task.taskId}`,
    });
  }
);

exports.onTaskUpdated = onDocumentUpdated(
  { database: DATABASE_ID, document: "tasks/{taskId}" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;

    const recipients = await resolveTaskRecipients(after, after.updatedBy);
    const uids = recipients.map((r) => r.uid);
    const version = after.version || Date.now();

    if (before.status !== "COMPLETED" && after.status === "COMPLETED") {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: after.completionByName || "DGGO / PSO",
        actorAppointment: after.completionByAbbr || "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "OFFICIAL_COMPLETION",
        channelId: CHANNELS.TASKS,
        title: `Task Officially Completed: ${after.taskId}`,
        body: `Marked COMPLETED by ${after.completionByAbbr || "DGGO/PSO"}.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_complete_${after.taskId}_v${version}`,
      });
    } else if (before.status === "COMPLETED" && after.status !== "COMPLETED") {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "TASK_REOPENED",
        channelId: CHANNELS.TASKS,
        title: `Task Reopened: ${after.taskId}`,
        body: `Status changed to ${after.status} (${after.progressPercentage}%).`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_reopen_${after.taskId}_v${version}`,
      });
    } else if (!before.archived && after.archived) {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "TASK_ARCHIVED",
        channelId: CHANNELS.TASKS,
        title: `Task Archived: ${after.taskId}`,
        body: `This task has been archived.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_archive_${after.taskId}_v${version}`,
      });
    } else if (JSON.stringify(before.assignedAppointmentIds || []) !== JSON.stringify(after.assignedAppointmentIds || [])) {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "TASK_ASSIGNMENT_CHANGED",
        channelId: CHANNELS.TASKS,
        title: `Assignment Updated: ${after.taskId}`,
        body: `Assigned appointments updated for ${after.title}.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_assign_${after.taskId}_v${version}`,
      });
    } else if (before.priority !== after.priority) {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "TASK_PRIORITY_CHANGED",
        channelId: CHANNELS.TASKS,
        title: `Priority Changed: ${after.taskId}`,
        body: `Priority updated from ${before.priority} to ${after.priority}.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_prio_${after.taskId}_v${version}`,
      });
    } else if (before.status !== after.status && (after.status === "ON_HOLD" || after.status === "BLOCKED")) {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: `TASK_${after.status}`,
        channelId: CHANNELS.TASKS,
        title: `Task ${after.status.replace("_", " ")}: ${after.taskId}`,
        body: `${after.title} is now ${after.status.replace("_", " ")}.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_hold_${after.taskId}_v${version}`,
      });
    } else if (before.activeTargetDate !== after.activeTargetDate) {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "TARGET_DATE_UPDATED",
        channelId: CHANNELS.DEADLINES,
        title: `Target Date Updated: ${after.taskId}`,
        body: `Active target date changed to ${after.activeTargetDate}.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_date_${after.taskId}_v${version}`,
      });
    } else if (
      before.description !== after.description ||
      before.remarksInstructions !== after.remarksInstructions
    ) {
      await dispatchToRecipients({
        recipientUids: uids,
        actorUid: after.updatedBy,
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        taskId: after.taskId,
        taskTitle: after.title,
        eventType: "TASK_INSTRUCTIONS_UPDATED",
        channelId: CHANNELS.TASKS,
        title: `Task Updated: ${after.taskId}`,
        body: `Instructions or description updated for ${after.title}.`,
        deepLink: `dggo://tasks/${after.taskId}`,
        idempotencyBase: `task_desc_${after.taskId}_v${version}`,
      });
    }
  }
);

// --- B. Authoritative Shared Progress Update Trigger ---

exports.onProgressHistoryCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "progressHistory/{historyId}" },
  async (event) => {
    const entry = event.data?.data();
    if (!entry || entry.entryType === "CREATED") return;
    const taskSnap = await db.collection("tasks").doc(entry.taskId).get();
    if (!taskSnap.exists) return;
    const task = taskSnap.data();
    const recipients = await resolveTaskRecipients(task, entry.updatedByUid);

    const remarksPreview = entry.progressRemarks
      ? ` — ${entry.progressRemarks.slice(0, 70)}`
      : "";
    await dispatchToRecipients({
      recipientUids: recipients.map((r) => r.uid),
      actorUid: entry.updatedByUid,
      actorName: entry.updatedByName,
      actorAppointment: entry.updatedByAppointment,
      taskId: entry.taskId,
      taskTitle: task.title,
      eventType: "PROGRESS_UPDATE",
      channelId: CHANNELS.PROGRESS,
      title: `Progress Update: ${entry.taskId} (${entry.newProgress}%)`,
      body: `${entry.updatedByAppointment}: ${entry.previousProgress}% → ${entry.newProgress}% (${entry.newStatus})${remarksPreview}`,
      deepLink: `dggo://tasks/${entry.taskId}`,
      idempotencyBase: `prog_${event.params.historyId}`,
      previousProgress: entry.previousProgress,
      newProgress: entry.newProgress,
    });
  }
);

// --- C. Feedback Trigger ---

exports.onFeedbackCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "feedback/{feedbackId}" },
  async (event) => {
    const fb = event.data?.data();
    if (!fb) return;
    const taskSnap = await db.collection("tasks").doc(fb.taskId).get();
    if (!taskSnap.exists) return;
    const task = taskSnap.data();
    const recipients = await resolveTaskRecipients(task, fb.submittedByUid);
    await dispatchToRecipients({
      recipientUids: recipients.map((r) => r.uid),
      actorUid: fb.submittedByUid,
      actorName: fb.submittedByName,
      actorAppointment: fb.submittedByAppointment,
      taskId: fb.taskId,
      taskTitle: task.title,
      eventType: "FEEDBACK",
      channelId: CHANNELS.PROGRESS,
      title: `New Feedback on ${fb.taskId}`,
      body: `${fb.submittedByAppointment}: ${String(fb.text || "").slice(0, 100)}`,
      deepLink: `dggo://tasks/${fb.taskId}`,
      idempotencyBase: `fb_${event.params.feedbackId}`,
    });
  }
);

// --- D. Deadline Extension Triggers ---

exports.onExtensionCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "deadlineExtensions/{extensionId}" },
  async (event) => {
    const ext = event.data?.data();
    if (!ext) return;
    const taskSnap = await db.collection("tasks").doc(ext.taskId).get();
    const task = taskSnap.exists ? taskSnap.data() : { taskId: ext.taskId, title: ext.taskId };
    const admins = await resolveActiveAdmins(ext.requestedByUid);
    await dispatchToRecipients({
      recipientUids: admins.map((a) => a.uid),
      actorUid: ext.requestedByUid,
      actorName: ext.requestedByName,
      actorAppointment: ext.requestedByAppointment,
      taskId: ext.taskId,
      taskTitle: task.title,
      eventType: "EXTENSION_REQUESTED",
      channelId: CHANNELS.DEADLINES,
      title: `Extension Requested: ${ext.taskId}`,
      body: `${ext.requestedByAppointment} requested ${ext.requestedTargetDate}.`,
      deepLink: `dggo://tasks/${ext.taskId}`,
      idempotencyBase: `ext_req_${event.params.extensionId}`,
    });
  }
);

exports.onExtensionUpdated = onDocumentUpdated(
  { database: DATABASE_ID, document: "deadlineExtensions/{extensionId}" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after || before.status === after.status) return;
    const taskSnap = await db.collection("tasks").doc(after.taskId).get();
    if (!taskSnap.exists) return;
    const task = taskSnap.data();
    const participants = await resolveTaskRecipients(task, after.decisionByUid);
    const uids = [...new Set([after.requestedByUid, ...participants.map((p) => p.uid)])];
    await dispatchToRecipients({
      recipientUids: uids,
      actorUid: after.decisionByUid,
      actorName: after.decisionByName || "DGGO / PSO",
      actorAppointment: after.decisionByAbbr || "ADMIN",
      taskId: after.taskId,
      taskTitle: task.title,
      eventType: `EXTENSION_${after.status}`,
      channelId: CHANNELS.DEADLINES,
      title: `Extension ${after.status.replace("_", " ")}: ${after.taskId}`,
      body: `Requested date ${after.requestedTargetDate} marked ${after.status.replace("_", " ")}.`,
      deepLink: `dggo://tasks/${after.taskId}`,
      idempotencyBase: `ext_dec_${event.params.extensionId}_${after.status}`,
    });
  }
);

// --- E. Supporting Document Upload Trigger ---

exports.onDocumentUploaded = onDocumentCreated(
  { database: DATABASE_ID, document: "uploadedDocuments/{docId}" },
  async (event) => {
    const doc = event.data?.data();
    if (!doc || !doc.taskId) return;
    const taskSnap = await db.collection("tasks").doc(doc.taskId).get();
    if (!taskSnap.exists) return;
    const task = taskSnap.data();
    const recipients = await resolveTaskRecipients(task, doc.uploadedByUid);
    await dispatchToRecipients({
      recipientUids: recipients.map((r) => r.uid),
      actorUid: doc.uploadedByUid,
      actorName: doc.uploadedByName,
      actorAppointment: "OFFICER",
      taskId: doc.taskId,
      taskTitle: task.title,
      relatedDocumentId: event.params.docId,
      eventType: "DOCUMENT_UPLOADED",
      channelId: CHANNELS.PROGRESS,
      title: `Supporting Document: ${doc.taskId}`,
      body: `${doc.uploadedByName} attached "${doc.fileName}".`,
      deepLink: `dggo://tasks/${doc.taskId}`,
      idempotencyBase: `doc_${event.params.docId}`,
    });
  }
);

// --- F. Internal Messaging Trigger (STRICTLY private sender/recipient scoping) ---

exports.onMessageCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "messages/{messageId}" },
  async (event) => {
    const msg = event.data?.data();
    if (!msg) return;
    const isAnnouncement = msg.messageType === "ANNOUNCEMENT";
    const isGroup = msg.messageType === "GROUP";

    let title = `New Message from ${msg.senderAppointment || msg.senderName}`;
    let body = "You have received a new official message. Tap to read.";
    let channelId = CHANNELS.DIRECT_MESSAGES;

    if (isAnnouncement) {
      title = "DGGO Official Announcement";
      body = "A new announcement has been published. Tap to view.";
      channelId = CHANNELS.ANNOUNCEMENTS;
    } else if (isGroup) {
      title = "New Group Message";
      body = `You have received a new group message from ${msg.senderName}.`;
      channelId = CHANNELS.GROUP_MESSAGES;
    }

    // ONLY notify msg.recipientUids — NEVER auto-copy DGGO/PSO on private conversations!
    await dispatchToRecipients({
      recipientUids: msg.recipientUids || [],
      actorUid: msg.senderUid,
      actorName: msg.senderName,
      actorAppointment: msg.senderAppointment,
      relatedMessageId: event.params.messageId,
      conversationId: msg.conversationId,
      eventType: `MESSAGE_${msg.messageType}`,
      channelId,
      title,
      body,
      deepLink: `dggo://messages/${msg.conversationId}`,
      idempotencyBase: `fcm_msg_${event.params.messageId}`,
      writeHistory: false, // messageNotifications already maintains deduplicated message history
    });
  }
);

// Server-side safety net when original sender triggers Delete for Everyone
exports.onMessageUpdated = onDocumentUpdated(
  { database: DATABASE_ID, document: "messages/{messageId}" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;
    if (before.deletedForEveryone === true || after.deletedForEveryone !== true) return;

    const msgId = event.params.messageId;
    const placeholder = "This message was deleted.";

    // Ensure recipient previews are scrubbed even if the client lost connection mid-batch
    const recSnap = await db.collection("messageRecipients").where("messageId", "==", msgId).get();
    if (!recSnap.empty) {
      const b = db.batch();
      recSnap.docs.forEach((d) => {
        b.update(d.ref, { messagePreview: placeholder, updatedAt: FieldValue.serverTimestamp() });
      });
      await b.commit();
    }

    // Ensure any linked attachment metadata docs are revoked
    const attSnap = await db.collection("messageAttachments").where("messageId", "==", msgId).get();
    if (!attSnap.empty) {
      const ab = db.batch();
      attSnap.docs.forEach((d) => {
        ab.update(d.ref, { revoked: true, revokedAt: FieldValue.serverTimestamp(), allowedUids: [] });
      });
      await ab.commit();
    }
  }
);

// --- G. User Management & Account Deactivation Token Revocation ---

exports.onUserUpdated = onDocumentUpdated(
  { database: DATABASE_ID, document: "users/{userId}" },
  async (event) => {
    const before = event.data?.before?.data();
    const after = event.data?.after?.data();
    if (!before || !after) return;
    const uid = event.params.userId;

    if (before.approvalStatus !== "INACTIVE" && after.approvalStatus === "INACTIVE") {
      // Immediately revoke ALL active FCM device tokens for deactivated user
      const revoked = await disableAllUserDevices(uid);
      logger.info("Revoked device tokens for deactivated user", { uid, revoked });
      return; // Do not send ongoing notifications to deactivated users
    }

    if (before.approvalStatus !== "APPROVED" && after.approvalStatus === "APPROVED") {
      await dispatchToRecipients({
        recipientUids: [uid],
        actorUid: "system",
        actorName: after.approvedBy || "DGGO / PSO",
        actorAppointment: "ADMIN",
        eventType: "SECURITY_ACCOUNT_APPROVED",
        channelId: CHANNELS.SECURITY,
        title: "Account Approved",
        body: `Your DGGO Task Manager access (${after.appointmentAbbr}) is now active.`,
        deepLink: "dggo://dashboard",
        idempotencyBase: `usr_approve_${uid}_${Date.now()}`,
      });
    } else if (before.appointmentId !== after.appointmentId) {
      await dispatchToRecipients({
        recipientUids: [uid],
        actorUid: "system",
        actorName: "DGGO / PSO",
        actorAppointment: "ADMIN",
        eventType: "SECURITY_APPOINTMENT_CHANGED",
        channelId: CHANNELS.SECURITY,
        title: "Appointment Updated",
        body: `Your appointment was changed to ${after.appointmentAbbr}.`,
        deepLink: "dggo://profile",
        idempotencyBase: `usr_appt_${uid}_${after.appointmentId}_${Date.now()}`,
      });
    }
  }
);

// --- H. Admin System Notices (Imports, KRAs, Appointments) ---

exports.onImportBatchCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "importBatches/{batchId}" },
  async (event) => {
    const batch = event.data?.data();
    if (!batch) return;
    const admins = await resolveActiveAdmins(null);
    await dispatchToRecipients({
      recipientUids: admins.map((a) => a.uid),
      actorUid: batch.uploadedByUid,
      actorName: batch.uploadedByName,
      actorAppointment: "ADMIN",
      eventType: `IMPORT_${batch.status}`,
      channelId: CHANNELS.ADMIN,
      title: `Document Import ${batch.status}`,
      body: `${batch.fileName}: ${batch.publishedCount}/${batch.totalExtracted} task(s) published.`,
      deepLink: "dggo://dashboard",
      idempotencyBase: `imp_${event.params.batchId}`,
    });
  }
);

// --- I. Automatic Daily Deadline Reminders (7d, 3d, 1d, due date, overdue) ---

exports.checkTaskDeadlines = onSchedule(
  { schedule: "every day 08:00", timeZone: "Asia/Colombo" },
  async () => {
    const now = new Date();
    const todayIso = now.toISOString().slice(0, 10);
    const todayMs = Date.parse(`${todayIso}T00:00:00Z`);

    const tasksSnap = await db.collection("tasks").where("archived", "==", false).get();
    for (const doc of tasksSnap.docs) {
      const task = doc.data();
      if (task.status === "COMPLETED") continue;
      const targetDate = task.activeTargetDate || task.originalTargetDate || "";
      if (!/^\d{4}-\d{2}-\d{2}$/.test(targetDate)) continue;
      const targetMs = Date.parse(`${targetDate}T00:00:00Z`);
      const diffDays = Math.round((targetMs - todayMs) / 86_400_000);

      let intervalKey = null;
      let title = null;
      let body = null;
      if (diffDays === 7) {
        intervalKey = "d7";
        title = `Deadline in 7 Days: ${task.taskId}`;
        body = `${task.title} is due on ${targetDate}.`;
      } else if (diffDays === 3) {
        intervalKey = "d3";
        title = `Deadline in 3 Days: ${task.taskId}`;
        body = `${task.title} is due on ${targetDate}.`;
      } else if (diffDays === 1) {
        intervalKey = "d1";
        title = `Deadline Tomorrow: ${task.taskId}`;
        body = `${task.title} is due tomorrow (${targetDate}).`;
      } else if (diffDays === 0) {
        intervalKey = "due";
        title = `Task Due Today: ${task.taskId}`;
        body = `${task.title} is due today (${targetDate}).`;
      } else if (diffDays < 0) {
        intervalKey = `overdue_${todayIso}`;
        title = `Overdue Task: ${task.taskId}`;
        body = `${task.title} is overdue by ${Math.abs(diffDays)} day(s) (target: ${targetDate}).`;
      }
      if (!intervalKey) continue;

      const recipients = await resolveTaskRecipients(task, null);
      await dispatchToRecipients({
        recipientUids: recipients.map((r) => r.uid),
        actorUid: "system",
        actorName: "DGGO Deadline Monitor",
        actorAppointment: "SYSTEM",
        taskId: task.taskId,
        taskTitle: task.title,
        eventType: diffDays < 0 ? "TASK_OVERDUE" : "DEADLINE_APPROACHING",
        channelId: CHANNELS.DEADLINES,
        title,
        body,
        deepLink: `dggo://tasks/${task.taskId}`,
        idempotencyBase: `dl_${task.taskId}_${targetDate}_${intervalKey}`,
      });
    }
  }
);

// --- J. Real Backend Test Push Request Handler ---

exports.onTestNotificationRequested = onDocumentCreated(
  { database: DATABASE_ID, document: "testNotificationRequests/{reqId}" },
  async (event) => {
    const req = event.data?.data();
    if (!req || !req.userId) return;
    const reqRef = event.data.ref;

    const result = await dispatchToRecipients({
      recipientUids: [req.userId],
      actorUid: "system",
      actorName: "DGGO Task Manager",
      actorAppointment: "SYSTEM",
      eventType: "TEST_PUSH",
      channelId: CHANNELS.GENERAL,
      title: "DGGO Test Push Notification",
      body: "FCM push delivery from Firebase Cloud Functions succeeded.",
      deepLink: "dggo://notifications",
      idempotencyBase: `test_${event.params.reqId}`,
      writeHistory: false,
    });

    const status =
      result.sentCount > 0 ? "SENT" : result.failedCount > 0 ? "FAILED" : "NO_DEVICES";
    const resultMessage =
      status === "SENT"
        ? `Delivered to ${result.sentCount} active device(s).`
        : status === "FAILED"
        ? `Delivery failed on ${result.failedCount} device(s).`
        : "No active registered devices with notification permission granted.";

    await reqRef.update({
      status,
      resultMessage,
      updatedAt: FieldValue.serverTimestamp(),
    });
  }
);

// --- K. Registration & Resubmitted Application Alerts (DGGO & PSO) ---

exports.onRegistrationApplicationCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "registrationApplications/{appId}" },
  async (event) => {
    const app = event.data?.data();
    if (!app) return;
    const admins = await resolveActiveAdmins(app.userId);
    const isResub = app.isResubmission === true || Number(app.attemptNumber || 1) > 1;
    await dispatchToRecipients({
      recipientUids: admins.map((a) => a.uid),
      actorUid: app.userId || "applicant",
      actorName: app.fullName || "Applicant",
      actorAppointment: app.appointmentAbbr || "APPLICANT",
      eventType: isResub ? "REGISTRATION_RESUBMITTED" : "REGISTRATION_SUBMITTED",
      channelId: CHANNELS.ADMIN,
      title: isResub ? "Resubmitted Registration Application" : "New Officer Registration",
      body: `${app.fullName} (${app.appointmentAbbr}) submitted Attempt #${app.attemptNumber || 1} for review.`,
      deepLink: "dggo://admin/users",
      idempotencyBase: `reg_app_${event.params.appId}`,
    });
  }
);

// --- L. Permanent User Deletion Processor (Firebase Auth removal & email release) ---

exports.onUserDeletionRequested = onDocumentCreated(
  { database: DATABASE_ID, document: "userDeletionRequests/{reqId}" },
  async (event) => {
    const req = event.data?.data();
    const reqRef = event.data?.ref;
    if (!req || !reqRef || req.status !== "PENDING") return;

    const targetUid = req.targetUserId;
    const requesterUid = req.requestedByUid;
    if (!targetUid || !requesterUid) {
      await reqRef.update({
        status: "FAILED",
        errorNote: "Missing targetUserId or requestedByUid.",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return;
    }

    // Strict server-side authorization and safeguard checks
    if (req.confirmationText !== "DELETE") {
      await reqRef.update({
        status: "FAILED",
        errorNote: "Exact confirmation text 'DELETE' was not supplied.",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return;
    }
    if (targetUid === requesterUid) {
      await reqRef.update({
        status: "FAILED",
        errorNote: "Self-deletion is strictly prohibited.",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return;
    }

    const requesterSnap = await db.collection("users").doc(requesterUid).get();
    const requester = requesterSnap.exists ? requesterSnap.data() : null;
    if (!requester || !isActiveApprovedUser(requester) || requester.role !== "SUPER_ADMIN") {
      await reqRef.update({
        status: "FAILED",
        errorNote: "Requester is not an active SUPER_ADMIN.",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return;
    }

    const targetSnap = await db.collection("users").doc(targetUid).get();
    const target = targetSnap.exists ? targetSnap.data() : null;
    const targetEmail = String(req.targetEmail || target?.email || "").trim().toLowerCase();
    if (targetEmail === BOOTSTRAP_PSO_EMAIL) {
      await reqRef.update({
        status: "FAILED",
        errorNote: "Primary bootstrap PSO account cannot be permanently deleted.",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return;
    }

    // Prevent deleting the last active SUPER_ADMIN
    if (target && target.role === "SUPER_ADMIN") {
      const adminsSnap = await db.collection("users").where("role", "==", "SUPER_ADMIN").get();
      const remaining = adminsSnap.docs.filter(
        (d) => d.id !== targetUid && isActiveApprovedUser(d.data())
      );
      if (remaining.length === 0) {
        await reqRef.update({
          status: "FAILED",
          errorNote: "Cannot delete the last remaining active SUPER_ADMIN.",
          updatedAt: FieldValue.serverTimestamp(),
        });
        return;
      }
    }

    let authDeleted = false;
    let personalDataRemoved = false;
    const errors = [];

    // 1. Wipe device tokens & notification settings subcollections
    try {
      const devicesSnap = await db.collection("users").doc(targetUid).collection("devices").get();
      const prefsSnap = await db.collection("users").doc(targetUid).collection("notificationSettings").get();
      const cleanupBatch = db.batch();
      devicesSnap.docs.forEach((d) => cleanupBatch.delete(d.ref));
      prefsSnap.docs.forEach((d) => cleanupBatch.delete(d.ref));
      cleanupBatch.delete(db.collection("userDirectory").doc(targetUid));
      await cleanupBatch.commit();
      personalDataRemoved = true;
    } catch (err) {
      logger.error("Subcollection cleanup failed", { targetUid, err: err.message });
      errors.push(`Personal subcollection cleanup failed: ${err.message}`);
    }

    // 2. Delete Firebase Auth account so email address is truly released for fresh re-registration
    try {
      await adminAuth.deleteUser(targetUid);
      authDeleted = true;
    } catch (err) {
      if (err.code === "auth/user-not-found") {
        authDeleted = true;
      } else {
        logger.error("Auth deleteUser failed", { targetUid, err: err.message });
        errors.push(`Firebase Auth deletion failed: ${err.message}`);
      }
    }

    // 3. Remove or scrub Firestore user doc depending on whether official records exist
    try {
      const userRef = db.collection("users").doc(targetUid);
      if (req.hasHistoricalRecords === true) {
        // Keep minimal DELETED placeholder for audit/history referential integrity; scrub PII
        await userRef.set(
          {
            userId: targetUid,
            fullName: req.targetName || "Deleted Officer",
            email: `deleted-${targetUid.slice(0, 12)}@deleted.local`,
            normalizedEmail: "",
            contactNumber: "",
            appointmentId: req.targetAppointmentId || "",
            appointmentAbbr: req.targetAppointmentAbbr || "",
            role: "STAFF_OFFICER",
            approvalStatus: "DELETED",
            removedFromActiveList: true,
            deactivationReason: "Permanently deleted — official historical records retained.",
            deactivatedByUid: requesterUid,
            deactivatedByName: req.requestedByName || "",
            deactivatedByAbbr: req.requestedByAbbr || "",
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      } else {
        await userRef.delete();
      }
    } catch (err) {
      logger.error("User doc scrub/delete failed", { targetUid, err: err.message });
      errors.push(`User profile cleanup failed: ${err.message}`);
    }

    const finalStatus =
      authDeleted && errors.length === 0
        ? "COMPLETED"
        : authDeleted || personalDataRemoved
        ? "PARTIAL"
        : "FAILED";

    await reqRef.update({
      status: finalStatus,
      authDeleted,
      personalDataRemoved,
      recordsAnonymized: req.hasHistoricalRecords === true,
      errorNote: errors.join(" | ").slice(0, 500),
      updatedAt: FieldValue.serverTimestamp(),
    });

    // Update minimal audit record in deletedAccountRecords
    const recSnap = await db
      .collection("deletedAccountRecords")
      .where("targetUserId", "==", targetUid)
      .get();
    if (!recSnap.empty) {
      const b = db.batch();
      recSnap.docs.forEach((d) => {
        b.update(d.ref, {
          deletionStatus: finalStatus,
          erasedSummary: authDeleted
            ? "Firebase Auth account deleted (email released for fresh re-registration), device tokens & directory entry wiped, personal contact cleared."
            : "Personal contact & directory cleared; Firebase Auth deletion did not complete — check deletion request error note.",
        });
      });
      await b.commit();
    }

    await db.collection("auditLogs").add({
      userId: requesterUid,
      fullName: req.requestedByName || "Admin",
      email: requester.email || "",
      appointment: req.requestedByAbbr || "ADMIN",
      taskId: "",
      actionType: `USER_PERMANENT_DELETE_${finalStatus}`,
      previousValue: "PENDING",
      newValue: `${finalStatus} (authDeleted=${authDeleted})`,
      referenceInfo: `Target UID: ${targetUid} · Records retained: ${req.hasHistoricalRecords === true}`,
      createdAt: FieldValue.serverTimestamp(),
    });
  }
);

// --- M. Equal DGGO & PSO Task-Specific Official Instructions FCM Trigger ---

exports.onOfficialInstructionCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "taskOfficialInstructions/{instructionId}" },
  async (event) => {
    const inst = event.data?.data();
    if (!inst || !inst.senderUserId) return;

    // Verify sender is active approved DGGO or PSO (SUPER_ADMIN)
    const senderSnap = await db.collection("users").doc(inst.senderUserId).get();
    const sender = senderSnap.exists ? senderSnap.data() : null;
    if (!isVerifiedDggoOrPso(sender)) {
      logger.error("SECURITY VIOLATION: Unauthorized user attempted Official Instruction", {
        instructionId: event.params.instructionId,
        senderUserId: inst.senderUserId,
        senderRole: sender?.role,
        senderAppointmentId: sender?.appointmentId,
      });
      return;
    }

    const senderAppt = inst.senderAppointment === "PSO" ? "PSO" : "DGGO";
    const channelId = senderAppt === "PSO" ? CHANNELS.PSO_INSTRUCTIONS : CHANNELS.DGGO_INSTRUCTIONS;

    // Never expose confidential instruction body on lock screen
    await dispatchToRecipients({
      recipientUids: inst.recipientUserIds || [],
      actorUid: inst.senderUserId,
      actorName: sender.fullName || senderAppt,
      actorAppointment: senderAppt,
      taskId: inst.taskId || "",
      taskTitle: inst.taskTitle || "",
      relatedDocumentId: event.params.instructionId,
      eventType: senderAppt === "PSO" ? "PSO_TASK_INSTRUCTION" : "DGGO_TASK_INSTRUCTION",
      channelId,
      title: `New Official Instruction from ${senderAppt}`,
      body: `A new instruction has been issued by ${senderAppt} for Task ${inst.taskId}. Tap to view.`,
      deepLink: `dggo://tasks/${inst.taskId}`,
      idempotencyBase: `fcm_inst_${event.params.instructionId}`,
      writeHistory: false, // Client already wrote deduplicated notification doc
    });
  }
);

// --- N. Official Instruction Response Push Notification Trigger (notifies both DGGO & PSO) ---

exports.onOfficialInstructionResponseCreated = onDocumentCreated(
  { database: DATABASE_ID, document: "taskOfficialInstructions/{instructionId}/responses/{responseId}" },
  async (event) => {
    const resp = event.data?.data();
    if (!resp || !resp.senderUserId) return;
    const parentSnap = await db
      .collection("taskOfficialInstructions")
      .doc(event.params.instructionId)
      .get();
    if (!parentSnap.exists) return;
    const parent = parentSnap.data();

    const responderSnap = await db.collection("users").doc(resp.senderUserId).get();
    const responder = responderSnap.exists ? responderSnap.data() : null;
    const targets = isVerifiedDggoOrPso(responder)
      ? parent.recipientUserIds || []
      : Array.from(new Set([parent.senderUserId, ...(await getActiveDggoAndPsoUids())])).filter(Boolean);

    const channelId =
      parent.senderAppointment === "PSO" ? CHANNELS.PSO_INSTRUCTIONS : CHANNELS.DGGO_INSTRUCTIONS;

    await dispatchToRecipients({
      recipientUids: targets,
      actorUid: resp.senderUserId,
      actorName: resp.senderName || responder?.fullName || "Officer",
      actorAppointment: resp.senderAppointment || responder?.appointmentAbbr || "",
      taskId: parent.taskId || "",
      taskTitle: parent.taskTitle || "",
      relatedDocumentId: event.params.instructionId,
      eventType: "FEEDBACK_RESPONSE",
      channelId,
      title: `Official Instruction Reply: ${parent.taskId}`,
      body: `${resp.senderAppointment || "Officer"} responded to an official instruction on ${parent.taskId}.`,
      deepLink: `dggo://tasks/${parent.taskId}`,
      idempotencyBase: `fcm_inst_resp_${event.params.responseId}`,
      writeHistory: false,
    });
  }
);

