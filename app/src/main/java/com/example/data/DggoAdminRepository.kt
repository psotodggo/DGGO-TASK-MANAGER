package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DggoAdminRepository(private val base: DggoRepository) {
    private val db: FirebaseFirestore get() = base.db

    // --- Admin Streams ---

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy({ it.approvalEnum.ordinal }, { it.fullName.lowercase() }))
            }

    fun observeAuditLogs(): Flow<List<AuditLog>> =
        db.collection("auditLogs")
            .snapshots()
            .map { snap ->
                snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(250)
            }

    fun observeImportBatches(): Flow<List<ImportBatch>> =
        db.collection("importBatches")
            .snapshots()
            .map { snap ->
                snap.toObjects(ImportBatch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeRegistrationApplications(): Flow<List<RegistrationApplication>> =
        db.collection("registrationApplications")
            .snapshots()
            .map { snap ->
                snap.toObjects(RegistrationApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeUserDeletionRequests(): Flow<List<UserDeletionRequest>> =
        db.collection("userDeletionRequests")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserDeletionRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeDeletedAccountRecords(): Flow<List<DeletedAccountRecord>> =
        db.collection("deletedAccountRecords")
            .snapshots()
            .map { snap ->
                snap.toObjects(DeletedAccountRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    // --- Idempotent Official Seed (14 Appointments, 8 KRAs, 107 Verbatim PDF Tasks) ---

    suspend fun seedOfficialDggoData(admin: UserProfile): Result<String> = try {
        val uid = base.currentUidOrThrow()
        val settingsRef = db.collection("applicationSettings").document("global")
        val existingSettings = settingsRef.get().await()
        val alreadySeeded = existingSettings.getBoolean("seededOfficialData") == true

        // 1. Seed official appointments (idempotent, single read)
        val existingApptIds = db.collection("appointments").get().await().documents.map { it.id }.toSet()
        val apptBatch = db.batch()
        var apptAdded = 0
        OfficialKraSeedData.appointments.forEach { a ->
            if (a.id !in existingApptIds) {
                apptBatch.set(
                    db.collection("appointments").document(a.id), mapOf(
                        "name" to a.name,
                        "abbreviation" to a.abbreviation,
                        "category" to a.category.name,
                        "sortOrder" to a.sortOrder,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                apptAdded++
            }
        }
        if (apptAdded > 0) apptBatch.commit().await()

        // 2. Seed official KRA 1–8 definitions (idempotent, single read)
        val existingKraIds = db.collection("kras").get().await().documents.map { it.id }.toSet()
        val kraBatch = db.batch()
        var kraAdded = 0
        OfficialKraSeedData.kras.forEach { k ->
            if (k.id !in existingKraIds) {
                kraBatch.set(
                    db.collection("kras").document(k.id), mapOf(
                        "kraNumber" to k.kraNumber,
                        "code" to k.code,
                        "title" to k.title,
                        "focusDescription" to k.focusDescription,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                kraAdded++
            }
        }
        if (kraAdded > 0) kraBatch.commit().await()

        var insertedTasks = 0
        if (!alreadySeeded) {
            val existingTaskIds = db.collection("tasks").get().await().documents.map { it.id }.toSet()
            val today = currentIsoDate()
            val toInsert = OfficialKraSeedData.tasks.filter { it.taskId !in existingTaskIds }
            for (chunk in toInsert.chunked(35)) {
                val batch = db.batch()
                for (st in chunk) {
                    batch.set(
                        db.collection("tasks").document(st.taskId), mapOf(
                            "taskId" to st.taskId,
                            "kraId" to st.kraId,
                            "title" to st.shortTitle,
                            "description" to st.description,
                            "assignedAppointmentIds" to st.assignedIds,
                            "supportingOfficerIds" to emptyList<String>(),
                            "dateAssigned" to today,
                            "originalTargetDate" to "",
                            "activeTargetDate" to "",
                            "priority" to TaskPriority.MEDIUM.name,
                            "expectedOutput" to "",
                            "evidenceRequired" to "",
                            "remarksInstructions" to st.remarks,
                            "progressPercentage" to 0L,
                            "status" to TaskStatus.NOT_STARTED.name,
                            "ragStatus" to RagStatus.GREEN.name,
                            "archived" to false,
                            "officerReportedComplete" to false,
                            "version" to 1L,
                            "createdBy" to uid,
                            "updatedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    insertedTasks++
                }
                batch.commit().await()
            }

            // Initialize sequential counter to 108 so new tasks continue at TSK-108+
            val counterRef = db.collection("counters").document("tasks")
            val counterSnap = counterRef.get().await()
            val currentNext = counterSnap.getLong("nextValue") ?: 1L
            if (currentNext < 108L) {
                counterRef.set(
                    mapOf(
                        "nextValue" to 108L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        // Write global settings document
        val prevNotes = existingSettings.getString("notes") ?: ""
        val prevApk = existingSettings.getString("apkDownloadUrl") ?: ""
        val prevWeb = existingSettings.getString("webAppUrl") ?: ""
        settingsRef.set(
            mapOf(
                "appName" to "DGGO Task Manager",
                "orgName" to "Directorate of Ground Operations",
                "releaseVersion" to "1.0.0",
                "releaseDate" to "2026-12-27",
                "apkDownloadUrl" to prevApk,
                "webAppUrl" to prevWeb,
                "notes" to prevNotes.ifBlank { "Official 8 KRAs and 107 tasks imported verbatim from KRA_91ef98a0.pdf." },
                "seededOfficialData" to true,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "OFFICIAL_DATA_SEED",
            previousValue = if (alreadySeeded) "Already seeded" else "Empty",
            newValue = "14 Appointments, 8 KRAs, $insertedTasks tasks added",
            referenceInfo = "Source: KRA_91ef98a0.pdf (TSK-1 to TSK-107)"
        )

        val msg = if (alreadySeeded) {
            "Official appointments and KRAs verified (107 tasks already imported)."
        } else {
            "Imported 14 appointments, 8 KRAs, and $insertedTasks official tasks (TSK-1 to TSK-107)."
        }
        Result.success(msg)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "officialSeed")
        Result.failure(e)
    }

    // --- Atomic TSK-N Task Creation ---

    suspend fun createTask(
        admin: UserProfile,
        kraId: String,
        title: String,
        description: String,
        assignedAppointmentIds: List<String>,
        dateAssigned: String,
        originalTargetDate: String,
        priority: TaskPriority,
        expectedOutput: String,
        evidenceRequired: String,
        remarksInstructions: String
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        require(title.trim().length >= 2) { "Task Title must be at least 2 characters." }
        require(description.trim().length >= 2) { "Original Task Description is required." }

        val counterRef = db.collection("counters").document("tasks")
        var generatedTaskId = ""

        db.runTransaction { tx ->
            val counterSnap = tx.get(counterRef)
            val nextNumber = counterSnap.getLong("nextValue") ?: 1L
            generatedTaskId = "TSK-$nextNumber"

            if (counterSnap.exists()) {
                tx.update(
                    counterRef, mapOf(
                        "nextValue" to (nextNumber + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.set(
                    counterRef, mapOf(
                        "nextValue" to (nextNumber + 1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val taskRef = db.collection("tasks").document(generatedTaskId)
            tx.set(
                taskRef, mapOf(
                    "taskId" to generatedTaskId,
                    "kraId" to kraId,
                    "title" to title.trim().take(240),
                    "description" to description.trim().take(4000),
                    "assignedAppointmentIds" to assignedAppointmentIds.distinct().take(25),
                    "supportingOfficerIds" to emptyList<String>(),
                    "dateAssigned" to dateAssigned.ifBlank { currentIsoDate() }.take(20),
                    "originalTargetDate" to originalTargetDate.trim().take(20),
                    "activeTargetDate" to originalTargetDate.trim().take(20),
                    "priority" to priority.name,
                    "expectedOutput" to expectedOutput.trim().take(1000),
                    "evidenceRequired" to evidenceRequired.trim().take(1000),
                    "remarksInstructions" to remarksInstructions.trim().take(2000),
                    "progressPercentage" to 0L,
                    "status" to TaskStatus.NOT_STARTED.name,
                    "ragStatus" to RagStatus.GREEN.name,
                    "archived" to false,
                    "officerReportedComplete" to false,
                    "version" to 1L,
                    "createdBy" to uid,
                    "updatedBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val historyRef = db.collection("progressHistory").document()
            tx.set(
                historyRef, mapOf(
                    "taskId" to generatedTaskId,
                    "previousProgress" to 0L,
                    "newProgress" to 0L,
                    "previousStatus" to TaskStatus.NOT_STARTED.name,
                    "newStatus" to TaskStatus.NOT_STARTED.name,
                    "updatedByUid" to uid,
                    "updatedByName" to admin.fullName,
                    "updatedByAppointment" to admin.appointmentAbbr,
                    "entryType" to "CREATED",
                    "versionAtWrite" to 1L,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = generatedTaskId,
            actionType = "TASK_CREATED",
            previousValue = "",
            newValue = title.trim().take(200),
            referenceInfo = "Assigned to: ${assignedAppointmentIds.joinToString(", ")}"
        )

        val stubTask = TaskItem(
            taskId = generatedTaskId,
            title = title.trim(),
            assignedAppointmentIds = assignedAppointmentIds
        )
        base.notifyTaskParticipants(
            task = stubTask,
            actor = admin,
            activityType = "TASK_ASSIGNED",
            previousProgress = null,
            newProgress = 0,
            summary = "New task $generatedTaskId assigned"
        )
        Result.success(generatedTaskId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "tasks")
        Result.failure(e)
    }

    // --- Edit Existing Task (Admin Only) ---

    suspend fun updateTaskDetails(
        task: TaskItem,
        admin: UserProfile,
        kraId: String,
        title: String,
        description: String,
        assignedAppointmentIds: List<String>,
        originalTargetDate: String,
        priority: TaskPriority,
        expectedOutput: String,
        evidenceRequired: String,
        remarksInstructions: String
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "tasks/${task.taskId}") {
        val uid = base.currentUidOrThrow()
        val taskRef = db.collection("tasks").document(task.taskId)
        val preservedOriginal = task.originalTargetDate.ifBlank { originalTargetDate.trim() }
        val activeDate = task.activeTargetDate.ifBlank { originalTargetDate.trim() }

        db.runTransaction { tx ->
            val snap = tx.get(taskRef)
            val currentVersion = snap.getLong("version") ?: 1L
            tx.update(
                taskRef, mapOf(
                    "kraId" to kraId,
                    "title" to title.trim().take(240),
                    "description" to description.trim().take(4000),
                    "assignedAppointmentIds" to assignedAppointmentIds.distinct().take(25),
                    "originalTargetDate" to preservedOriginal.take(20),
                    "activeTargetDate" to activeDate.take(20),
                    "priority" to priority.name,
                    "expectedOutput" to expectedOutput.trim().take(1000),
                    "evidenceRequired" to evidenceRequired.trim().take(1000),
                    "remarksInstructions" to remarksInstructions.trim().take(2000),
                    "version" to (currentVersion + 1L),
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = task.taskId,
            actionType = "TASK_EDITED",
            previousValue = task.title,
            newValue = title.trim().take(200),
            referenceInfo = "Updated task metadata/assignments"
        )
    }

    // --- Official Completion Authority (DGGO & PSO ONLY) ---

    suspend fun officiallyCompleteTask(
        task: TaskItem,
        admin: UserProfile,
        remarks: String
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "tasks/${task.taskId}") {
        val uid = base.currentUidOrThrow()
        val taskRef = db.collection("tasks").document(task.taskId)
        val historyRef = db.collection("progressHistory").document()
        val prevProgress = task.progressInt
        val prevStatus = task.status

        db.runTransaction { tx ->
            val snap = tx.get(taskRef)
            val currentVersion = snap.getLong("version") ?: 1L
            val nextVersion = currentVersion + 1L
            tx.update(
                taskRef, mapOf(
                    "progressPercentage" to 100L,
                    "status" to TaskStatus.COMPLETED.name,
                    "ragStatus" to RagStatus.GREEN.name,
                    "officerReportedComplete" to false,
                    "completionByUid" to uid,
                    "completionByName" to admin.fullName,
                    "completionByAbbr" to admin.appointmentAbbr,
                    "completionRemarks" to remarks.trim().take(1000),
                    "completedAt" to FieldValue.serverTimestamp(),
                    "version" to nextVersion,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val hist = mutableMapOf<String, Any>(
                "taskId" to task.taskId,
                "previousProgress" to prevProgress.toLong(),
                "newProgress" to 100L,
                "previousStatus" to prevStatus,
                "newStatus" to TaskStatus.COMPLETED.name,
                "updatedByUid" to uid,
                "updatedByName" to admin.fullName,
                "updatedByAppointment" to admin.appointmentAbbr,
                "entryType" to "OFFICIAL_COMPLETION",
                "versionAtWrite" to nextVersion,
                "createdAt" to FieldValue.serverTimestamp()
            )
            remarks.trim().takeIf { it.isNotEmpty() }?.let { hist["progressRemarks"] = it.take(2000) }
            tx.set(historyRef, hist)
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = task.taskId,
            actionType = "OFFICIAL_COMPLETION",
            previousValue = "$prevProgress% / $prevStatus",
            newValue = "100% / COMPLETED",
            referenceInfo = remarks.trim().ifBlank { "Officially verified and completed by ${admin.appointmentAbbr}" }
        )
        base.notifyTaskParticipants(
            task = task,
            actor = admin,
            activityType = "OFFICIAL_COMPLETION",
            previousProgress = prevProgress,
            newProgress = 100,
            summary = "Officially marked COMPLETED by ${admin.appointmentAbbr}"
        )
    }

    // --- Reopen Completed Task (Preserves Previous Completion History) ---

    suspend fun reopenTask(
        task: TaskItem,
        admin: UserProfile,
        newStatus: TaskStatus,
        newProgress: Int,
        remarks: String
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "tasks/${task.taskId}") {
        val uid = base.currentUidOrThrow()
        val taskRef = db.collection("tasks").document(task.taskId)
        val historyRef = db.collection("progressHistory").document()
        val safeProgress = newProgress.coerceIn(0, 99)

        db.runTransaction { tx ->
            val snap = tx.get(taskRef)
            val currentVersion = snap.getLong("version") ?: 1L
            val nextVersion = currentVersion + 1L
            tx.update(
                taskRef, mapOf(
                    "status" to newStatus.name,
                    "progressPercentage" to safeProgress.toLong(),
                    "officerReportedComplete" to false,
                    "version" to nextVersion,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val hist = mutableMapOf<String, Any>(
                "taskId" to task.taskId,
                "previousProgress" to task.progressPercentage,
                "newProgress" to safeProgress.toLong(),
                "previousStatus" to task.status,
                "newStatus" to newStatus.name,
                "updatedByUid" to uid,
                "updatedByName" to admin.fullName,
                "updatedByAppointment" to admin.appointmentAbbr,
                "entryType" to "REOPENED",
                "versionAtWrite" to nextVersion,
                "createdAt" to FieldValue.serverTimestamp()
            )
            remarks.trim().takeIf { it.isNotEmpty() }?.let { hist["progressRemarks"] = it.take(2000) }
            tx.set(historyRef, hist)
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = task.taskId,
            actionType = "TASK_REOPENED",
            previousValue = "${task.progressInt}% / COMPLETED",
            newValue = "$safeProgress% / ${newStatus.name}",
            referenceInfo = remarks.trim().ifBlank { "Task reopened by ${admin.appointmentAbbr}" }
        )
        base.notifyTaskParticipants(
            task = task,
            actor = admin,
            activityType = "TASK_REOPENED",
            previousProgress = task.progressInt,
            newProgress = safeProgress,
            summary = "Task reopened by ${admin.appointmentAbbr} ($safeProgress%)"
        )
    }

    // --- Deadline Extension Decision (Original Target Date Permanently Preserved) ---

    suspend fun decideExtension(
        extension: DeadlineExtension,
        task: TaskItem?,
        admin: UserProfile,
        decision: ExtensionStatus,
        decisionRemarks: String
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "deadlineExtensions/${extension.docId}") {
        val uid = base.currentUidOrThrow()
        val extRef = db.collection("deadlineExtensions").document(extension.docId)

        db.runTransaction { tx ->
            if (decision == ExtensionStatus.APPROVED) {
                val taskRef = db.collection("tasks").document(extension.taskId)
                val taskSnap = tx.get(taskRef)
                val currentVersion = taskSnap.getLong("version") ?: 1L
                tx.update(
                    taskRef, mapOf(
                        "activeTargetDate" to extension.requestedTargetDate,
                        "version" to (currentVersion + 1L),
                        "updatedBy" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.update(
                extRef, mapOf(
                    "status" to decision.name,
                    "decisionByUid" to uid,
                    "decisionByName" to admin.fullName,
                    "decisionByAbbr" to admin.appointmentAbbr,
                    "decisionRemarks" to decisionRemarks.trim().take(1500),
                    "decidedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = extension.taskId,
            actionType = "EXTENSION_${decision.name}",
            previousValue = extension.currentTargetDate,
            newValue = extension.requestedTargetDate,
            referenceInfo = decisionRemarks.trim().ifBlank { "Decision by ${admin.appointmentAbbr}" }
        )
        if (task != null) {
            base.notifyTaskParticipants(
                task = task,
                actor = admin,
                activityType = "EXTENSION_${decision.name}",
                previousProgress = null,
                newProgress = null,
                summary = "Deadline extension ${decision.label} (${extension.requestedTargetDate})"
            )
        }
    }

    // --- User Approval, Lifecycle, Deactivation, Removal & Safe Deletion ---

    internal suspend fun syncUserDirectoryEntry(
        userId: String,
        fullName: String,
        email: String,
        appointmentId: String,
        appointmentAbbr: String,
        role: UserRole,
        active: Boolean
    ) {
        db.collection("userDirectory").document(userId).set(
            mapOf(
                "userId" to userId,
                "fullName" to fullName.trim().ifBlank { "Officer" }.take(120),
                "email" to email.trim().take(160),
                "appointmentId" to appointmentId.take(64),
                "appointmentAbbr" to appointmentAbbr.take(40),
                "role" to role.name,
                "active" to active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun syncAllUsersToDirectory(): Result<Int> = try {
        val users = db.collection("users").get().await().toObjects(UserProfile::class.java)
        if (users.isEmpty()) return Result.success(0)
        var synced = 0
        users.chunked(200).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { u ->
                if (u.userId.isNotBlank()) {
                    batch.set(
                        db.collection("userDirectory").document(u.userId),
                        mapOf(
                            "userId" to u.userId,
                            "fullName" to u.fullName.ifBlank { "Officer" }.take(120),
                            "email" to u.email.take(160),
                            "appointmentId" to u.appointmentId.take(64),
                            "appointmentAbbr" to u.appointmentAbbr.take(40),
                            "role" to u.roleEnum.name,
                            "active" to u.isActiveApproved,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    synced++
                }
            }
            batch.commit().await()
        }
        Result.success(synced)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "userDirectory")
        Result.failure(e)
    }

    suspend fun updateUserAccess(
        target: UserProfile,
        admin: UserProfile,
        newStatus: ApprovalStatus,
        newRole: UserRole,
        newAppointment: Appointment,
        rejectionReason: String = ""
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "users/${target.userId}") {
        val uid = base.currentUidOrThrow()
        require(!(target.userId == uid && newStatus == ApprovalStatus.INACTIVE)) {
            "You cannot deactivate your own administrator account."
        }
        val payload = mutableMapOf<String, Any>(
            "approvalStatus" to newStatus.name,
            "role" to newRole.name,
            "appointmentId" to newAppointment.docId,
            "appointmentAbbr" to newAppointment.abbreviation,
            "removedFromActiveList" to (newStatus == ApprovalStatus.INACTIVE || target.removedFromActiveList && newStatus != ApprovalStatus.APPROVED),
            "approvedBy" to admin.fullName,
            "rejectionReason" to rejectionReason.trim().take(500),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (newStatus == ApprovalStatus.APPROVED) {
            payload["approvedAt"] = FieldValue.serverTimestamp()
            payload["removedFromActiveList"] = false
        }
        db.collection("users").document(target.userId).update(payload).await()
        syncUserDirectoryEntry(
            userId = target.userId,
            fullName = target.fullName,
            email = target.email,
            appointmentId = newAppointment.docId,
            appointmentAbbr = newAppointment.abbreviation,
            role = newRole,
            active = newStatus == ApprovalStatus.APPROVED
        )

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "USER_${newStatus.name}",
            previousValue = "${target.approvalStatus} / ${target.role} / ${target.appointmentAbbr}",
            newValue = "${newStatus.name} / ${newRole.name} / ${newAppointment.abbreviation}",
            referenceInfo = "Target UID: ${target.userId} (${target.fullName}, ${target.email})${if (rejectionReason.isNotBlank()) " · Reason: ${rejectionReason.trim()}" else ""}"
        )

        if (target.userId != uid) {
            db.collection("notifications").document().set(
                mapOf(
                    "recipientUid" to target.userId,
                    "taskId" to "",
                    "taskTitle" to "Account Status",
                    "actorUid" to uid,
                    "actorName" to admin.fullName,
                    "actorAppointment" to admin.appointmentAbbr,
                    "activityType" to "ACCOUNT_${newStatus.name}",
                    "summary" to "Your account status is now ${newStatus.label} (${newRole.label} · ${newAppointment.abbreviation})",
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun approveRegistrationApplication(
        app: RegistrationApplication,
        admin: UserProfile,
        role: UserRole,
        appointment: Appointment,
        allUsers: List<UserProfile>
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        val normalized = app.normalizedEmail.ifBlank { app.email.trim().lowercase() }

        // Prevent duplicate active or inactive account with the same normalized email
        val duplicateAccount = allUsers.firstOrNull { u ->
            u.userId != app.userId &&
                u.email.trim().lowercase() == normalized &&
                u.approvalEnum in listOf(ApprovalStatus.APPROVED, ApprovalStatus.INACTIVE)
        }
        if (duplicateAccount != null) {
            return Result.failure(
                IllegalStateException(
                    "Cannot approve: another ${duplicateAccount.approvalEnum.label} account (${duplicateAccount.fullName}) already uses $normalized."
                )
            )
        }

        val appRef = db.collection("registrationApplications").document(app.docId)
        val userRef = db.collection("users").document(app.userId)

        // Transaction guarantees no concurrent duplicate approval of the same application
        db.runTransaction { tx ->
            val appSnap = tx.get(appRef)
            val currentStatus = appSnap.getString("status") ?: ApprovalStatus.PENDING.name
            if (currentStatus != ApprovalStatus.PENDING.name) {
                throw IllegalStateException("Application is no longer PENDING (current: $currentStatus).")
            }
            tx.update(
                appRef,
                mapOf(
                    "status" to ApprovalStatus.APPROVED.name,
                    "rejectionReason" to "",
                    "reviewedByUid" to uid,
                    "reviewedByName" to admin.fullName.take(120),
                    "reviewedByAbbr" to admin.appointmentAbbr.take(40),
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                userRef,
                mapOf(
                    "fullName" to app.fullName.take(120),
                    "normalizedEmail" to normalized,
                    "appointmentId" to appointment.docId,
                    "appointmentAbbr" to appointment.abbreviation,
                    "contactNumber" to app.contactNumber.take(30),
                    "role" to role.name,
                    "approvalStatus" to ApprovalStatus.APPROVED.name,
                    "removedFromActiveList" to false,
                    "rejectionReason" to "",
                    "approvedBy" to "${admin.fullName} (${admin.appointmentAbbr})",
                    "approvedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        syncUserDirectoryEntry(
            userId = app.userId,
            fullName = app.fullName,
            email = app.email,
            appointmentId = appointment.docId,
            appointmentAbbr = appointment.abbreviation,
            role = role,
            active = true
        )

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "REGISTRATION_APPROVED",
            previousValue = "PENDING (Attempt #${app.attemptNumber})",
            newValue = "APPROVED / ${role.name} / ${appointment.abbreviation}",
            referenceInfo = "Application ID: ${app.docId} · ${app.fullName} (${app.email})"
        )

        db.collection("notifications").document().set(
            mapOf(
                "recipientUid" to app.userId,
                "taskId" to "",
                "taskTitle" to "Registration Approved",
                "actorUid" to uid,
                "actorName" to admin.fullName.take(120),
                "actorAppointment" to admin.appointmentAbbr.take(40),
                "activityType" to "ACCOUNT_APPROVED",
                "eventType" to "SECURITY_ACCOUNT_APPROVED",
                "channelId" to "security_notifications",
                "title" to "Registration Approved",
                "body" to "Your DGGO Task Manager access (${appointment.abbreviation} · ${role.label}) is now active.",
                "summary" to "Registration approved for ${appointment.abbreviation}",
                "deepLink" to "dggo://dashboard",
                "deliveryStatus" to "PENDING",
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        Result.success("${app.fullName} approved as ${role.label} (${appointment.abbreviation}).")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "registrationApplications/${app.docId}")
        Result.failure(e)
    }

    suspend fun rejectRegistrationApplication(
        app: RegistrationApplication,
        admin: UserProfile,
        reason: String
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        val cleanReason = reason.trim().take(500)
        val appRef = db.collection("registrationApplications").document(app.docId)
        val userRef = db.collection("users").document(app.userId)

        db.runTransaction { tx ->
            val appSnap = tx.get(appRef)
            val currentStatus = appSnap.getString("status") ?: ApprovalStatus.PENDING.name
            if (currentStatus != ApprovalStatus.PENDING.name) {
                throw IllegalStateException("Only PENDING applications can be rejected (current: $currentStatus).")
            }
            tx.update(
                appRef,
                mapOf(
                    "status" to ApprovalStatus.REJECTED.name,
                    "rejectionReason" to cleanReason,
                    "reviewedByUid" to uid,
                    "reviewedByName" to admin.fullName.take(120),
                    "reviewedByAbbr" to admin.appointmentAbbr.take(40),
                    "reviewedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                userRef,
                mapOf(
                    "approvalStatus" to ApprovalStatus.REJECTED.name,
                    "previousApprovalStatus" to ApprovalStatus.PENDING.name,
                    "rejectionReason" to cleanReason,
                    "removedFromActiveList" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "REGISTRATION_REJECTED",
            previousValue = "PENDING (Attempt #${app.attemptNumber})",
            newValue = "REJECTED (Re-application permitted)",
            referenceInfo = "Application ID: ${app.docId} · ${app.fullName} (${app.email})${if (cleanReason.isNotBlank()) " · Remarks: $cleanReason" else ""}"
        )

        db.collection("notifications").document().set(
            mapOf(
                "recipientUid" to app.userId,
                "taskId" to "",
                "taskTitle" to "Registration Update",
                "actorUid" to uid,
                "actorName" to admin.fullName.take(120),
                "actorAppointment" to admin.appointmentAbbr.take(40),
                "activityType" to "ACCOUNT_REJECTED",
                "eventType" to "SECURITY_ACCOUNT_REJECTED",
                "channelId" to "security_notifications",
                "title" to "Registration Not Approved",
                "body" to "You may update your details and submit a new registration application.",
                "summary" to "Registration rejected (re-application permitted)${if (cleanReason.isNotBlank()) ": $cleanReason" else ""}",
                "deepLink" to "dggo://notifications",
                "deliveryStatus" to "PENDING",
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        Result.success("Application rejected. ${app.fullName} may correct their details and re-apply.")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "registrationApplications/${app.docId}")
        Result.failure(e)
    }

    suspend fun editUserInformation(
        target: UserProfile,
        admin: UserProfile,
        newFullName: String,
        newContact: String,
        newAppointment: Appointment,
        newRole: UserRole
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "users/${target.userId}") {
        val uid = base.currentUidOrThrow()
        val cleanName = newFullName.trim().take(120)
        require(cleanName.length >= 2) { "Full Name must be at least 2 characters." }
        db.collection("users").document(target.userId).update(
            mapOf(
                "fullName" to cleanName,
                "contactNumber" to newContact.trim().take(30),
                "appointmentId" to newAppointment.docId,
                "appointmentAbbr" to newAppointment.abbreviation,
                "role" to newRole.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        syncUserDirectoryEntry(
            userId = target.userId,
            fullName = cleanName,
            email = target.email,
            appointmentId = newAppointment.docId,
            appointmentAbbr = newAppointment.abbreviation,
            role = newRole,
            active = target.isActiveApproved
        )
        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "USER_EDITED",
            previousValue = "${target.fullName} / ${target.appointmentAbbr} / ${target.role}",
            newValue = "$cleanName / ${newAppointment.abbreviation} / ${newRole.name}",
            referenceInfo = "Target UID: ${target.userId} (${target.email})"
        )
    }

    suspend fun deactivateUser(
        target: UserProfile,
        admin: UserProfile,
        reason: String,
        removeFromActiveList: Boolean,
        allUsers: List<UserProfile>
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        require(target.userId != uid) { "You cannot deactivate your own administrator account." }
        require(!target.email.equals(OfficialKraSeedData.BOOTSTRAP_PSO_EMAIL, ignoreCase = true)) {
            "The primary bootstrap PSO account cannot be deactivated here."
        }
        val prevStatus = if (target.approvalEnum == ApprovalStatus.INACTIVE) {
            target.previousApprovalStatus.ifBlank { ApprovalStatus.APPROVED.name }
        } else {
            target.approvalStatus
        }
        val cleanReason = reason.trim().take(500)
        db.collection("users").document(target.userId).update(
            mapOf(
                "approvalStatus" to ApprovalStatus.INACTIVE.name,
                "previousApprovalStatus" to prevStatus,
                "removedFromActiveList" to removeFromActiveList,
                "deactivationReason" to cleanReason,
                "deactivatedByUid" to uid,
                "deactivatedByName" to admin.fullName.take(120),
                "deactivatedByAbbr" to admin.appointmentAbbr.take(40),
                "deactivatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        syncUserDirectoryEntry(
            userId = target.userId,
            fullName = target.fullName,
            email = target.email,
            appointmentId = target.appointmentId,
            appointmentAbbr = target.appointmentAbbr,
            role = target.roleEnum,
            active = false
        )

        // Check if this appointment now has zero active approved users
        val remainingActiveInAppt = allUsers.count {
            it.userId != target.userId && it.appointmentId == target.appointmentId && it.isActiveApproved
        }
        val vacancyNote = if (remainingActiveInAppt == 0) {
            " WARNING: Appointment ${target.appointmentAbbr} now has no active assigned user."
        } else ""

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = if (removeFromActiveList) "USER_DEACTIVATED_AND_REMOVED" else "USER_DEACTIVATED",
            previousValue = "${target.approvalStatus} / ${target.appointmentAbbr}",
            newValue = "INACTIVE / ${target.appointmentAbbr} (Removed: $removeFromActiveList)",
            referenceInfo = "Target UID: ${target.userId}, Name: ${target.fullName}${if (cleanReason.isNotBlank()) " · Reason: $cleanReason" else ""}$vacancyNote"
        )

        val msg = "${target.fullName} is now INACTIVE${if (removeFromActiveList) " and removed from the active list" else ""}. Historical task records are preserved.$vacancyNote"
        Result.success(msg)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${target.userId}")
        Result.failure(e)
    }

    suspend fun removeUserFromActiveList(
        target: UserProfile,
        admin: UserProfile,
        reason: String,
        allUsers: List<UserProfile>
    ): Result<String> = deactivateUser(
        target = target,
        admin = admin,
        reason = reason.ifBlank { "Removed from active user list by ${admin.appointmentAbbr}" },
        removeFromActiveList = true,
        allUsers = allUsers
    )

    suspend fun reactivateUser(
        target: UserProfile,
        admin: UserProfile,
        reason: String = ""
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        val restoreStatus = target.previousApprovalStatus
            .takeIf { it in listOf(ApprovalStatus.APPROVED.name, ApprovalStatus.PENDING.name, ApprovalStatus.REJECTED.name) }
            ?: ApprovalStatus.APPROVED.name
        val restoredEnum = ApprovalStatus.fromRaw(restoreStatus)

        db.collection("users").document(target.userId).update(
            mapOf(
                "approvalStatus" to restoredEnum.name,
                "removedFromActiveList" to false,
                "reactivatedByUid" to uid,
                "reactivatedByName" to admin.fullName.take(120),
                "reactivatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        syncUserDirectoryEntry(
            userId = target.userId,
            fullName = target.fullName,
            email = target.email,
            appointmentId = target.appointmentId,
            appointmentAbbr = target.appointmentAbbr,
            role = target.roleEnum,
            active = restoredEnum == ApprovalStatus.APPROVED
        )
        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "USER_REACTIVATED",
            previousValue = "INACTIVE / ${target.appointmentAbbr}",
            newValue = "${restoredEnum.name} / ${target.appointmentAbbr}",
            referenceInfo = "Target UID: ${target.userId}, Name: ${target.fullName}${if (reason.isNotBlank()) " · Note: ${reason.trim()}" else ""}"
        )
        Result.success("${target.fullName} reactivated as ${restoredEnum.label}.")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${target.userId}")
        Result.failure(e)
    }

    suspend fun checkUserHistoricalRecords(target: UserProfile): Result<UserRecordCheckResult> = try {
        val uid = target.userId
        val breakdown = mutableListOf<String>()

        val tasksSnap = db.collection("tasks").get().await()
        val taskRefs = tasksSnap.documents.count { doc ->
            val createdBy = doc.getString("createdBy") == uid
            val updatedBy = doc.getString("updatedBy") == uid
            val completionBy = doc.getString("completionByUid") == uid
            val supporting = (doc.get("supportingOfficerIds") as? List<*>)?.contains(uid) == true
            createdBy || updatedBy || completionBy || supporting
        }
        if (taskRefs > 0) breakdown.add("$taskRefs task record(s)")

        val histCount = db.collection("progressHistory").whereEqualTo("updatedByUid", uid).get().await().size()
        if (histCount > 0) breakdown.add("$histCount progress history entries")

        val fbCount = db.collection("feedback").whereEqualTo("submittedByUid", uid).get().await().size()
        if (fbCount > 0) breakdown.add("$fbCount feedback entries")

        val extCount = db.collection("deadlineExtensions").whereEqualTo("requestedByUid", uid).get().await().size()
        if (extCount > 0) breakdown.add("$extCount deadline extension request(s)")

        val docCount = db.collection("uploadedDocuments").whereEqualTo("uploadedByUid", uid).get().await().size()
        if (docCount > 0) breakdown.add("$docCount uploaded document(s)")

        val auditCount = db.collection("auditLogs").whereEqualTo("userId", uid).get().await().size()
        if (auditCount > 0) breakdown.add("$auditCount audit log entries")

        val sentMsgCount = db.collection("messages").whereEqualTo("senderUid", uid).get().await().size()
        if (sentMsgCount > 0) breakdown.add("$sentMsgCount sent message(s)")

        Result.success(
            UserRecordCheckResult(
                userId = uid,
                hasHistoricalRecords = breakdown.isNotEmpty(),
                recordBreakdown = breakdown
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "userRecordCheck")
        Result.failure(e)
    }

    suspend fun permanentlyDeleteUser(
        target: UserProfile,
        admin: UserProfile
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        require(target.userId != uid) { "You cannot permanently delete your own account." }
        require(!target.email.equals(OfficialKraSeedData.BOOTSTRAP_PSO_EMAIL, ignoreCase = true)) {
            "The primary bootstrap PSO account cannot be permanently deleted."
        }
        val check = checkUserHistoricalRecords(target).getOrThrow()
        if (check.hasHistoricalRecords) {
            return Result.failure(
                IllegalStateException(
                    "Permanent deletion blocked to preserve official records: ${check.recordBreakdown.joinToString(", ")}. Use Deactivate & Remove from Active List instead."
                )
            )
        }
        db.collection("users").document(target.userId).delete().await()
        try {
            db.collection("userDirectory").document(target.userId).delete().await()
        } catch (_: Exception) {
            // Directory entry may not exist for never-approved registrations
        }
        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "USER_PERMANENTLY_DELETED",
            previousValue = "${target.approvalStatus} / ${target.role} / ${target.appointmentAbbr}",
            newValue = "DELETED",
            referenceInfo = "Verified zero historical records for ${target.fullName} (${target.email}, UID: ${target.userId})"
        )
        Result.success("Account ${target.fullName} permanently deleted (no historical records existed).")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, "users/${target.userId}")
        Result.failure(e)
    }

    /**
     * Initiates a safeguarded Permanent User Deletion request.
     * - Equal authority for DGGO and PSO (SUPER_ADMIN)
     * - Requires typing exact confirmation text "DELETE"
     * - Blocks self-deletion, bootstrap PSO email, and deleting the LAST available SUPER_ADMIN
     * - Honestly records retained official records vs removed personal data (no false full-erasure claims)
     * - Queues userDeletionRequests/{reqId} for Cloud Function Firebase Auth deletion & email release
     * - Does NOT blacklist the email — the person may register fresh after Auth deletion completes
     */
    suspend fun requestPermanentUserDeletion(
        target: UserProfile,
        admin: UserProfile,
        confirmationText: String,
        checkResult: UserRecordCheckResult,
        allUsers: List<UserProfile>
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        require(confirmationText == "DELETE") { "You must type DELETE in capital letters to confirm." }
        require(target.userId != uid) { "You cannot permanently delete your own administrator account." }
        require(!target.email.equals(OfficialKraSeedData.BOOTSTRAP_PSO_EMAIL, ignoreCase = true)) {
            "The primary bootstrap PSO account cannot be permanently deleted."
        }
        val activeSuperAdmins = allUsers.count { it.isSuperAdmin }
        if (target.isSuperAdmin && activeSuperAdmins <= 1) {
            return Result.failure(
                IllegalStateException("Cannot delete the last remaining active SUPER_ADMIN account.")
            )
        }

        val retainedSummary = if (checkResult.hasHistoricalRecords) {
            "Official records preserved for audit integrity: ${checkResult.recordBreakdown.joinToString(", ")}."
        } else {
            "No official task, progress, feedback, extension, document, audit, or message records found."
        }
        val erasedSummary = "Personal contact number cleared, active directory entry removed, access revoked immediately. Full Firebase Auth account deletion & device token wipe execute via Cloud Function."

        val reqRef = db.collection("userDeletionRequests").document()
        val recRef = db.collection("deletedAccountRecords").document()
        val userRef = db.collection("users").document(target.userId)
        val dirRef = db.collection("userDirectory").document(target.userId)

        val batch = db.batch()
        batch.set(
            reqRef,
            mapOf(
                "targetUserId" to target.userId,
                "targetName" to target.fullName.ifBlank { "Officer" }.take(120),
                "targetEmail" to target.email.take(160),
                "targetAppointmentId" to target.appointmentId.take(64),
                "targetAppointmentAbbr" to target.appointmentAbbr.take(40),
                "confirmationText" to "DELETE",
                "requestedByUid" to uid,
                "requestedByName" to admin.fullName.take(120),
                "requestedByAbbr" to admin.appointmentAbbr.take(40),
                "hasHistoricalRecords" to checkResult.hasHistoricalRecords,
                "recordBreakdown" to checkResult.recordBreakdown.take(30),
                "status" to "PENDING",
                "authDeleted" to false,
                "personalDataRemoved" to true,
                "recordsAnonymized" to checkResult.hasHistoricalRecords,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            recRef,
            mapOf(
                "targetUserId" to target.userId,
                "displayName" to target.fullName.ifBlank { "Deleted Officer" }.take(120),
                "appointmentAbbr" to target.appointmentAbbr.take(40),
                "previousRole" to target.role.take(40),
                "deletedByUid" to uid,
                "deletedByName" to admin.fullName.take(120),
                "deletedByAbbr" to admin.appointmentAbbr.take(40),
                "deletionStatus" to "PENDING_AUTH_DELETION",
                "officialRecordsRetained" to checkResult.hasHistoricalRecords,
                "retainedSummary" to retainedSummary.take(1000),
                "erasedSummary" to erasedSummary.take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            userRef,
            mapOf(
                "approvalStatus" to ApprovalStatus.DELETED.name,
                "previousApprovalStatus" to target.approvalStatus,
                "removedFromActiveList" to true,
                "contactNumber" to "",
                "deactivationReason" to "Permanently deleted by ${admin.appointmentAbbr} (Auth deletion queued)",
                "deactivatedByUid" to uid,
                "deactivatedByName" to admin.fullName.take(120),
                "deactivatedByAbbr" to admin.appointmentAbbr.take(40),
                "deactivatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()

        try {
            dirRef.delete().await()
        } catch (_: Exception) {
            // Directory doc may already be absent for pending/rejected users
        }

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "USER_PERMANENT_DELETE_REQUESTED",
            previousValue = "${target.approvalStatus} / ${target.role} / ${target.appointmentAbbr}",
            newValue = "DELETED (Auth deletion queued)",
            referenceInfo = "UID: ${target.userId} · ${target.fullName} · Official records retained: ${checkResult.hasHistoricalRecords}"
        )

        val msg = "${target.fullName} marked DELETED and access revoked immediately. Full Firebase Auth account deletion & email release for fresh re-registration execute once the Cloud Function runs."
        Result.success(msg)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "userDeletionRequests")
        Result.failure(e)
    }

    // --- Dynamic Appointments & KRA CRUD ---

    suspend fun saveAppointment(
        existingId: String?,
        name: String,
        abbreviation: String,
        category: AppointmentCategory,
        sortOrder: Long,
        active: Boolean,
        admin: UserProfile,
        allExisting: List<Appointment>
    ): Result<Unit> = base.runFirestoreWrite(OperationType.WRITE, "appointments") {
        val uid = base.currentUidOrThrow()
        val cleanName = name.trim()
        val cleanAbbr = abbreviation.trim()
        require(cleanName.length >= 2 && cleanAbbr.isNotEmpty()) { "Name and abbreviation are required." }

        val duplicate = allExisting.any {
            it.docId != existingId &&
                (it.abbreviation.equals(cleanAbbr, ignoreCase = true) || it.name.equals(cleanName, ignoreCase = true))
        }
        require(!duplicate) { "An appointment with this name or abbreviation already exists." }

        if (existingId.isNullOrBlank()) {
            val safeId = cleanAbbr.uppercase().replace(Regex("[^A-Z0-9]+"), "_").trim('_').take(40)
            db.collection("appointments").document(safeId).set(
                mapOf(
                    "name" to cleanName.take(140),
                    "abbreviation" to cleanAbbr.take(40),
                    "category" to category.name,
                    "sortOrder" to sortOrder,
                    "active" to active,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            db.collection("appointments").document(existingId).update(
                mapOf(
                    "name" to cleanName.take(140),
                    "abbreviation" to cleanAbbr.take(40),
                    "category" to category.name,
                    "sortOrder" to sortOrder,
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = if (existingId == null) "APPOINTMENT_ADDED" else "APPOINTMENT_UPDATED",
            previousValue = existingId ?: "",
            newValue = "$cleanAbbr — $cleanName",
            referenceInfo = "Active: $active"
        )
    }

    suspend fun updateKra(
        kra: Kra,
        title: String,
        focusDescription: String,
        admin: UserProfile
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "kras/${kra.docId}") {
        val uid = base.currentUidOrThrow()
        db.collection("kras").document(kra.docId).update(
            mapOf(
                "title" to title.trim().take(200),
                "focusDescription" to focusDescription.trim().take(1000),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        base.writeAuditLog(
            actorUid = uid,
            actorName = admin.fullName,
            actorEmail = admin.email,
            actorAppointment = admin.appointmentAbbr,
            taskId = "",
            actionType = "KRA_UPDATED",
            previousValue = kra.title,
            newValue = title.trim().take(200),
            referenceInfo = kra.code
        )
    }

    // --- Batch Publish Reviewed Import Drafts ---

    suspend fun publishImportDrafts(
        fileName: String,
        fileType: String,
        drafts: List<ExtractedTaskDraft>,
        admin: UserProfile
    ): Result<Int> = try {
        val uid = base.currentUidOrThrow()
        val selected = drafts.filter { it.selected && it.description.isNotBlank() }
        require(selected.isNotEmpty()) { "Select at least one valid task to publish." }

        var published = 0
        for (draft in selected) {
            val res = createTask(
                admin = admin,
                kraId = draft.kraId,
                title = draft.title.ifBlank { draft.description.take(68) },
                description = draft.description,
                assignedAppointmentIds = draft.assignedAppointmentIds,
                dateAssigned = currentIsoDate(),
                originalTargetDate = draft.targetDate,
                priority = draft.priority,
                expectedOutput = "",
                evidenceRequired = "",
                remarksInstructions = draft.remarksInstructions
            )
            if (res.isSuccess) published++
        }

        db.collection("importBatches").document().set(
            mapOf(
                "fileName" to fileName.take(240),
                "fileType" to fileType.take(40),
                "totalExtracted" to drafts.size.toLong(),
                "publishedCount" to published.toLong(),
                "status" to if (published > 0) "PUBLISHED" else "FAILED",
                "uploadedByUid" to uid,
                "uploadedByName" to admin.fullName,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(published)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "importBatches")
        Result.failure(e)
    }

    // --- Application Distribution Settings ---

    suspend fun saveAppSettings(
        current: ApplicationSettings,
        releaseVersion: String,
        releaseDate: String,
        apkDownloadUrl: String,
        webAppUrl: String,
        notes: String,
        admin: UserProfile
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "applicationSettings/global") {
        val uid = base.currentUidOrThrow()
        db.collection("applicationSettings").document("global").set(
            mapOf(
                "appName" to current.appName.ifBlank { "DGGO Task Manager" },
                "orgName" to current.orgName.ifBlank { "Directorate of Ground Operations" },
                "releaseVersion" to releaseVersion.trim().ifBlank { "1.0.0" }.take(40),
                "releaseDate" to releaseDate.trim().take(40),
                "apkDownloadUrl" to apkDownloadUrl.trim().take(500),
                "webAppUrl" to webAppUrl.trim().take(500),
                "notes" to notes.trim().take(1500),
                "seededOfficialData" to current.seededOfficialData,
                "updatedBy" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }
}
