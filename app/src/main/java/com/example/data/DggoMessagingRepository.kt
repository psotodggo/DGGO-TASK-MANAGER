package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val MAX_ATTACHMENT_BYTES = 10_485_760L // 10 MB

class DggoMessagingRepository(private val base: DggoRepository) {
    private val db: FirebaseFirestore get() = base.db

    // --- Real-time Streams (strictly participant-scoped) ---

    fun observeDirectory(): Flow<List<UserDirectoryEntry>> =
        db.collection("userDirectory")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserDirectoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.active }
                    .sortedWith(compareBy({ it.appointmentAbbr }, { it.fullName.lowercase() }))
            }

    fun observeInboxRecipients(uid: String): Flow<List<MessageRecipient>> =
        db.collection("messageRecipients")
            .whereEqualTo("recipientUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageRecipient::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeSentRecipients(uid: String): Flow<List<MessageRecipient>> =
        db.collection("messageRecipients")
            .whereEqualTo("senderUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageRecipient::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeSentMessages(uid: String): Flow<List<MessageRecord>> =
        db.collection("messages")
            .whereEqualTo("senderUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeReceivedMessages(uid: String): Flow<List<MessageRecord>> =
        db.collection("messages")
            .whereArrayContains("recipientUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    // Combined view of ONLY messages where the caller is sender or explicit recipient
    fun observeMyMessages(uid: String): Flow<List<MessageRecord>> = combine(
        observeSentMessages(uid),
        observeReceivedMessages(uid)
    ) { sent, received ->
        (sent + received)
            .distinctBy { it.docId }
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun observeMyConversations(uid: String): Flow<List<Conversation>> =
        db.collection("conversations")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
            }

    fun observeMyAttachments(uid: String): Flow<List<MessageAttachment>> =
        db.collection("messageAttachments")
            .whereArrayContains("allowedUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageAttachment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeMessageNotifications(uid: String): Flow<List<MessageNotification>> =
        db.collection("messageNotifications")
            .whereEqualTo("recipientUid", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }

    fun observeDeletedForMeIds(uid: String): Flow<Set<String>> =
        db.collection("messageUserStates").document(uid)
            .collection("messages")
            .snapshots()
            .map { snap ->
                snap.toObjects(MessageUserState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.deletedForMeFlag }
                    .map { it.messageId }
                    .toSet()
            }

    fun observeConversationStates(uid: String): Flow<Map<String, ConversationUserState>> =
        db.collection("messageUserStates").document(uid)
            .collection("conversations")
            .snapshots()
            .map { snap ->
                snap.toObjects(ConversationUserState::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .associateBy { it.conversationId }
            }

    // --- Send New Message (Direct / Group / Appointment / All-User Announcement) ---

    suspend fun sendMessage(
        sender: UserProfile,
        recipientUids: List<String>,
        targetAppointmentIds: List<String>,
        subject: String,
        body: String,
        messageType: MessageType,
        attachments: List<PendingAttachment> = emptyList(),
        existingConversation: Conversation? = null,
        replyToMessageId: String = ""
    ): Result<String> = try {
        val senderUid = base.currentUidOrThrow()
        val cleanSubject = subject.trim().take(200)
        val cleanBody = body.trim().take(6000)
        require(cleanSubject.isNotEmpty()) { "Message subject is required." }
        require(cleanBody.isNotEmpty()) { "Message body is required." }

        // Exclude sender unless independently allowed; sender never notifies self
        val uniqueRecipients = recipientUids
            .filter { it.isNotBlank() && it != senderUid }
            .distinct()
            .take(199)
        require(uniqueRecipients.isNotEmpty()) { "Please select at least one active recipient." }

        if (messageType == MessageType.ANNOUNCEMENT) {
            require(sender.isSuperAdmin) { "Only DGGO or PSO can send announcements to all users." }
        }
        if (messageType == MessageType.GROUP && existingConversation == null) {
            require(sender.isSuperAdmin) { "Only DGGO or PSO can start new group messages." }
        }

        val validAttachments = attachments.take(10).onEach { att ->
            require(att.sizeBytes in 0L..MAX_ATTACHMENT_BYTES) {
                "Attachment '${att.fileName}' exceeds the 10 MB limit."
            }
        }

        val convRef = if (existingConversation != null && existingConversation.docId.isNotBlank()) {
            db.collection("conversations").document(existingConversation.docId)
        } else {
            db.collection("conversations").document()
        }
        val msgRef = db.collection("messages").document()
        val preview = cleanBody.replace("\n", " ").take(240)
        val participants = (listOf(senderUid) + uniqueRecipients).distinct().take(200)
        val attachmentRefs = validAttachments.map { db.collection("messageAttachments").document() }
        val attachmentIds = attachmentRefs.map { it.id }
        val attachmentSummary = validAttachments.joinToString(", ") { it.fileName }.take(400)

        // Store ONE normalized message record, ONE conversation update, and deterministic recipient + notification docs
        val batch = db.batch()

        if (existingConversation == null) {
            batch.set(
                convRef, mapOf(
                    "subject" to cleanSubject,
                    "messageType" to messageType.name,
                    "participantUids" to participants,
                    "appointmentIds" to targetAppointmentIds.distinct().take(25),
                    "createdByUid" to senderUid,
                    "createdByName" to sender.fullName.take(120),
                    "createdByAppointment" to sender.appointmentAbbr.take(40),
                    "lastMessagePreview" to preview,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "messageCount" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        } else {
            batch.update(
                convRef, mapOf(
                    "lastMessagePreview" to preview,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "messageCount" to (existingConversation.messageCount + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }

        batch.set(
            msgRef, mapOf(
                "conversationId" to convRef.id,
                "senderUid" to senderUid,
                "senderName" to sender.fullName.take(120),
                "senderAppointment" to sender.appointmentAbbr.take(40),
                "recipientUids" to uniqueRecipients,
                "targetAppointmentIds" to targetAppointmentIds.distinct().take(25),
                "subject" to cleanSubject,
                "body" to cleanBody,
                "messageType" to messageType.name,
                "attachmentIds" to attachmentIds,
                "attachmentSummary" to attachmentSummary,
                "replyToMessageId" to replyToMessageId.take(128),
                "createdAt" to FieldValue.serverTimestamp()
            )
        )

        validAttachments.forEachIndexed { idx, att ->
            batch.set(
                attachmentRefs[idx], mapOf(
                    "messageId" to msgRef.id,
                    "conversationId" to convRef.id,
                    "fileName" to att.fileName.trim().take(240),
                    "mimeType" to att.mimeType.take(120),
                    "sizeBytes" to att.sizeBytes,
                    "uploadedByUid" to senderUid,
                    "allowedUids" to participants,
                    "storageNote" to "Metadata saved. Binary file hosting requires enabling Firebase Storage in Firebase Console.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }

        batch.commit().await()

        // Chunk recipient delivery + deduplicated notifications so announcements never exceed 500-op batch limit
        uniqueRecipients.chunked(120).forEach { chunk ->
            val recBatch = db.batch()
            chunk.forEach { recUid ->
                val recDocId = "${msgRef.id}_$recUid"
                recBatch.set(
                    db.collection("messageRecipients").document(recDocId), mapOf(
                        "messageId" to msgRef.id,
                        "conversationId" to convRef.id,
                        "recipientUid" to recUid,
                        "senderUid" to senderUid,
                        "senderName" to sender.fullName.take(120),
                        "senderAppointment" to sender.appointmentAbbr.take(40),
                        "subject" to cleanSubject,
                        "messagePreview" to preview,
                        "messageType" to messageType.name,
                        "deliveryStatus" to DeliveryStatus.DELIVERED.name,
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val notifDocId = "msg_${msgRef.id}_$recUid"
                recBatch.set(
                    db.collection("messageNotifications").document(notifDocId), mapOf(
                        "recipientUid" to recUid,
                        "messageId" to msgRef.id,
                        "conversationId" to convRef.id,
                        "senderUid" to senderUid,
                        "senderName" to sender.fullName.take(120),
                        "senderAppointment" to sender.appointmentAbbr.take(40),
                        "subject" to cleanSubject,
                        "messageType" to messageType.name,
                        "summary" to "${sender.fullName} (${sender.appointmentAbbr}): $cleanSubject".take(400),
                        "readFlag" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            recBatch.commit().await()
        }

        base.writeAuditLog(
            actorUid = senderUid,
            actorName = sender.fullName,
            actorEmail = sender.email,
            actorAppointment = sender.appointmentAbbr,
            taskId = "",
            actionType = "MESSAGE_SENT_${messageType.name}",
            previousValue = "",
            newValue = "${messageType.label} to ${uniqueRecipients.size} recipient(s)",
            referenceInfo = "Subject: ${cleanSubject.take(120)} (msgId=${msgRef.id})"
        )

        Result.success(convRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "messages")
        Result.failure(e)
    }

    // --- Mark Message & Deduplicated Notification as Read ---

    suspend fun markMessageRead(
        messageId: String,
        recipientUid: String
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "messageRecipients/${messageId}_$recipientUid") {
        val batch = db.batch()
        val recRef = db.collection("messageRecipients").document("${messageId}_$recipientUid")
        batch.update(
            recRef, mapOf(
                "readFlag" to true,
                "deliveryStatus" to DeliveryStatus.READ.name,
                "readAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        val notifRef = db.collection("messageNotifications").document("msg_${messageId}_$recipientUid")
        batch.update(
            notifRef, mapOf(
                "readFlag" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
    }

    suspend fun markConversationRead(
        conversationId: String,
        recipientUid: String,
        inboxItems: List<MessageRecipient>
    ): Result<Unit> = base.runFirestoreWrite(OperationType.UPDATE, "messageRecipients") {
        val unread = inboxItems.filter { it.conversationId == conversationId && !it.readFlag && it.recipientUid == recipientUid }
        if (unread.isEmpty()) return@runFirestoreWrite
        val batch = db.batch()
        unread.take(150).forEach { rec ->
            batch.update(
                db.collection("messageRecipients").document("${rec.messageId}_$recipientUid"),
                mapOf(
                    "readFlag" to true,
                    "deliveryStatus" to DeliveryStatus.READ.name,
                    "readAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("messageNotifications").document("msg_${rec.messageId}_$recipientUid"),
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        batch.commit().await()
    }

    suspend fun markMessageNotificationRead(notifId: String): Result<Unit> =
        base.runFirestoreWrite(OperationType.UPDATE, "messageNotifications/$notifId") {
            db.collection("messageNotifications").document(notifId).update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

    suspend fun markAllMessageNotificationsRead(items: List<MessageNotification>): Result<Unit> =
        base.runFirestoreWrite(OperationType.UPDATE, "messageNotifications") {
            val unread = items.filter { !it.readFlag && it.docId.isNotBlank() }
            if (unread.isEmpty()) return@runFirestoreWrite
            val batch = db.batch()
            unread.take(300).forEach { n ->
                batch.update(
                    db.collection("messageNotifications").document(n.docId),
                    mapOf("readFlag" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
        }

    // --- WhatsApp-Style Message & Conversation Deletion + Leave Group ---

    /**
     * Hides a single message ONLY from the calling user's own view.
     * Original message remains untouched for all other participants.
     */
    suspend fun deleteMessageForMe(
        messageId: String,
        actor: UserProfile
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.CREATE,
        "messageUserStates/${actor.userId}/messages/$messageId"
    ) {
        val uid = base.currentUidOrThrow()
        require(messageId.isNotBlank()) { "Invalid message identifier." }
        db.collection("messageUserStates").document(uid)
            .collection("messages").document(messageId)
            .set(
                mapOf(
                    "isDeletedForMe" to true,
                    "deletedAt" to FieldValue.serverTimestamp()
                )
            ).await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = "",
            actionType = "MESSAGE_DELETED_FOR_ME",
            previousValue = "",
            newValue = "Hidden from user view only",
            referenceInfo = "Message ID: $messageId"
        )
    }

    /**
     * Strictly original-sender-only Delete for Everyone (NO admin, DGGO, or PSO override).
     * Atomically replaces message body with "This message was deleted.", clears attachment metadata,
     * revokes attachment documents, and scrubs recipient inbox previews.
     */
    suspend fun deleteMessageForEveryone(
        message: MessageRecord,
        actor: UserProfile
    ): Result<Unit> = try {
        val uid = base.currentUidOrThrow()
        require(message.docId.isNotBlank()) { "Invalid message identifier." }
        require(message.senderUid == uid) {
            "Only the original sender can delete this message for everyone."
        }
        require(!message.deletedForEveryone) {
            "This message has already been deleted for everyone."
        }

        val msgRef = db.collection("messages").document(message.docId)
        db.runTransaction { tx ->
            val snap = tx.get(msgRef)
            val actualSender = snap.getString("senderUid").orEmpty()
            val alreadyDeleted = snap.getBoolean("deletedForEveryone") == true
            if (actualSender != uid) {
                throw SecurityException("Only the original sender can delete this message for everyone.")
            }
            if (alreadyDeleted) {
                throw IllegalStateException("This message has already been deleted for everyone.")
            }
            tx.update(
                msgRef,
                mapOf(
                    "body" to "This message was deleted.",
                    "attachmentIds" to emptyList<String>(),
                    "attachmentSummary" to "",
                    "deletedForEveryone" to true,
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "deletionActorId" to uid
                )
            )
        }.await()

        // Scrub inbox previews & revoke attachment metadata (best-effort in chunked batches)
        val deletedPlaceholder = "This message was deleted."
        message.recipientUids.distinct().chunked(150).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { recUid ->
                batch.update(
                    db.collection("messageRecipients").document("${message.docId}_$recUid"),
                    mapOf(
                        "messagePreview" to deletedPlaceholder,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            runCatching { batch.commit().await() }
        }

        if (message.attachmentIds.isNotEmpty()) {
            val attBatch = db.batch()
            message.attachmentIds.distinct().take(10).forEach { attId ->
                attBatch.update(
                    db.collection("messageAttachments").document(attId),
                    mapOf(
                        "revoked" to true,
                        "revokedAt" to FieldValue.serverTimestamp(),
                        "allowedUids" to emptyList<String>()
                    )
                )
            }
            runCatching { attBatch.commit().await() }
        }

        base.writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = "",
            actionType = "MESSAGE_DELETED_FOR_EVERYONE",
            previousValue = "Active message",
            newValue = deletedPlaceholder,
            referenceInfo = "Message ID: ${message.docId} · Conversation: ${message.conversationId}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "messages/${message.docId}")
        Result.failure(e)
    }

    /**
     * Hides an entire conversation from ONLY the calling user's view and clears history prior to now.
     * Other participants continue viewing the full conversation normally.
     */
    suspend fun deleteConversationForMe(
        conversationId: String,
        actor: UserProfile
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.CREATE,
        "messageUserStates/${actor.userId}/conversations/$conversationId"
    ) {
        val uid = base.currentUidOrThrow()
        require(conversationId.isNotBlank()) { "Invalid conversation identifier." }
        db.collection("messageUserStates").document(uid)
            .collection("conversations").document(conversationId)
            .set(
                mapOf(
                    "isHidden" to true,
                    "hiddenAt" to FieldValue.serverTimestamp(),
                    "clearedBeforeAt" to FieldValue.serverTimestamp()
                )
            ).await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = "",
            actionType = "CONVERSATION_DELETED_FOR_ME",
            previousValue = "",
            newValue = "Hidden from user view only",
            referenceInfo = "Conversation ID: $conversationId"
        )
    }

    /**
     * Clears visible message history prior to now from ONLY the calling user's view,
     * while keeping the conversation entry visible in the user's conversation list.
     * Other participants remain completely unaffected. No admin approval required.
     */
    suspend fun clearConversationForMe(
        conversationId: String,
        actor: UserProfile
    ): Result<Unit> = base.runFirestoreWrite(
        OperationType.CREATE,
        "messageUserStates/${actor.userId}/conversations/$conversationId"
    ) {
        val uid = base.currentUidOrThrow()
        require(conversationId.isNotBlank()) { "Invalid conversation identifier." }
        db.collection("messageUserStates").document(uid)
            .collection("conversations").document(conversationId)
            .set(
                mapOf(
                    "isHidden" to false,
                    "hiddenAt" to FieldValue.serverTimestamp(),
                    "clearedBeforeAt" to FieldValue.serverTimestamp()
                )
            ).await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = "",
            actionType = "CONVERSATION_CLEARED_FOR_ME",
            previousValue = "",
            newValue = "Message history cleared for user view only",
            referenceInfo = "Conversation ID: $conversationId"
        )
    }

    /**
     * Allows a participant to leave a GROUP conversation by removing ONLY themselves from participantUids.
     */
    suspend fun leaveGroupConversation(
        conversation: Conversation,
        actor: UserProfile
    ): Result<Unit> = try {
        val uid = base.currentUidOrThrow()
        require(conversation.typeEnum == MessageType.GROUP) {
            "Only group conversations support Leave Group."
        }
        require(uid in conversation.participantUids) {
            "You are not a member of this group conversation."
        }
        val convRef = db.collection("conversations").document(conversation.docId)
        db.runTransaction { tx ->
            val snap = tx.get(convRef)
            val current = (snap.get("participantUids") as? List<*>)
                ?.filterIsInstance<String>()
                .orEmpty()
            if (uid !in current) return@runTransaction
            val next = current.filter { it != uid }
            tx.update(
                convRef,
                mapOf(
                    "participantUids" to next,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        base.writeAuditLog(
            actorUid = uid,
            actorName = actor.fullName,
            actorEmail = actor.email,
            actorAppointment = actor.appointmentAbbr,
            taskId = "",
            actionType = "GROUP_CONVERSATION_LEFT",
            previousValue = "Participant",
            newValue = "Left group",
            referenceInfo = "Conversation ID: ${conversation.docId} · Subject: ${conversation.subject}"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.docId}")
        Result.failure(e)
    }
}
