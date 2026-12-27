package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Repository for the Task-Specific Official Instructions feature.
 *
 * Authorization is enforced strictly in firestore.rules, Cloud Functions, AND here:
 * BOTH DGGO ("DGGO") AND PSO ("PSO") with role SUPER_ADMIN and APPROVED active status
 * hold equal authority to issue official task instructions.
 * Ordinary Directors and Staff Officers are strictly denied.
 */
class DggoOfficialInstructionRepository(private val base: DggoRepository) {
    private val db: FirebaseFirestore get() = base.db

    fun observeInstructionsForUser(uid: String, isCommandAdmin: Boolean): Flow<List<TaskOfficialInstruction>> {
        if (isCommandAdmin) {
            return db.collection("taskOfficialInstructions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(TaskOfficialInstruction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
        }
        return db.collection("taskOfficialInstructions")
            .whereArrayContains("recipientUserIds", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(TaskOfficialInstruction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
    }

    fun observeRecipientStatuses(instructionId: String, uid: String, isCommandAdmin: Boolean): Flow<List<InstructionRecipientStatus>> {
        val col = db.collection("taskOfficialInstructions").document(instructionId).collection("recipientStatuses")
        val query = if (isCommandAdmin) col else col.whereEqualTo("recipientUserId", uid)
        return query.snapshots()
            .map { snap ->
                snap.toObjects(InstructionRecipientStatus::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.recipientAppointment }
            }
    }

    fun observeResponses(instructionId: String): Flow<List<InstructionResponse>> =
        db.collection("taskOfficialInstructions").document(instructionId).collection("responses")
            .snapshots()
            .map { snap ->
                snap.toObjects(InstructionResponse::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeBundlesForTask(
        instructions: List<TaskOfficialInstruction>,
        uid: String,
        isCommandAdmin: Boolean
    ): Flow<List<OfficialInstructionBundle>> {
        if (instructions.isEmpty()) return flowOf(emptyList())
        val flows = instructions.map { inst ->
            combine(
                observeRecipientStatuses(inst.docId, uid, isCommandAdmin),
                observeResponses(inst.docId)
            ) { statuses, responses ->
                OfficialInstructionBundle(inst, statuses, responses)
            }
        }
        return combine(flows) { arr -> arr.toList() }
    }

    /**
     * Equal DGGO & PSO command authority: creates ONE normalized official instruction record plus
     * per-recipient status tracking docs (no duplicate instruction body stored per user).
     */
    suspend fun sendOfficialInstruction(
        task: TaskItem,
        kraCode: String,
        commandUser: UserProfile,
        selectedRecipients: List<UserDirectoryEntry>,
        subject: String,
        instructionBody: String,
        attachmentSummary: String
    ): Result<String> = try {
        val uid = base.currentUidOrThrow()
        require(commandUser.isDggoOrPsoCommand) {
            "Only DGGO or PSO (Super Admin) is authorized to send official task instructions."
        }
        val senderAppt = if (commandUser.appointmentId == "PSO") "PSO" else "DGGO"
        val channelId = if (senderAppt == "PSO") "pso_task_instructions" else "dggo_task_instructions"
        val cleanSubject = subject.trim().take(200)
        val cleanBody = instructionBody.trim().take(6000)
        require(cleanSubject.length >= 2) { "Subject must be at least 2 characters." }
        require(cleanBody.length >= 2) { "Official instruction text is required." }

        // Only active officers assigned to this task are eligible
        val validRecipients = selectedRecipients
            .filter {
                it.active &&
                    it.userId.isNotBlank() &&
                    it.userId != uid &&
                    (it.appointmentId in task.assignedAppointmentIds || it.userId in task.supportingOfficerIds)
            }
            .distinctBy { it.userId }
        require(validRecipients.isNotEmpty()) {
            "No active assigned recipients selected for ${task.taskId}."
        }

        val recipientUids = validRecipients.map { it.userId }
        val recipientAppts = validRecipients.map { it.appointmentAbbr }.distinct()

        val instRef = db.collection("taskOfficialInstructions").document()
        val instId = instRef.id

        val batch = db.batch()
        val parentPayload = mutableMapOf<String, Any>(
            "taskId" to task.taskId,
            "taskTitle" to task.title.ifBlank { task.description.take(120) }.take(240),
            "kraCode" to kraCode.take(30),
            "senderUserId" to uid,
            "senderName" to commandUser.fullName.ifBlank { senderAppt }.take(120),
            "senderAppointment" to senderAppt,
            "recipientUserIds" to recipientUids,
            "recipientAppointments" to recipientAppts,
            "subject" to cleanSubject,
            "instructionBody" to cleanBody,
            "status" to "ISSUED",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        attachmentSummary.trim().takeIf { it.isNotEmpty() }?.let {
            parentPayload["attachmentSummary"] = it.take(500)
        }
        batch.set(instRef, parentPayload)

        validRecipients.forEach { rec ->
            val statusRef = instRef.collection("recipientStatuses").document(rec.userId)
            batch.set(
                statusRef,
                mapOf(
                    "instructionId" to instId,
                    "taskId" to task.taskId,
                    "senderUserId" to uid,
                    "recipientUserId" to rec.userId,
                    "recipientName" to rec.fullName.ifBlank { rec.appointmentAbbr }.take(120),
                    "recipientAppointment" to rec.appointmentAbbr.take(40),
                    "isRead" to false,
                    "isAcknowledged" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Safe notification preview without exposing confidential body on lock screen
            val notifRef = db.collection("notifications").document()
            batch.set(
                notifRef,
                mapOf(
                    "recipientUid" to rec.userId,
                    "taskId" to task.taskId,
                    "taskTitle" to task.title.take(240),
                    "actorUid" to uid,
                    "actorName" to commandUser.fullName.ifBlank { senderAppt }.take(120),
                    "actorAppointment" to senderAppt,
                    "activityType" to "OFFICIAL_INSTRUCTION",
                    "eventType" to if (senderAppt == "PSO") "PSO_TASK_INSTRUCTION" else "DGGO_TASK_INSTRUCTION",
                    "channelId" to channelId,
                    "title" to "New Official Instruction from $senderAppt",
                    "body" to "A new instruction has been issued by $senderAppt for Task ${task.taskId}. Tap to view.",
                    "summary" to "Official instruction from $senderAppt for ${task.taskId}: $cleanSubject",
                    "relatedDocumentId" to instId,
                    "deepLink" to "dggo://tasks/${task.taskId}",
                    "deliveryStatus" to "PENDING",
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = commandUser.fullName,
            actorEmail = commandUser.email,
            actorAppointment = senderAppt,
            taskId = task.taskId,
            actionType = "OFFICIAL_INSTRUCTION_SENT",
            previousValue = "",
            newValue = "[$senderAppt] $cleanSubject → ${recipientAppts.joinToString(", ")}",
            referenceInfo = "Instruction ID: $instId · ${validRecipients.size} recipient(s)${if (attachmentSummary.isNotBlank()) " · Attachment: ${attachmentSummary.take(120)}" else ""}"
        )

        Result.success(instId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "taskOfficialInstructions")
        Result.failure(e)
    }

    suspend fun markInstructionRead(
        instruction: TaskOfficialInstruction,
        recipient: UserProfile
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.UPDATE,
        "taskOfficialInstructions/${instruction.docId}/recipientStatuses/${recipient.userId}"
    ) {
        val uid = base.currentUidOrThrow()
        if (recipient.userId != uid || uid !in instruction.recipientUserIds) return@runFirestoreWrite
        db.collection("taskOfficialInstructions")
            .document(instruction.docId)
            .collection("recipientStatuses")
            .document(uid)
            .update(
                mapOf(
                    "isRead" to true,
                    "readAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    suspend fun acknowledgeInstruction(
        instruction: TaskOfficialInstruction,
        recipient: UserProfile,
        commandRecipientUids: List<String> = emptyList()
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.UPDATE,
        "taskOfficialInstructions/${instruction.docId}/recipientStatuses/${recipient.userId}"
    ) {
        val uid = base.currentUidOrThrow()
        require(uid in instruction.recipientUserIds) { "Only assigned recipients can acknowledge this instruction." }
        db.collection("taskOfficialInstructions")
            .document(instruction.docId)
            .collection("recipientStatuses")
            .document(uid)
            .update(
                mapOf(
                    "isRead" to true,
                    "readAt" to FieldValue.serverTimestamp(),
                    "isAcknowledged" to true,
                    "acknowledgedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = recipient.fullName,
            actorEmail = recipient.email,
            actorAppointment = recipient.appointmentAbbr,
            taskId = instruction.taskId,
            actionType = "OFFICIAL_INSTRUCTION_ACKNOWLEDGED",
            previousValue = "UNACKNOWLEDGED",
            newValue = "ACKNOWLEDGED",
            referenceInfo = "Instruction ID: ${instruction.docId} · Subject: ${instruction.subject}"
        )

        val notifyTargets = (listOf(instruction.senderUserId) + commandRecipientUids)
            .filter { it.isNotBlank() && it != uid }
            .distinct()
        if (notifyTargets.isNotEmpty()) {
            val channel = if (instruction.senderAppointment == "PSO") "pso_task_instructions" else "dggo_task_instructions"
            val batch = db.batch()
            notifyTargets.forEach { targetUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientUid" to targetUid,
                        "taskId" to instruction.taskId,
                        "taskTitle" to instruction.taskTitle.take(240),
                        "actorUid" to uid,
                        "actorName" to recipient.fullName.take(120),
                        "actorAppointment" to recipient.appointmentAbbr.take(40),
                        "activityType" to "OFFICIAL_INSTRUCTION_ACK",
                        "eventType" to "OFFICIAL_INSTRUCTION_ACK",
                        "channelId" to channel,
                        "title" to "Instruction Acknowledged: ${instruction.taskId}",
                        "body" to "${recipient.fullName} (${recipient.appointmentAbbr}) acknowledged the ${instruction.senderAppointment} instruction.",
                        "summary" to "${recipient.appointmentAbbr} acknowledged ${instruction.senderAppointment} instruction on ${instruction.taskId}",
                        "relatedDocumentId" to instruction.docId,
                        "deepLink" to "dggo://tasks/${instruction.taskId}",
                        "deliveryStatus" to "PENDING",
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun submitResponse(
        instruction: TaskOfficialInstruction,
        responder: UserProfile,
        body: String,
        commandRecipientUids: List<String> = emptyList()
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.CREATE,
        "taskOfficialInstructions/${instruction.docId}/responses"
    ) {
        val uid = base.currentUidOrThrow()
        val cleanBody = body.trim().take(4000)
        require(cleanBody.isNotEmpty()) { "Response message cannot be empty." }
        require(responder.isDggoOrPsoCommand || uid in instruction.recipientUserIds) {
            "Only DGGO, PSO, or assigned recipients may respond to this official instruction."
        }
        val scopedUids = (listOf(instruction.senderUserId) + commandRecipientUids + instruction.recipientUserIds)
            .filter { it.isNotBlank() }
            .distinct()
        val respRef = db.collection("taskOfficialInstructions")
            .document(instruction.docId)
            .collection("responses")
            .document()

        respRef.set(
            mapOf(
                "instructionId" to instruction.docId,
                "taskId" to instruction.taskId,
                "senderUserId" to uid,
                "senderName" to responder.fullName.ifBlank { responder.appointmentAbbr }.take(120),
                "senderAppointment" to responder.appointmentAbbr.take(40),
                "body" to cleanBody,
                "recipientUserIds" to scopedUids,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = responder.fullName,
            actorEmail = responder.email,
            actorAppointment = responder.appointmentAbbr,
            taskId = instruction.taskId,
            actionType = "OFFICIAL_INSTRUCTION_RESPONSE",
            previousValue = "",
            newValue = cleanBody.take(200),
            referenceInfo = "Instruction ID: ${instruction.docId} · Subject: ${instruction.subject}"
        )

        val notifyTargets = if (responder.isDggoOrPsoCommand) {
            instruction.recipientUserIds.filter { it != uid }
        } else {
            (listOf(instruction.senderUserId) + commandRecipientUids).filter { it.isNotBlank() && it != uid }
        }
        if (notifyTargets.isNotEmpty()) {
            val channel = if (responder.appointmentId == "PSO" || instruction.senderAppointment == "PSO") {
                "pso_task_instructions"
            } else {
                "dggo_task_instructions"
            }
            val batch = db.batch()
            notifyTargets.distinct().forEach { targetUid ->
                batch.set(
                    db.collection("notifications").document(),
                    mapOf(
                        "recipientUid" to targetUid,
                        "taskId" to instruction.taskId,
                        "taskTitle" to instruction.taskTitle.take(240),
                        "actorUid" to uid,
                        "actorName" to responder.fullName.take(120),
                        "actorAppointment" to responder.appointmentAbbr.take(40),
                        "activityType" to "OFFICIAL_INSTRUCTION_REPLY",
                        "eventType" to "FEEDBACK_RESPONSE",
                        "channelId" to channel,
                        "title" to "Official Instruction Reply: ${instruction.taskId}",
                        "body" to "${responder.appointmentAbbr} responded to an official instruction on ${instruction.taskId}.",
                        "summary" to "Reply on ${instruction.senderAppointment} instruction (${instruction.taskId})",
                        "relatedDocumentId" to instruction.docId,
                        "deepLink" to "dggo://tasks/${instruction.taskId}",
                        "deliveryStatus" to "PENDING",
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }
}
