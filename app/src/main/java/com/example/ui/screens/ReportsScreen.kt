package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.Appointment
import com.example.data.DashboardSummary
import com.example.data.DeadlineExtension
import com.example.data.Kra
import com.example.data.ReportExporter
import com.example.data.ReportType
import com.example.data.TaskItem
import com.example.data.currentIsoDate
import com.example.ui.components.SectionHeader
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusBlocked
import com.example.ui.theme.StatusCompleted
import com.example.ui.theme.StatusInProgress

@Composable
fun ReportsScreen(
    summary: DashboardSummary,
    tasks: List<TaskItem>,
    kras: List<Kra>,
    appointments: List<Appointment>,
    extensions: List<DeadlineExtension>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var startDateIso by remember { mutableStateOf("") }
    var endDateIso by remember { mutableStateOf(currentIsoDate()) }
    var periodLabel by remember { mutableStateOf("Period ending ${com.example.ui.components.formatIsoToDisplay(currentIsoDate())}") }
    var exportNotice by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Management Reports",
                subtitle = "Live Firestore exports · Only officially COMPLETED tasks count as Completed"
            )
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Live Snapshot Summary", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatMini("Total", summary.total, MaterialTheme.colorScheme.primary)
                        StatMini("Completed", summary.completed, StatusCompleted)
                        StatMini("In Prog.", summary.inProgress, StatusInProgress)
                        StatMini("Overdue", summary.overdue, StatusBlocked)
                        StatMini("Avg %", summary.overallProgress, MaterialTheme.colorScheme.primary, suffix = "%")
                    }
                    com.example.ui.components.DggoDateRangePickerRow(
                        startLabel = "Start Date",
                        endLabel = "End Date",
                        startIso = startDateIso,
                        endIso = endDateIso,
                        onStartChange = { s ->
                            startDateIso = s
                            periodLabel = when {
                                s.isNotBlank() && endDateIso.isNotBlank() ->
                                    "${com.example.ui.components.formatIsoToDisplay(s)} – ${com.example.ui.components.formatIsoToDisplay(endDateIso)}"
                                endDateIso.isNotBlank() ->
                                    "Period ending ${com.example.ui.components.formatIsoToDisplay(endDateIso)}"
                                else -> periodLabel
                            }
                        },
                        onEndChange = { e ->
                            endDateIso = e
                            periodLabel = when {
                                startDateIso.isNotBlank() && e.isNotBlank() ->
                                    "${com.example.ui.components.formatIsoToDisplay(startDateIso)} – ${com.example.ui.components.formatIsoToDisplay(e)}"
                                e.isNotBlank() ->
                                    "Period ending ${com.example.ui.components.formatIsoToDisplay(e)}"
                                else -> periodLabel
                            }
                        }
                    )
                    OutlinedTextField(
                        value = periodLabel,
                        onValueChange = { periodLabel = it },
                        label = { Text("Reporting Period Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (exportNotice != null) {
                        Text(exportNotice!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        items(ReportType.entries, key = { it.name }) { reportType ->
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(reportType.title, style = MaterialTheme.typography.titleMedium)
                    Text(reportType.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val res = ReportExporter.exportPdf(context, reportType, tasks, kras, appointments, extensions, periodLabel)
                                res.onSuccess { intent ->
                                    exportNotice = "PDF generated for ${reportType.title}."
                                    context.startActivity(Intent.createChooser(intent, "Share PDF Report"))
                                }.onFailure {
                                    exportNotice = "PDF export failed: ${it.localizedMessage}"
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_pdf_${reportType.name}")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                val res = ReportExporter.exportCsv(context, reportType, tasks, kras, appointments, extensions, periodLabel)
                                res.onSuccess { intent ->
                                    exportNotice = "Excel CSV generated for ${reportType.title}."
                                    context.startActivity(Intent.createChooser(intent, "Share Excel CSV Report"))
                                }.onFailure {
                                    exportNotice = "CSV export failed: ${it.localizedMessage}"
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_csv_${reportType.name}")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (CSV)")
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatMini(label: String, value: Int, color: androidx.compose.ui.graphics.Color, suffix: String = "") {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$value$suffix",
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
            color = color
        )
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
