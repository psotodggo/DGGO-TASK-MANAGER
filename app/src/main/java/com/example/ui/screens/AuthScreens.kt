package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.Appointment
import com.example.data.ApprovalStatus
import com.example.data.OfficialKraSeedData
import com.example.data.RegistrationApplication
import com.example.data.UserProfile
import com.example.data.formatTimestamp
import com.example.data.onGoogleSignInClicked
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyDeepest
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.StatusBlocked
import com.example.ui.theme.StatusPending

@Composable
fun GoogleSignInScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val previewBanner = if (LocalInspectionMode.current) painterResource(R.drawable.img_command_banner_1798385192144) else null
    val previewCrest = if (LocalInspectionMode.current) painterResource(R.drawable.img_launcher_crest_1798385191920) else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NavyDeepest)
    ) {
        AsyncImage(
            model = R.drawable.img_command_banner_1798385192144,
            contentDescription = null,
            placeholder = previewBanner,
            error = previewBanner,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, NavyDeepest)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 48.dp)
                .widthIn(max = 460.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AsyncImage(
                model = R.drawable.img_launcher_crest_1798385191920,
                contentDescription = "DGGO Task Manager Crest",
                placeholder = previewCrest,
                error = previewCrest,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(104.dp)
                    .clip(RoundedCornerShape(24.dp))
            )

            Spacer(Modifier.height(20.dp))

            Text(
                text = "DGGO TASK MANAGER",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Directorate of Ground Operations",
                style = MaterialTheme.typography.titleMedium,
                color = GoldPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Secure KRA 1–8 monitoring, shared progress tracking, official task completion, and reporting.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFB8C7DC),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(36.dp))

            Surface(
                shape = MaterialTheme.shapes.large,
                color = NavyPrimary.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = GoldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Authorized Personnel Only",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                    }

                    Text(
                        text = "Sign in with your Google account. First-time PSO administrator login initializes the official system. Other officers remain pending until approved by DGGO or PSO.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB8C7DC),
                        textAlign = TextAlign.Center
                    )

                    if (errorMsg != null) {
                        Surface(
                            color = StatusBlocked.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMsg!!,
                                color = Color(0xFFFECACA),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            isLoading = true
                            errorMsg = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMsg = msg
                                },
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = NavyDeepest
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_sign_in_button")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = NavyDeepest,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Sign in with Google",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfficerRegistrationScreen(
    email: String,
    defaultName: String,
    isBootstrapAdmin: Boolean,
    appointments: List<Appointment>,
    isBusy: Boolean,
    errorMessage: String?,
    onBootstrapPso: (fullName: String, contact: String) -> Unit,
    onRegisterOfficer: (fullName: String, appointment: Appointment, contact: String) -> Unit,
    onSignOut: () -> Unit
) {
    var fullName by remember { mutableStateOf(defaultName) }
    var contact by remember { mutableStateOf("") }
    val activeAppts = remember(appointments) {
        if (appointments.isNotEmpty()) appointments.filter { it.active }
        else OfficialKraSeedData.appointments.map {
            Appointment(docId = it.id, name = it.name, abbreviation = it.abbreviation, category = it.category.name, sortOrder = it.sortOrder, active = true)
        }
    }
    var selectedAppt by remember(activeAppts) { mutableStateOf(activeAppts.firstOrNull { it.docId != "PSO" && it.docId != "DGGO" } ?: activeAppts.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Icon(
                imageVector = Icons.Rounded.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = if (isBootstrapAdmin) "First Administrator Setup (PSO)" else "Officer Registration",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = if (isBootstrapAdmin)
                    "Verified bootstrap account detected ($email). Complete setup to initialize PSO Super Administrator authority and import the official 8 KRAs and 107 tasks from your PDF."
                else
                    "Submit your appointment details. System roles are assigned exclusively by DGGO or PSO upon approval — accounts remain pending until verified.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = email,
                onValueChange = {},
                readOnly = true,
                label = { Text("Verified Email Address") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Full Name *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("register_name_input")
            )

            if (!isBootstrapAdmin) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = !expanded }
                ) {
                    OutlinedTextField(
                        value = selectedAppt?.let { "${it.abbreviation} — ${it.name}" } ?: "Select Appointment",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Official Appointment *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("register_appointment_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        activeAppts.forEach { appt ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(appt.abbreviation, style = MaterialTheme.typography.titleSmall)
                                        Text(appt.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                },
                                onClick = {
                                    selectedAppt = appt
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = contact,
                onValueChange = { contact = it },
                label = { Text("Contact Number (Optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (isBootstrapAdmin) {
                        onBootstrapPso(fullName, contact)
                    } else {
                        selectedAppt?.let { onRegisterOfficer(fullName, it, contact) }
                    }
                },
                enabled = !isBusy && fullName.trim().length >= 2 && (isBootstrapAdmin || selectedAppt != null),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("register_submit_button")
            ) {
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text(if (isBootstrapAdmin) "Initialize PSO Super Admin & Import KRA PDF" else "Submit Registration for Approval")
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Sign Out")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountStatusScreen(
    profile: UserProfile,
    isRejected: Boolean,
    appointments: List<Appointment> = emptyList(),
    previousAttempts: List<RegistrationApplication> = emptyList(),
    isBusy: Boolean = false,
    errorMessage: String? = null,
    onResubmit: (fullName: String, appointment: Appointment, contact: String) -> Unit = { _, _, _ -> },
    onSignOut: () -> Unit
) {
    val isInactive = profile.approvalEnum == ApprovalStatus.INACTIVE
    val isDeleted = profile.approvalEnum == ApprovalStatus.DELETED
    val accent = when {
        isDeleted -> Color(0xFF991B1B)
        isInactive || isRejected -> StatusBlocked
        else -> StatusPending
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (isRejected) Arrangement.Top else Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isRejected) Spacer(Modifier.height(12.dp))
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.size(80.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = when {
                            isDeleted -> Icons.Rounded.DeleteForever
                            isInactive || isRejected -> Icons.Rounded.Block
                            else -> Icons.Rounded.HourglassTop
                        },
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            Text(
                text = when {
                    isDeleted -> "Account Deleted"
                    isInactive -> "Account Deactivated (INACTIVE)"
                    isRejected -> "Registration Not Approved"
                    else -> "Account Pending Approval"
                },
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Text(
                text = when {
                    isDeleted ->
                        "This account (${profile.email}) has been deleted by an administrator and access has been revoked.\n\n" +
                            "Personal profile access and active directory listings were removed. Official historical task or audit records (if any) remain preserved for organizational integrity.\n\n" +
                            "Sign out below. Once the server removes the old authentication record, you may register again as a new user requiring fresh approval."
                    isInactive -> buildString {
                        append("Your DGGO Task Manager access (${profile.appointmentAbbr}) has been deactivated by ")
                        append(profile.deactivatedByAbbr.ifBlank { profile.deactivatedByName.ifBlank { "an administrator" } })
                        append(". Historical task records remain preserved.")
                        if (profile.deactivationReason.isNotBlank()) {
                            append("\n\nReason: ${profile.deactivationReason}")
                        }
                        append("\n\nContact DGGO or PSO if access should be restored.")
                    }
                    isRejected ->
                        "Your previous registration request (${profile.appointmentAbbr}) was rejected.${profile.rejectionReason.takeIf { it.isNotBlank() }?.let { "\nRemarks: $it" } ?: ""}\n\n" +
                            "A rejected status does not permanently block you. You may correct your details below and submit a new registration application for DGGO or PSO review. Access stays locked until approved."
                    else ->
                        "Your account for ${profile.fullName} (${profile.appointmentAbbr}) has been submitted and is awaiting approval by DGGO or PSO. Protected task data remains locked until approved."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (isRejected) {
                val activeAppts = remember(appointments) {
                    if (appointments.isNotEmpty()) appointments.filter { it.active }
                    else OfficialKraSeedData.appointments.map {
                        Appointment(
                            docId = it.id,
                            name = it.name,
                            abbreviation = it.abbreviation,
                            category = it.category.name,
                            sortOrder = it.sortOrder,
                            active = true
                        )
                    }
                }
                var fullName by remember(profile.fullName) { mutableStateOf(profile.fullName) }
                var contact by remember(profile.contactNumber) { mutableStateOf(profile.contactNumber) }
                var selectedAppt by remember(activeAppts, profile.appointmentId) {
                    mutableStateOf(
                        activeAppts.firstOrNull { it.docId == profile.appointmentId }
                            ?: activeAppts.firstOrNull { it.docId != "PSO" && it.docId != "DGGO" }
                            ?: activeAppts.firstOrNull()
                    )
                }
                var expanded by remember { mutableStateOf(false) }

                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Correct Details & Re-apply", style = MaterialTheme.typography.titleMedium)
                        }

                        if (!errorMessage.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = profile.email,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Email Address (Same Account)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full Name *") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reapply_name_input")
                        )

                        ExposedDropdownMenuBox(
                            expanded = expanded,
                            onExpandedChange = { expanded = !expanded }
                        ) {
                            OutlinedTextField(
                                value = selectedAppt?.let { "${it.abbreviation} — ${it.name}" } ?: "Select Appointment",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Official Appointment *") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("reapply_appointment_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }
                            ) {
                                activeAppts.forEach { appt ->
                                    DropdownMenuItem(
                                        text = {
                                            Column {
                                                Text(appt.abbreviation, style = MaterialTheme.typography.titleSmall)
                                                Text(appt.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                        onClick = {
                                            selectedAppt = appt
                                            expanded = false
                                        }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = contact,
                            onValueChange = { contact = it },
                            label = { Text("Contact Number (Optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { selectedAppt?.let { onResubmit(fullName, it, contact) } },
                            enabled = !isBusy && fullName.trim().length >= 2 && selectedAppt != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("reapply_submit_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text("Submit New Registration Application")
                            }
                        }
                    }
                }
            }

            if (previousAttempts.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Application History (${previousAttempts.size})", style = MaterialTheme.typography.titleSmall)
                        }
                        previousAttempts.sortedByDescending { it.attemptNumber }.take(6).forEachIndexed { idx, attempt ->
                            if (idx > 0) HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Attempt #${attempt.attemptNumber} · ${attempt.appointmentAbbr}${if (attempt.isResubmission) " (Resubmission)" else ""}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Text(
                                        attempt.statusEnum.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (attempt.statusEnum) {
                                            ApprovalStatus.REJECTED -> StatusBlocked
                                            ApprovalStatus.PENDING -> StatusPending
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                                }
                                Text(
                                    "Submitted: ${formatTimestamp(attempt.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (attempt.rejectionReason.isNotBlank()) {
                                    Text(
                                        "Remarks: ${attempt.rejectionReason}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusBlocked
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = 200.dp)
                    .testTag("status_sign_out_button")
            ) {
                Text("Sign Out")
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
