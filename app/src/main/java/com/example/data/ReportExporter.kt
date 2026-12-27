package com.example.data

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportType(val title: String, val subtitle: String) {
    WEEKLY("Weekly Progress Report", "Executive summary, statuses, KRAs, appointments & critical issues"),
    KRA_WISE("KRA-Wise Report", "Arithmetic average progress across KRA 1–8 distinct active tasks"),
    APPOINTMENT_WISE("Appointment-Wise Report", "Task load and completion progress per appointment"),
    COMPLETION("Task Completion Report", "Officially verified COMPLETED tasks by DGGO / PSO only"),
    OVERDUE("Overdue Task Report", "Active tasks past original or approved revised target date"),
    EXTENSIONS("Deadline Extension Report", "Chronological history of extension requests and decisions")
}

object ReportExporter {

    private fun reportsDir(context: Context): File {
        val dir = File(context.cacheDir, "reports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun safeCsv(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportCsv(
        context: Context,
        reportType: ReportType,
        tasks: List<TaskItem>,
        kras: List<Kra>,
        appointments: List<Appointment>,
        extensions: List<DeadlineExtension>,
        periodLabel: String
    ): Result<Intent> = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(reportsDir(context), "DGGO_${reportType.name}_$stamp.csv")
        val apptMap = appointments.associate { it.docId to it.abbreviation }
        val kraMap = kras.associate { it.docId to "${it.code} - ${it.title}" }
        val sb = StringBuilder()

        sb.appendLine("DGGO Task Manager - ${reportType.title}")
        sb.appendLine("Reporting Period,${safeCsv(periodLabel)}")
        sb.appendLine("Generated At,${safeCsv(SimpleDateFormat("dd MMM yyyy HH:mm", Locale.US).format(Date()))}")
        sb.appendLine("Note,\"Only tasks officially marked COMPLETED by DGGO or PSO are counted as Completed.\"")
        sb.appendLine()

        when (reportType) {
            ReportType.EXTENSIONS -> {
                sb.appendLine("Task ID,Current Target,Requested Target,Status,Requested By,Appointment,Reason,Decision By,Decision Remarks")
                extensions.forEach { ext ->
                    sb.appendLine(listOf(
                        ext.taskId, ext.currentTargetDate, ext.requestedTargetDate, ext.statusEnum.label,
                        ext.requestedByName, ext.requestedByAppointment, ext.reason, ext.decisionByName, ext.decisionRemarks
                    ).joinToString(",") { safeCsv(it) })
                }
            }
            ReportType.KRA_WISE -> {
                sb.appendLine("KRA,Total Tasks,Completed,In Progress,Pending,On Hold,Blocked,Overdue,Overall Progress (%)")
                kras.sortedBy { it.kraNumber }.forEach { kra ->
                    val s = computeSummary(tasks.filter { it.kraId == kra.docId })
                    sb.appendLine(listOf(
                        "${kra.code} - ${kra.title}", s.total.toString(), s.completed.toString(),
                        s.inProgress.toString(), s.pending.toString(), s.onHold.toString(),
                        s.blocked.toString(), s.overdue.toString(), "${s.overallProgress}%"
                    ).joinToString(",") { safeCsv(it) })
                }
            }
            ReportType.APPOINTMENT_WISE -> {
                sb.appendLine("Appointment,Full Name,Total Tasks,Completed,In Progress,Pending,On Hold,Blocked,Overdue,Progress (%)")
                appointments.sortedBy { it.sortOrder }.forEach { appt ->
                    val s = computeSummary(tasks.filter { appt.docId in it.assignedAppointmentIds })
                    sb.appendLine(listOf(
                        appt.abbreviation, appt.name, s.total.toString(), s.completed.toString(),
                        s.inProgress.toString(), s.pending.toString(), s.onHold.toString(),
                        s.blocked.toString(), s.overdue.toString(), "${s.overallProgress}%"
                    ).joinToString(",") { safeCsv(it) })
                }
            }
            else -> {
                val filtered = when (reportType) {
                    ReportType.COMPLETION -> tasks.filter { !it.archived && it.statusEnum == TaskStatus.COMPLETED }
                    ReportType.OVERDUE -> tasks.filter { it.isOverdue() }
                    else -> tasks.filter { !it.archived }
                }.sortedBy { it.numericOrder }

                sb.appendLine("Task ID,KRA,Title,Description,Assigned Appointments,Progress (%),Status,RAG,Priority,Original Target,Active Target,Officer Reported 100%,Officially Completed By,Remarks / Instructions")
                filtered.forEach { t ->
                    val appts = t.assignedAppointmentIds.joinToString(" / ") { apptMap[it] ?: it }
                    sb.appendLine(listOf(
                        t.taskId,
                        kraMap[t.kraId] ?: t.kraId,
                        t.title,
                        t.description,
                        appts,
                        t.progressInt.toString(),
                        t.statusEnum.label,
                        t.ragEnum.label,
                        t.priorityEnum.label,
                        t.originalTargetDate,
                        t.activeTargetDate,
                        if (t.officerReportedComplete) "Yes" else "No",
                        t.completionByName,
                        t.remarksInstructions
                    ).joinToString(",") { safeCsv(it) })
                }
            }
        }

        FileOutputStream(file).use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "DGGO Task Manager - ${reportType.title}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun exportPdf(
        context: Context,
        reportType: ReportType,
        tasks: List<TaskItem>,
        kras: List<Kra>,
        appointments: List<Appointment>,
        extensions: List<DeadlineExtension>,
        periodLabel: String
    ): Result<Intent> = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val file = File(reportsDir(context), "DGGO_${reportType.name}_$stamp.pdf")
        val pdf = PdfDocument()
        val pageW = 595
        val pageH = 842
        val margin = 36f
        val lineH = 14f

        val navyPaint = Paint().apply { color = Color.rgb(10, 29, 55) }
        val goldPaint = Paint().apply { color = Color.rgb(212, 175, 55) }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.rgb(240, 207, 101)
            textSize = 10f
            isAntiAlias = true
        }
        val headingPaint = Paint().apply {
            color = Color.rgb(10, 29, 55)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9f
            isAntiAlias = true
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas

        fun drawHeader(p: Int) {
            canvas.drawRect(0f, 0f, pageW.toFloat(), 68f, navyPaint)
            canvas.drawRect(0f, 64f, pageW.toFloat(), 68f, goldPaint)
            canvas.drawText("DGGO TASK MANAGER", margin, 28f, titlePaint)
            canvas.drawText("${reportType.title}  |  $periodLabel", margin, 46f, subPaint)
            canvas.drawText("Page $p", pageW - 76f, 46f, subPaint)
        }

        drawHeader(pageNum)
        var y = 88f

        fun ensureSpace(needed: Float = 28f) {
            if (y + needed > pageH - 36f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                drawHeader(pageNum)
                y = 88f
            }
        }

        fun writeLine(text: String, paint: Paint = bodyPaint, extraGap: Float = 0f) {
            val maxChars = 92
            val chunks = if (text.length <= maxChars) listOf(text) else text.chunked(maxChars)
            for (c in chunks) {
                ensureSpace(lineH + extraGap)
                canvas.drawText(c, margin, y, paint)
                y += lineH
            }
            y += extraGap
        }

        val summary = computeSummary(tasks)
        val genDate = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date())
        writeLine("Generated: $genDate  |  Directorate of Ground Operations", bodyPaint, 6f)
        writeLine("Total: ${summary.total}  |  Completed (Official): ${summary.completed}  |  In Progress: ${summary.inProgress}  |  Pending: ${summary.pending}  |  On Hold: ${summary.onHold}  |  Blocked: ${summary.blocked}  |  Overdue: ${summary.overdue}  |  Overall: ${summary.overallProgress}%", headingPaint, 8f)

        val apptMap = appointments.associate { it.docId to it.abbreviation }
        when (reportType) {
            ReportType.KRA_WISE -> {
                kras.sortedBy { it.kraNumber }.forEach { kra ->
                    val s = computeSummary(tasks.filter { it.kraId == kra.docId })
                    writeLine("${kra.code} - ${kra.title}", headingPaint, 2f)
                    writeLine("Tasks: ${s.total} | Completed: ${s.completed} | In Progress: ${s.inProgress} | Pending: ${s.pending} | Blocked: ${s.blocked} | Overdue: ${s.overdue} | Progress: ${s.overallProgress}%", bodyPaint, 6f)
                }
            }
            ReportType.APPOINTMENT_WISE -> {
                appointments.sortedBy { it.sortOrder }.forEach { appt ->
                    val s = computeSummary(tasks.filter { appt.docId in it.assignedAppointmentIds })
                    writeLine("${appt.abbreviation} — ${appt.name}", headingPaint, 2f)
                    writeLine("Tasks: ${s.total} | Completed: ${s.completed} | In Progress: ${s.inProgress} | Pending: ${s.pending} | Overdue: ${s.overdue} | Progress: ${s.overallProgress}%", bodyPaint, 6f)
                }
            }
            ReportType.EXTENSIONS -> {
                extensions.forEach { ext ->
                    writeLine("${ext.taskId}  [${ext.statusEnum.label}]  ${ext.currentTargetDate} -> ${ext.requestedTargetDate}", headingPaint, 1f)
                    writeLine("By: ${ext.requestedByName} (${ext.requestedByAppointment}) | Reason: ${ext.reason}", bodyPaint, 6f)
                }
            }
            else -> {
                val filtered = when (reportType) {
                    ReportType.COMPLETION -> tasks.filter { !it.archived && it.statusEnum == TaskStatus.COMPLETED }
                    ReportType.OVERDUE -> tasks.filter { it.isOverdue() }
                    else -> tasks.filter { !it.archived }
                }.sortedBy { it.numericOrder }
                filtered.forEach { t ->
                    val appts = t.assignedAppointmentIds.joinToString("/") { apptMap[it] ?: it }.ifBlank { "Unassigned" }
                    writeLine("${t.taskId}  [${t.statusEnum.label} | ${t.progressInt}% | RAG: ${t.ragEnum.name}]  ($appts)", headingPaint, 1f)
                    writeLine(t.description, bodyPaint, 2f)
                    if (t.remarksInstructions.isNotBlank()) {
                        writeLine("Remarks / Instructions: ${t.remarksInstructions}", bodyPaint, 1f)
                    }
                    y += 4f
                }
            }
        }

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "DGGO Task Manager - ${reportType.title}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
