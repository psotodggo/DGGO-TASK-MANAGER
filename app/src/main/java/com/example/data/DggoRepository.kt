package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DggoRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun currentUidOrThrow(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    // --- Real-time Streams ---

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeAppointments(): Flow<List<Appointment>> =
        db.collection("appointments")
            .snapshots()
            .map { snap ->
                snap.toObjects(Appointment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.sortOrder }
            }

    fun observeKras(): Flow<List<Kra>> =
        db.collection("kras")
            .snapshots()
            .map { snap ->
                snap.toObjects(Kra::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.kraNumber }
            }

    fun observeTasks(): Flow<List<TaskItem>> =
        db.collection("tasks")
            .snapshots()
            .map { snap ->
                snap.toObjects(TaskItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.numericOrder }
            }

    fun observeProgressHistory(taskId: String): Flow<List<ProgressHistory>> =
        db.collection("progressHistory")
            .whereEqualTo("taskId", taskId)
            .snapshots()
            .map { snap ->
                snap.toObjects(ProgressHistory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeFeedback(taskId: String): Flow<List<FeedbackItem>> =
        db.collection("feedback")
            .whereEqualTo("taskId", taskId)
            .snapshots()
            .map { snap ->
                snap.toObjects(FeedbackItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeExtensionsForTask(taskId: String): Flow<List<DeadlineExtension>> =
        db.collection("deadlineExtensions")
            .whereEqualTo("taskId", taskId)
            .snapshots()
            .map { snap ->
                snap.toObjects(DeadlineExtension::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeAllExtensions(): Flow<List<DeadlineExtension>> =
        db.collection("deadlineExtensions")
            .snapshots()
            .map { snap ->
                snap.toObjects(DeadlineExtension::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeDocumentsForTask(taskId: String): Flow<List<UploadedDocument>> =
        db.collection("uploadedDocuments")
            .whereEqualTo("taskId", taskId)
            .snapshots()
            .map { snap ->
                snap.toObjects(UploadedDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        db.collection("notifications")
            .whereEqualTo("recipientUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeSettings(): Flow<ApplicationSettings?> =
        db.collection("applicationSettings").document("global")
            .snapshots()
            .map { it.toObject(ApplicationSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }

    fun observeMyRegistrationApplications(uid: String): Flow<List<RegistrationApplication>> =
        db.collection("registrationApplications")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(RegistrationApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.attemptNumber }
            }

    // --- User Registration & Profile ---

    suspend fun bootstrapPsoAdminProfile(
        fullName: String,
        contactNumber: String
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "users/${auth.currentUser?.uid}") {
        val user = auth.currentUser ?: error("Not signed in")
        val uid = user.uid
        val email = user.email ?: error("Verified Google email missing")
        val payload = mapOf<String, Any?>(
            "userId" to uid,
            "fullName" to fullName.trim().ifBlank { "Personal Staff Officer (PSO)" }.take(120),
            "email" to email,
            "appointmentId" to "PSO",
            "appointmentAbbr" to "PSO",
            "contactNumber" to contactNumber.trim().take(30),
            "role" to UserRole.SUPER_ADMIN.name,
            "approvalStatus" to ApprovalStatus.APPROVED.name,
            "removedFromActiveList" to false,
            "themeMode" to "SYSTEM",
            "approvedBy" to "BOOTSTRAP",
            "lastLoginAt" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
            "approvedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        db.collection("users").document(uid).set(payload).await()
        db.collection("userDirectory").document(uid).set(
            mapOf(
                "userId" to uid,
                "fullName" to (payload["fullName"] as String),
                "email" to email,
                "appointmentId" to "PSO",
                "appointmentAbbr" to "PSO",
                "role" to UserRole.SUPER_ADMIN.name,
                "active" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        writeAuditLog(
            actorUid = uid,
            actorName = payload["fullName"] as String,
            actorEmail = email,
            actorAppointment = "PSO",
            taskId = "",
            actionType = "BOOTSTRAP_ADMIN",
            previousValue = "",
            newValue = "SUPER_ADMIN / APPROVED",
            referenceInfo = "One-time PSO bootstrap completed"
        )
    }

    suspend fun registerOfficer(
        fullName: String,
        appointment: Appointment,
        contactNumber: String
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "users/${auth.currentUser?.uid}") {
        val user = auth.currentUser ?: error("Not signed in")
        val uid = user.uid
        val email = user.email ?: error("Google email missing")
        require(fullName.trim().length >= 2) { "Full Name must be at least 2 characters." }
        val normalized = email.trim().lowercase()
        val payload = mapOf<String, Any?>(
            "userId" to uid,
            "fullName" to fullName.trim().take(120),
            "email" to email,
            "normalizedEmail" to normalized,
            "appointmentId" to appointment.docId,
            "appointmentAbbr" to appointment.abbreviation,
            "contactNumber" to contactNumber.trim().take(30),
            "role" to UserRole.STAFF_OFFICER.name,
            "approvalStatus" to ApprovalStatus.PENDING.name,
            "removedFromActiveList" to false,
            "themeMode" to "SYSTEM",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
        db.collection("users").document(uid).set(payload).await()

        val appPayload = mapOf<String, Any>(
            "userId" to uid,
            "email" to email,
            "normalizedEmail" to normalized,
            "fullName" to fullName.trim().take(120),
            "appointmentId" to appointment.docId,
            "appointmentAbbr" to appointment.abbreviation,
            "contactNumber" to contactNumber.trim().take(30),
            "status" to ApprovalStatus.PENDING.name,
            "attemptNumber" to 1L,
            "isResubmission" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("registrationApplications").document().set(appPayload).await()

        writeAuditLog(
            actorUid = uid,
            actorName = fullName.trim().take(120),
            actorEmail = email,
            actorAppointment = appointment.abbreviation,
            taskId = "",
            actionType = "USER_REGISTRATION",
            previousValue = "",
            newValue = "PENDING (${appointment.abbreviation}) · Attempt #1",
            referenceInfo = "New officer registration submitted"
        )
    }

    suspend fun resubmitRegistration(
        currentProfile: UserProfile,
        fullName: String,
        appointment: Appointment,
        contactNumber: String,
        previousAttempts: List<RegistrationApplication>
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "users/${auth.currentUser?.uid}") {
        val user = auth.currentUser ?: error("Not signed in")
        val uid = user.uid
        val email = currentProfile.email.ifBlank { user.email ?: error("Google email missing") }
        val cleanName = fullName.trim().take(120)
        require(cleanName.length >= 2) { "Full Name must be at least 2 characters." }
        require(currentProfile.approvalEnum == ApprovalStatus.REJECTED) {
            "Only rejected registrations can be resubmitted."
        }
        val normalized = email.trim().lowercase()
        val nextAttempt = (previousAttempts.maxOfOrNull { it.attemptNumber } ?: 1L) + 1L

        val appRef = db.collection("registrationApplications").document()
        val userRef = db.collection("users").document(uid)
        val batch = db.batch()
        batch.set(
            appRef,
            mapOf<String, Any>(
                "userId" to uid,
                "email" to email,
                "normalizedEmail" to normalized,
                "fullName" to cleanName,
                "appointmentId" to appointment.docId,
                "appointmentAbbr" to appointment.abbreviation,
                "contactNumber" to contactNumber.trim().take(30),
                "status" to ApprovalStatus.PENDING.name,
                "attemptNumber" to nextAttempt,
                "isResubmission" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            userRef,
            mapOf<String, Any>(
                "fullName" to cleanName,
                "normalizedEmail" to normalized,
                "appointmentId" to appointment.docId,
                "appointmentAbbr" to appointment.abbreviation,
                "contactNumber" to contactNumber.trim().take(30),
                "approvalStatus" to ApprovalStatus.PENDING.name,
                "previousApprovalStatus" to ApprovalStatus.REJECTED.name,
                "rejectionReason" to "",
                "removedFromActiveList" to false,
                "role" to UserRole.STAFF_OFFICER.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()

        writeAuditLog(
            actorUid = uid,
            actorName = cleanName,
            actorEmail = email,
            actorAppointment = appointment.abbreviation,
            taskId = "",
            actionType = "USER_REGISTRATION_RESUBMITTED",
            previousValue = "REJECTED (${currentProfile.appointmentAbbr})",
            newValue = "PENDING (${appointment.abbreviation}) · Attempt #$nextAttempt",
            referenceInfo = "Applicant corrected details and re-applied after previous rejection"
        )
    }

    suspend fun updateOwnProfile(
        fullName: String,
        contactNumber: String
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "users/${auth.currentUser?.uid}") {
        val uid = currentUidOrThrow()
        val cleanName = fullName.trim().take(120)
        require(cleanName.length >= 2) { "Full Name must be at least 2 characters." }
        db.collection("users").document(uid).update(
            mapOf(
                "fullName" to cleanName,
                "contactNumber" to contactNumber.trim().take(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        try {
            val dirRef = db.collection("userDirectory").document(uid)
            if (dirRef.get().await().exists()) {
                dirRef.update(mapOf("fullName" to cleanName, "updatedAt" to FieldValue.serverTimestamp())).await()
            }
        } catch (_: Exception) {
            // Directory sync is best-effort for self-edit before admin approval
        }
    }

    suspend fun recordLastLogin() {
        val uid = auth.currentUser?.uid ?: return
        try {
            val userRef = db.collection("users").document(uid)
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (_: Exception) {
            // Non-blocking telemetry
        }
    }

    suspend fun updateUserThemeMode(themeMode: String): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "users/${auth.currentUser?.uid}") {
            val uid = currentUidOrThrow()
            db.collection("users").document(uid).update(
                mapOf(
                    "themeMode" to themeMode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    // --- Atomic Shared Progress Update (ALL REMARKS OPTIONAL) ---

    suspend fun updateTaskProgress(
        task: TaskItem,
        actor: UserProfile,
        newProgress: Int,
        newStatus: TaskStatus,
        newRag: RagStatus,
        workCompleted: String,
        outstandingWork: String,
        progressRemarks: String,
        nextAction: String,
        supportingEvidenceNote: String
    ): Result<Unit> = runFirestoreWrite(OperationType.UPDATE, "tasks/${task.taskId}") {
        val uid = currentUidOrThrow()
        val safeProgress = newProgress.coerceIn(0, 100)
        // Officers reporting 100% NEVER auto-set official status to COMPLETED
        val effectiveStatus = if (!actor.isSuperAdmin && newStatus == TaskStatus.COMPLETED) {
            if (task.statusEnum == TaskStatus.COMPLETED) TaskStatus.IN_PROGRESS else task.statusEnum
        } else {
            newStatus
        }
        val officerReportedDone = if (effectiveStatus == TaskStatus.COMPLETED) {
            false
        } else {
            safeProgress == 100
        }

        val taskRef = db.collection("tasks").document(task.taskId)
        val historyRef = db.collection("progressHistory").document()

        var prevProgress = task.progressInt
        var prevStatus = task.status
        var nextVersion = task.version + 1L

        db.runTransaction { tx ->
            val snap = tx.get(taskRef)
            val currentVersion = snap.getLong("version") ?: 1L
            if (currentVersion != task.version) {
                throw IllegalStateException("VERSION_CONFLICT")
            }
            prevProgress = (snap.getLong("progressPercentage") ?: 0L).toInt()
            prevStatus = snap.getString("status") ?: TaskStatus.NOT_STARTED.name
            nextVersion = currentVersion + 1L

            val taskUpdates = mutableMapOf<String, Any>(
                "progressPercentage" to safeProgress.toLong(),
                "status" to effectiveStatus.name,
                "ragStatus" to newRag.name,
                "officerReportedComplete" to officerReportedDone,
                "version" to nextVersion,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (actor.isSuperAdmin && effectiveStatus == TaskStatus.COMPLETED) {
                taskUpdates["completionByUid"] = uid
                taskUpdates["completionByName"] = actor.fullName
                taskUpdates["completionByAbbr"] = actor.appointmentAbbr
                taskUpdates["completionRemarks"] = progressRemarks.trim().take(1000)
                taskUpdates["completedAt"] = FieldValue.serverTimestamp()
            }
            tx.update(taskRef, taskUpdates)

            val historyPayload = mutableMapOf<String, Any>(
                "taskId" to task.taskId,
                "previousProgress" to prevProgress.toLong(),
                "newProgress" to safeProgress.toLong(),
                "previousStatus" to prevStatus,
                "newStatus" to effectiveStatus.name,
                "updatedByUid" to uid,
                "updatedByName" to actor.fullName,
                "updatedByAppointment" to actor.appointmentAbbr,
                "entryType" to if (actor.isSuperAdmin && effectiveStatus == TaskStatus.COMPLETED) "OFFICIAL_COMPLETION" else "PROGRESS",
                "versionAtWrite" to nextVersion,
                "createdAt" to FieldValue.serverTimestamp()
            )
            workCompleted.trim().takeIf { it.isNotEmpty() }?.let { historyPayload["workCompleted"] = it.take(2000) }
            outstandingWork.trim().takeIf { it.isNotEmpty() }?.let { historyPayload["outstandingWork"] = it.take(2000) }
            progressRemarks.trim().takeIf { it.isNotEmpty() }?.let { historyPayload["progressRemarks"] = it.take(2000) }
            nextAction.trim().takeIf { it.isNotEmpty() }?.let { historyPayload["nextAction"] = it.take(2000) }
            supportingEvidenceNote.trim().takeIf { it.isNotEmpty() }?.let { historyPayload["supportingEvidenceNote"] = it.take(1000) }

            tx.set(historyRef, historyPayload)
        }.await()

        writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = task.taskId,
            actionType = "PROGRESS_UPDATE",
            previousValue = "$prevProgress% / $prevStatus",
            newValue = "$safeProgress% / ${effectiveStatus.name}",
            referenceInfo = if (officerReportedDone && !actor.isSuperAdmin) "Officer-reported 100% (pending official verification)" else "Shared task progress updated"
        )

        notifyTaskParticipants(
            task = task,
            actor = actor,
            activityType = if (officerReportedDone && !actor.isSuperAdmin) "REPORTED_100" else "PROGRESS_UPDATE",
            previousProgress = prevProgress,
            newProgress = safeProgress,
            summary = if (officerReportedDone && !actor.isSuperAdmin)
                "${actor.appointmentAbbr} reported 100% — awaiting official DGGO/PSO verification"
            else
                "Progress updated from $prevProgress% to $safeProgress% (${effectiveStatus.label})"
        )
    }

    // --- Separate Feedback (Never changes progress or status) ---

    suspend fun submitFeedback(
        task: TaskItem,
        actor: UserProfile,
        text: String
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "feedback") {
        val uid = currentUidOrThrow()
        val trimmed = text.trim()
        require(trimmed.isNotEmpty()) { "Feedback text cannot be empty." }
        val payload = mapOf<String, Any>(
            "taskId" to task.taskId,
            "text" to trimmed.take(2000),
            "submittedByUid" to uid,
            "submittedByName" to actor.fullName,
            "submittedByAppointment" to actor.appointmentAbbr,
            "createdAt" to FieldValue.serverTimestamp()
        )
        db.collection("feedback").document().set(payload).await()
        writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = task.taskId,
            actionType = "FEEDBACK_SUBMITTED",
            previousValue = "",
            newValue = trimmed.take(200),
            referenceInfo = "Task feedback recorded"
        )
        notifyTaskParticipants(
            task = task,
            actor = actor,
            activityType = "FEEDBACK",
            previousProgress = null,
            newProgress = null,
            summary = "Submitted feedback on ${task.taskId}: ${trimmed.take(80)}"
        )
    }

    // --- Deadline Extension Request ---

    suspend fun requestDeadlineExtension(
        task: TaskItem,
        actor: UserProfile,
        requestedTargetDate: String,
        reason: String,
        outstandingWork: String,
        proposedPlan: String
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "deadlineExtensions") {
        val uid = currentUidOrThrow()
        require(requestedTargetDate.trim().length >= 4) { "Please enter a valid requested target date (YYYY-MM-DD)." }
        require(reason.trim().length >= 2) { "Reason for extension is required." }

        val currentTarget = task.activeTargetDate.ifBlank { task.originalTargetDate }
        val payload = mutableMapOf<String, Any>(
            "taskId" to task.taskId,
            "currentTargetDate" to currentTarget,
            "requestedTargetDate" to requestedTargetDate.trim().take(20),
            "reason" to reason.trim().take(1500),
            "requestedByUid" to uid,
            "requestedByName" to actor.fullName,
            "requestedByAppointment" to actor.appointmentAbbr,
            "status" to ExtensionStatus.PENDING.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        outstandingWork.trim().takeIf { it.isNotEmpty() }?.let { payload["outstandingWork"] = it.take(1500) }
        proposedPlan.trim().takeIf { it.isNotEmpty() }?.let { payload["proposedPlan"] = it.take(1500) }

        db.collection("deadlineExtensions").document().set(payload).await()
        writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = task.taskId,
            actionType = "EXTENSION_REQUESTED",
            previousValue = currentTarget,
            newValue = requestedTargetDate.trim(),
            referenceInfo = reason.trim().take(300)
        )
        notifyTaskParticipants(
            task = task,
            actor = actor,
            activityType = "EXTENSION_REQUEST",
            previousProgress = null,
            newProgress = null,
            summary = "Requested extension to ${requestedTargetDate.trim()}"
        )
    }

    // --- Supporting Document Metadata Record ---

    suspend fun recordUploadedDocument(
        taskId: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        category: String,
        storageNote: String,
        actor: UserProfile
    ): Result<Unit> = runFirestoreWrite(OperationType.CREATE, "uploadedDocuments") {
        val uid = currentUidOrThrow()
        val payload = mapOf<String, Any>(
            "taskId" to taskId,
            "fileName" to fileName.trim().take(240),
            "mimeType" to mimeType.take(120),
            "sizeBytes" to sizeBytes.coerceIn(0L, 100_000_000L),
            "category" to category,
            "storageNote" to storageNote.take(500),
            "uploadedByUid" to uid,
            "uploadedByName" to actor.fullName,
            "createdAt" to FieldValue.serverTimestamp()
        )
        db.collection("uploadedDocuments").document().set(payload).await()
        writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = taskId,
            actionType = "DOCUMENT_ATTACHED",
            previousValue = "",
            newValue = fileName.take(200),
            referenceInfo = storageNote.take(200)
        )
    }

    // --- Notifications ---

    suspend fun markNotificationRead(notificationId: String): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "notifications/$notificationId") {
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "readFlag" to true,
                    "readAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun markAllNotificationsRead(notifications: List<AppNotification>): Result<Unit> =
        runFirestoreWrite(OperationType.UPDATE, "notifications") {
            val unread = notifications.filter { !it.readFlag && it.docId.isNotBlank() }
            if (unread.isEmpty()) return@runFirestoreWrite
            val batch = db.batch()
            unread.take(400).forEach { n ->
                batch.update(
                    db.collection("notifications").document(n.docId),
                    mapOf(
                        "readFlag" to true,
                        "readAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }

    internal suspend fun notifyTaskParticipants(
        task: TaskItem,
        actor: UserProfile,
        activityType: String,
        previousProgress: Int?,
        newProgress: Int?,
        summary: String
    ) {
        if (!actor.isSuperAdmin) return // Non-admin clients cannot list all users; admins fan out directly
        val usersSnap = db.collection("users").get().await()
        val recipients = usersSnap.toObjects(UserProfile::class.java)
            .filter { u ->
                u.userId != actor.userId &&
                    u.isActiveApproved &&
                    (u.roleEnum == UserRole.SUPER_ADMIN ||
                        u.appointmentId in task.assignedAppointmentIds ||
                        u.userId in task.supportingOfficerIds)
            }
            .distinctBy { it.userId }
        if (recipients.isEmpty()) return
        val batch = db.batch()
        recipients.take(100).forEach { recipient ->
            val ref = db.collection("notifications").document()
            val payload = mutableMapOf<String, Any>(
                "recipientUid" to recipient.userId,
                "taskId" to task.taskId,
                "taskTitle" to task.title.take(240),
                "actorUid" to actor.userId,
                "actorName" to actor.fullName.take(120),
                "actorAppointment" to actor.appointmentAbbr.take(40),
                "activityType" to activityType.take(60),
                "summary" to summary.take(600),
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (previousProgress != null) payload["previousProgress"] = previousProgress.toLong()
            if (newProgress != null) payload["newProgress"] = newProgress.toLong()
            batch.set(ref, payload)
        }
        batch.commit().await()
    }

    internal suspend fun writeAuditLog(
        actorUid: String,
        actorName: String,
        actorEmail: String,
        actorAppointment: String,
        taskId: String,
        actionType: String,
        previousValue: String,
        newValue: String,
        referenceInfo: String
    ) {
        val payload = mapOf<String, Any>(
            "userId" to actorUid,
            "fullName" to actorName.ifBlank { "Officer" }.take(120),
            "email" to actorEmail.take(160),
            "appointment" to actorAppointment.take(40),
            "taskId" to taskId.take(64),
            "actionType" to actionType.take(80),
            "previousValue" to previousValue.take(1000),
            "newValue" to newValue.take(1000),
            "referenceInfo" to referenceInfo.take(1000),
            "createdAt" to FieldValue.serverTimestamp()
        )
        db.collection("auditLogs").document().set(payload).await()
    }

    internal suspend inline fun runFirestoreWrite(
        op: OperationType,
        path: String,
        block: () -> Unit
    ): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }
}
