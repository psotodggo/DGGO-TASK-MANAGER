package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val label: String) {
    SUPER_ADMIN("Super Admin"),
    DIRECTOR("Director"),
    STAFF_OFFICER("Staff Officer");

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: STAFF_OFFICER
    }
}

enum class ApprovalStatus(val label: String) {
    PENDING("Pending Approval"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    INACTIVE("Inactive"),
    DELETED("Deleted");

    companion object {
        fun fromRaw(raw: String?): ApprovalStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AppointmentCategory(val label: String) {
    SENIOR_MGMT("Senior Management"),
    STAFF_OFFICERS("Staff Officers"),
    RECRUITING("Recruiting"),
    PERSONAL_STAFF("Personal Staff Officer");

    companion object {
        fun fromRaw(raw: String?): AppointmentCategory =
            entries.firstOrNull { it.name == raw } ?: STAFF_OFFICERS
    }
}

enum class TaskStatus(val label: String) {
    NOT_STARTED("Not Started"),
    IN_PROGRESS("In Progress"),
    PENDING("Pending"),
    ON_HOLD("On Hold"),
    BLOCKED("Blocked"),
    COMPLETED("Completed");

    companion object {
        fun fromRaw(raw: String?): TaskStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_STARTED
    }
}

enum class RagStatus(val label: String) {
    GREEN("On Track"),
    AMBER("At Risk"),
    RED("Delayed / Critical");

    companion object {
        fun fromRaw(raw: String?): RagStatus =
            entries.firstOrNull { it.name == raw } ?: GREEN
    }
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    CRITICAL("Critical");

    companion object {
        fun fromRaw(raw: String?): TaskPriority =
            entries.firstOrNull { it.name == raw } ?: MEDIUM
    }
}

enum class ExtensionStatus(val label: String) {
    PENDING("Pending Review"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    CLARIFICATION_REQUESTED("Clarification Requested");

    companion object {
        fun fromRaw(raw: String?): ExtensionStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val normalizedEmail: String = "",
    val appointmentId: String = "",
    val appointmentAbbr: String = "",
    val contactNumber: String = "",
    val role: String = UserRole.STAFF_OFFICER.name,
    val approvalStatus: String = ApprovalStatus.PENDING.name,
    val previousApprovalStatus: String = "",
    val removedFromActiveList: Boolean = false,
    val themeMode: String = "SYSTEM",
    val approvedBy: String = "",
    val rejectionReason: String = "",
    val deactivationReason: String = "",
    val deactivatedByUid: String = "",
    val deactivatedByName: String = "",
    val deactivatedByAbbr: String = "",
    val deactivatedAt: Timestamp? = null,
    val reactivatedByUid: String = "",
    val reactivatedByName: String = "",
    val reactivatedAt: Timestamp? = null,
    val lastLoginAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val approvedAt: Timestamp? = null
) {
    val roleEnum: UserRole get() = UserRole.fromRaw(role)
    val approvalEnum: ApprovalStatus get() = ApprovalStatus.fromRaw(approvalStatus)
    val isActiveApproved: Boolean get() = approvalEnum == ApprovalStatus.APPROVED && !removedFromActiveList
    val isSuperAdmin: Boolean get() = isActiveApproved && roleEnum == UserRole.SUPER_ADMIN
    // Equal DGGO & PSO Command authority for Task-Specific Official Instructions
    val isDggoOrPsoCommand: Boolean
        get() = isSuperAdmin && (appointmentId == "DGGO" || appointmentId == "PSO")
    @Deprecated("Use isDggoOrPsoCommand; DGGO and PSO hold equal official instruction authority")
    val isDggoCommand: Boolean get() = isDggoOrPsoCommand
}

@Keep
@IgnoreExtraProperties
data class Appointment(
    @DocumentId val docId: String = "",
    val name: String = "",
    val abbreviation: String = "",
    val category: String = AppointmentCategory.STAFF_OFFICERS.name,
    val sortOrder: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: AppointmentCategory get() = AppointmentCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class Kra(
    @DocumentId val docId: String = "",
    val kraNumber: Long = 1L,
    val code: String = "",
    val title: String = "",
    val focusDescription: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskItem(
    @DocumentId val docId: String = "",
    val taskId: String = "",
    val kraId: String = "",
    val title: String = "",
    val description: String = "",
    val assignedAppointmentIds: List<String> = emptyList(),
    val supportingOfficerIds: List<String> = emptyList(),
    val dateAssigned: String = "",
    val originalTargetDate: String = "",
    val activeTargetDate: String = "",
    val priority: String = TaskPriority.MEDIUM.name,
    val expectedOutput: String = "",
    val evidenceRequired: String = "",
    val remarksInstructions: String = "",
    val progressPercentage: Long = 0L,
    val status: String = TaskStatus.NOT_STARTED.name,
    val ragStatus: String = RagStatus.GREEN.name,
    val archived: Boolean = false,
    val officerReportedComplete: Boolean = false,
    val version: Long = 1L,
    val createdBy: String = "",
    val updatedBy: String = "",
    val completionByUid: String = "",
    val completionByName: String = "",
    val completionByAbbr: String = "",
    val completionRemarks: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val completedAt: Timestamp? = null
) {
    val statusEnum: TaskStatus get() = TaskStatus.fromRaw(status)
    val ragEnum: RagStatus get() = RagStatus.fromRaw(ragStatus)
    val priorityEnum: TaskPriority get() = TaskPriority.fromRaw(priority)
    val numericOrder: Int get() = taskId.removePrefix("TSK-").toIntOrNull() ?: Int.MAX_VALUE
    val progressInt: Int get() = progressPercentage.toInt().coerceIn(0, 100)

    fun isOverdue(todayIso: String = currentIsoDate()): Boolean {
        if (archived || statusEnum == TaskStatus.COMPLETED) return false
        val target = activeTargetDate.ifBlank { originalTargetDate }
        return target.isNotBlank() && target < todayIso
    }

    fun needsAttention(todayIso: String = currentIsoDate()): Boolean {
        if (archived || statusEnum == TaskStatus.COMPLETED) return false
        return isOverdue(todayIso) ||
            statusEnum == TaskStatus.BLOCKED ||
            ragEnum == RagStatus.RED ||
            officerReportedComplete ||
            priorityEnum == TaskPriority.CRITICAL
    }

    fun isAssignedTo(user: UserProfile): Boolean {
        if (user.isSuperAdmin) return true
        return user.appointmentId in assignedAppointmentIds || user.userId in supportingOfficerIds
    }
}

@Keep
@IgnoreExtraProperties
data class ProgressHistory(
    @DocumentId val docId: String = "",
    val taskId: String = "",
    val previousProgress: Long = 0L,
    val newProgress: Long = 0L,
    val previousStatus: String = TaskStatus.NOT_STARTED.name,
    val newStatus: String = TaskStatus.NOT_STARTED.name,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedByAppointment: String = "",
    val entryType: String = "PROGRESS",
    val workCompleted: String = "",
    val outstandingWork: String = "",
    val progressRemarks: String = "",
    val nextAction: String = "",
    val supportingEvidenceNote: String = "",
    val versionAtWrite: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FeedbackItem(
    @DocumentId val docId: String = "",
    val taskId: String = "",
    val text: String = "",
    val submittedByUid: String = "",
    val submittedByName: String = "",
    val submittedByAppointment: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeadlineExtension(
    @DocumentId val docId: String = "",
    val taskId: String = "",
    val currentTargetDate: String = "",
    val requestedTargetDate: String = "",
    val reason: String = "",
    val outstandingWork: String = "",
    val proposedPlan: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val requestedByAppointment: String = "",
    val status: String = ExtensionStatus.PENDING.name,
    val decisionByUid: String = "",
    val decisionByName: String = "",
    val decisionByAbbr: String = "",
    val decisionRemarks: String = "",
    val decidedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ExtensionStatus get() = ExtensionStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val docId: String = "",
    val recipientUid: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorAppointment: String = "",
    val activityType: String = "",
    val previousProgress: Long? = null,
    val newProgress: Long? = null,
    val summary: String = "",
    val title: String = "",
    val body: String = "",
    val eventType: String = "",
    val channelId: String = "",
    val relatedMessageId: String = "",
    val relatedDocumentId: String = "",
    val deepLink: String = "",
    val deliveryStatus: String = "DELIVERED",
    val idempotencyKey: String = "",
    val readFlag: Boolean = false,
    val readAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val appointment: String = "",
    val taskId: String = "",
    val actionType: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val referenceInfo: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ImportBatch(
    @DocumentId val docId: String = "",
    val fileName: String = "",
    val fileType: String = "",
    val totalExtracted: Long = 0L,
    val publishedCount: Long = 0L,
    val errorNotes: String = "",
    val status: String = "PUBLISHED",
    val uploadedByUid: String = "",
    val uploadedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UploadedDocument(
    @DocumentId val docId: String = "",
    val taskId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val category: String = "SUPPORTING_EVIDENCE",
    val storageNote: String = "",
    val uploadedByUid: String = "",
    val uploadedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApplicationSettings(
    @DocumentId val docId: String = "",
    val appName: String = "DGGO Task Manager",
    val orgName: String = "Directorate of Ground Operations",
    val releaseVersion: String = "1.0.0",
    val releaseDate: String = "2026-12-27",
    val apkDownloadUrl: String = "",
    val webAppUrl: String = "",
    val notes: String = "",
    val seededOfficialData: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DashboardSummary(
    val total: Int = 0,
    val completed: Int = 0,
    val inProgress: Int = 0,
    val pending: Int = 0,
    val notStarted: Int = 0,
    val onHold: Int = 0,
    val blocked: Int = 0,
    val overdue: Int = 0,
    val attentionRequired: Int = 0,
    val overallProgress: Int = 0
)

data class KraProgressStat(
    val kra: Kra,
    val summary: DashboardSummary
)

data class AppointmentProgressStat(
    val appointment: Appointment,
    val summary: DashboardSummary
)

data class TaskFilterState(
    val query: String = "",
    val kraId: String? = null,
    val appointmentId: String? = null,
    val status: TaskStatus? = null,
    val ragStatus: RagStatus? = null,
    val priority: TaskPriority? = null,
    val overdueOnly: Boolean = false,
    val attentionOnly: Boolean = false,
    val officerReportedOnly: Boolean = false,
    val targetDateFrom: String = "",
    val targetDateTo: String = "",
    val myTasksOnly: Boolean = false
) {
    val isActive: Boolean
        get() = query.isNotBlank() || kraId != null || appointmentId != null ||
            status != null || ragStatus != null || priority != null ||
            overdueOnly || attentionOnly || officerReportedOnly ||
            targetDateFrom.isNotBlank() || targetDateTo.isNotBlank() || myTasksOnly
}

data class ExtractedTaskDraft(
    val localId: String,
    val kraId: String = "kra_1",
    val title: String = "",
    val description: String = "",
    val assignedAppointmentIds: List<String> = emptyList(),
    val remarksInstructions: String = "",
    val targetDate: String = "",
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val possibleDuplicate: Boolean = false,
    val flagNote: String = "",
    val selected: Boolean = true
)

fun currentIsoDate(): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

fun formatTimestamp(ts: Timestamp?): String {
    if (ts == null) return "Just now"
    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(ts.toDate())
}

fun computeSummary(tasks: List<TaskItem>, todayIso: String = currentIsoDate()): DashboardSummary {
    val active = tasks.filter { !it.archived }.distinctBy { it.taskId }
    if (active.isEmpty()) return DashboardSummary()
    return DashboardSummary(
        total = active.size,
        completed = active.count { it.statusEnum == TaskStatus.COMPLETED },
        inProgress = active.count { it.statusEnum == TaskStatus.IN_PROGRESS },
        pending = active.count { it.statusEnum == TaskStatus.PENDING },
        notStarted = active.count { it.statusEnum == TaskStatus.NOT_STARTED },
        onHold = active.count { it.statusEnum == TaskStatus.ON_HOLD },
        blocked = active.count { it.statusEnum == TaskStatus.BLOCKED },
        overdue = active.count { it.isOverdue(todayIso) },
        attentionRequired = active.count { it.needsAttention(todayIso) },
        overallProgress = (active.sumOf { it.progressInt } / active.size.toDouble()).toInt()
    )
}

// --- User Management Safeguards ---

data class UserRecordCheckResult(
    val userId: String,
    val hasHistoricalRecords: Boolean,
    val recordBreakdown: List<String>
)

// --- Internal Direct Messaging Models ---

enum class MessageType(val label: String) {
    DIRECT("Direct"),
    GROUP("Group"),
    ANNOUNCEMENT("Announcement");

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class DeliveryStatus(val label: String) {
    DELIVERED("Delivered"),
    READ("Read");

    companion object {
        fun fromRaw(raw: String?): DeliveryStatus =
            entries.firstOrNull { it.name == raw } ?: DELIVERED
    }
}

@Keep
@IgnoreExtraProperties
data class UserDirectoryEntry(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val appointmentId: String = "",
    val appointmentAbbr: String = "",
    val role: String = UserRole.STAFF_OFFICER.name,
    val active: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: UserRole get() = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val docId: String = "",
    val subject: String = "",
    val messageType: String = MessageType.DIRECT.name,
    val participantUids: List<String> = emptyList(),
    val appointmentIds: List<String> = emptyList(),
    val createdByUid: String = "",
    val createdByName: String = "",
    val createdByAppointment: String = "",
    val lastMessagePreview: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val messageCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: MessageType get() = MessageType.fromRaw(messageType)
}

@Keep
@IgnoreExtraProperties
data class MessageRecord(
    @DocumentId val docId: String = "",
    val conversationId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderAppointment: String = "",
    val recipientUids: List<String> = emptyList(),
    val targetAppointmentIds: List<String> = emptyList(),
    val subject: String = "",
    val body: String = "",
    val messageType: String = MessageType.DIRECT.name,
    val attachmentIds: List<String> = emptyList(),
    val attachmentSummary: String = "",
    val replyToMessageId: String = "",
    val deletedForEveryone: Boolean = false,
    val deletedAt: Timestamp? = null,
    val deletionActorId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val typeEnum: MessageType get() = MessageType.fromRaw(messageType)
}

@Keep
@IgnoreExtraProperties
data class MessageRecipient(
    @DocumentId val docId: String = "",
    val messageId: String = "",
    val conversationId: String = "",
    val recipientUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderAppointment: String = "",
    val subject: String = "",
    val messagePreview: String = "",
    val messageType: String = MessageType.DIRECT.name,
    val deliveryStatus: String = DeliveryStatus.DELIVERED.name,
    val readFlag: Boolean = false,
    val readAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: MessageType get() = MessageType.fromRaw(messageType)
    val deliveryEnum: DeliveryStatus get() = DeliveryStatus.fromRaw(deliveryStatus)
}

@Keep
@IgnoreExtraProperties
data class MessageAttachment(
    @DocumentId val docId: String = "",
    val messageId: String = "",
    val conversationId: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0L,
    val uploadedByUid: String = "",
    val allowedUids: List<String> = emptyList(),
    val storageNote: String = "",
    val revoked: Boolean = false,
    val revokedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MessageUserState(
    @DocumentId val messageId: String = "",
    @get:com.google.firebase.firestore.PropertyName("isDeletedForMe")
    @field:com.google.firebase.firestore.PropertyName("isDeletedForMe")
    val deletedForMeFlag: Boolean = false,
    @ServerTimestamp val deletedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationUserState(
    @DocumentId val conversationId: String = "",
    @get:com.google.firebase.firestore.PropertyName("isHidden")
    @field:com.google.firebase.firestore.PropertyName("isHidden")
    val hiddenFlag: Boolean = false,
    @ServerTimestamp val hiddenAt: Timestamp? = null,
    @ServerTimestamp val clearedBeforeAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MessageNotification(
    @DocumentId val docId: String = "",
    val recipientUid: String = "",
    val messageId: String = "",
    val conversationId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderAppointment: String = "",
    val subject: String = "",
    val messageType: String = MessageType.DIRECT.name,
    val summary: String = "",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: MessageType get() = MessageType.fromRaw(messageType)
}

data class PendingAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

// --- Push Notification Devices, Preferences & Test Requests ---

enum class NotificationSoundOption(val label: String) {
    DEFAULT("Default"),
    SUBTLE("Subtle"),
    SILENT("Silent");

    companion object {
        fun fromRaw(raw: String?): NotificationSoundOption =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

@Keep
@IgnoreExtraProperties
data class UserDevice(
    @DocumentId val docId: String = "",
    val fcmToken: String = "",
    val platform: String = "android",
    val deviceName: String = "",
    @get:com.google.firebase.firestore.PropertyName("isActive")
    @field:com.google.firebase.firestore.PropertyName("isActive")
    val activeFlag: Boolean = true,
    val notificationPermissionStatus: String = "UNKNOWN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastUpdatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationPreferences(
    @DocumentId val docId: String = "preferences",
    val pushEnabled: Boolean = true,
    val taskUpdatesEnabled: Boolean = true,
    val progressUpdatesEnabled: Boolean = true,
    val deadlineRemindersEnabled: Boolean = true,
    val messagesEnabled: Boolean = true,
    val announcementsEnabled: Boolean = true,
    val adminUpdatesEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val soundPreference: String = NotificationSoundOption.DEFAULT.name,
    val hideLockScreenContent: Boolean = false,
    val reminderDays: List<Long> = listOf(7L, 3L, 1L, 0L),
    val mandatorySecurityEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val soundEnum: NotificationSoundOption get() = NotificationSoundOption.fromRaw(soundPreference)
}

@Keep
@IgnoreExtraProperties
data class TestNotificationRequest(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val deviceId: String = "",
    val status: String = "PENDING",
    val resultMessage: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface PushRegistrationStatus {
    data object Idle : PushRegistrationStatus
    data object Registering : PushRegistrationStatus
    data class Registered(val tokenSuffix: String, val updatedAtMs: Long) : PushRegistrationStatus
    data class PermissionDenied(val message: String) : PushRegistrationStatus
    data class Unavailable(val reason: String) : PushRegistrationStatus
    data class Error(val message: String) : PushRegistrationStatus
}

// --- Registration Applications, Permanent Deletion Requests & Audit Records ---

@Keep
@IgnoreExtraProperties
data class RegistrationApplication(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val email: String = "",
    val normalizedEmail: String = "",
    val fullName: String = "",
    val appointmentId: String = "",
    val appointmentAbbr: String = "",
    val contactNumber: String = "",
    val status: String = ApprovalStatus.PENDING.name,
    val attemptNumber: Long = 1L,
    val isResubmission: Boolean = false,
    val rejectionReason: String = "",
    val reviewedByUid: String = "",
    val reviewedByName: String = "",
    val reviewedByAbbr: String = "",
    val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ApprovalStatus get() = ApprovalStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class UserDeletionRequest(
    @DocumentId val docId: String = "",
    val targetUserId: String = "",
    val targetName: String = "",
    val targetEmail: String = "",
    val targetAppointmentId: String = "",
    val targetAppointmentAbbr: String = "",
    val confirmationText: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val requestedByAbbr: String = "",
    val hasHistoricalRecords: Boolean = false,
    val recordBreakdown: List<String> = emptyList(),
    val status: String = "PENDING",
    val errorNote: String = "",
    val authDeleted: Boolean = false,
    val personalDataRemoved: Boolean = false,
    val recordsAnonymized: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeletedAccountRecord(
    @DocumentId val docId: String = "",
    val targetUserId: String = "",
    val displayName: String = "",
    val appointmentAbbr: String = "",
    val previousRole: String = "",
    val deletedByUid: String = "",
    val deletedByName: String = "",
    val deletedByAbbr: String = "",
    val deletionStatus: String = "PENDING_AUTH_DELETION",
    val officialRecordsRetained: Boolean = false,
    val retainedSummary: String = "",
    val erasedSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- Equal DGGO & PSO Task-Specific Official Instructions ---

@Keep
@IgnoreExtraProperties
data class TaskOfficialInstruction(
    @DocumentId val docId: String = "",
    val taskId: String = "",
    val taskTitle: String = "",
    val kraCode: String = "",
    val senderUserId: String = "",
    val senderName: String = "",
    val senderAppointment: String = "DGGO",
    val recipientUserIds: List<String> = emptyList(),
    val recipientAppointments: List<String> = emptyList(),
    val subject: String = "",
    val instructionBody: String = "",
    val attachmentSummary: String = "",
    val status: String = "ISSUED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InstructionRecipientStatus(
    @DocumentId val docId: String = "",
    val instructionId: String = "",
    val taskId: String = "",
    val senderUserId: String = "",
    val recipientUserId: String = "",
    val recipientName: String = "",
    val recipientAppointment: String = "",
    @get:com.google.firebase.firestore.PropertyName("isRead")
    @field:com.google.firebase.firestore.PropertyName("isRead")
    val readFlag: Boolean = false,
    val readAt: Timestamp? = null,
    @get:com.google.firebase.firestore.PropertyName("isAcknowledged")
    @field:com.google.firebase.firestore.PropertyName("isAcknowledged")
    val acknowledgedFlag: Boolean = false,
    val acknowledgedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InstructionResponse(
    @DocumentId val docId: String = "",
    val instructionId: String = "",
    val taskId: String = "",
    val senderUserId: String = "",
    val senderName: String = "",
    val senderAppointment: String = "",
    val body: String = "",
    val recipientUserIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class OfficialInstructionBundle(
    val instruction: TaskOfficialInstruction,
    val statuses: List<InstructionRecipientStatus> = emptyList(),
    val responses: List<InstructionResponse> = emptyList()
) {
    fun statusFor(uid: String): InstructionRecipientStatus? =
        statuses.firstOrNull { it.recipientUserId == uid || it.docId == uid }
}


