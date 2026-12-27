package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import java.util.Calendar

private val DggoNavy = Color(0xFF0A2463)
private val DggoGold = Color(0xFFC59B27)

private val MONTH_NAMES = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private val WEEKDAY_HEADERS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/**
 * Pure calendar date value — avoids timezone off-by-one shifts completely.
 * month is 1-based (1 = January .. 12 = December).
 */
data class CalendarYmd(val year: Int, val month: Int, val day: Int) : Comparable<CalendarYmd> {
    override fun compareTo(other: CalendarYmd): Int =
        compareValuesBy(this, other, { it.year }, { it.month }, { it.day })

    fun toIso(): String = "%04d-%02d-%02d".format(year, month, day)
    fun toDisplay(): String = "%02d/%02d/%04d".format(day, month, year)
}

fun isLeapYear(year: Int): Boolean =
    (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)

fun daysInMonth(year: Int, month: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeapYear(year)) 29 else 28
    else -> 30
}

/**
 * Sakamoto's algorithm — returns 0 = Sunday, 1 = Monday, ..., 6 = Saturday.
 * Pure integer math, zero timezone dependency.
 */
fun dayOfWeekSundayZero(year: Int, month: Int, day: Int): Int {
    val offsets = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
    val y = if (month < 3) year - 1 else year
    return (y + y / 4 - y / 100 + y / 400 + offsets[month - 1] + day) % 7
}

fun todayYmd(): CalendarYmd {
    val cal = Calendar.getInstance()
    return CalendarYmd(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH) + 1,
        day = cal.get(Calendar.DAY_OF_MONTH)
    )
}

fun parseIsoToYmd(iso: String): CalendarYmd? {
    val clean = iso.trim()
    val parts = clean.split("-")
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (y !in 1900..2100 || m !in 1..12) return null
    val maxD = daysInMonth(y, m)
    if (d !in 1..maxD) return null
    return CalendarYmd(y, m, d)
}

fun formatIsoToDisplay(iso: String): String =
    parseIsoToYmd(iso)?.toDisplay() ?: iso

/**
 * Reusable interactive Calendar Date Picker dialog.
 * Displays dates as DD/MM/YYYY and emits YYYY-MM-DD ISO string on confirmation.
 */
@Composable
fun DggoCalendarDatePickerDialog(
    title: String = "Select Date",
    initialIsoDate: String,
    minIsoDate: String? = null,
    maxIsoDate: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val today = remember { todayYmd() }
    val initial = remember(initialIsoDate) { parseIsoToYmd(initialIsoDate) ?: today }
    val minDate = remember(minIsoDate) { minIsoDate?.let(::parseIsoToYmd) }
    val maxDate = remember(maxIsoDate) { maxIsoDate?.let(::parseIsoToYmd) }

    var selected by remember { mutableStateOf(initial) }
    var viewYear by remember { mutableIntStateOf(initial.year) }
    var viewMonth by remember { mutableIntStateOf(initial.month) }
    var showMonthDropdown by remember { mutableStateOf(false) }
    var showYearGrid by remember { mutableStateOf(false) }

    val availableYears = remember { (1990..2060).toList() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, DggoGold.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth().testTag("dggo_calendar_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Navy Blue Header with Gold Accent
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DggoNavy)
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = DggoGold,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = selected.toDisplay(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${MONTH_NAMES[selected.month - 1]} ${selected.day}, ${selected.year}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                }

                // Month & Year Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            if (viewMonth == 1) {
                                viewMonth = 12
                                viewYear = (viewYear - 1).coerceAtLeast(1990)
                            } else {
                                viewMonth -= 1
                            }
                        },
                        modifier = Modifier.testTag("calendar_prev_month")
                    ) {
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous month", tint = DggoNavy)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clickable {
                                        showYearGrid = false
                                        showMonthDropdown = true
                                    }
                                    .testTag("calendar_month_selector")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = MONTH_NAMES[viewMonth - 1],
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Choose month", modifier = Modifier.size(18.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = showMonthDropdown,
                                onDismissRequest = { showMonthDropdown = false }
                            ) {
                                MONTH_NAMES.forEachIndexed { idx, name ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                name,
                                                fontWeight = if (idx + 1 == viewMonth) FontWeight.Bold else FontWeight.Normal,
                                                color = if (idx + 1 == viewMonth) DggoNavy else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            viewMonth = idx + 1
                                            showMonthDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (showYearGrid) DggoGold.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clickable { showYearGrid = !showYearGrid }
                                .testTag("calendar_year_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = viewYear.toString(),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Choose year", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            if (viewMonth == 12) {
                                viewMonth = 1
                                viewYear = (viewYear + 1).coerceAtMost(2060)
                            } else {
                                viewMonth += 1
                            }
                        },
                        modifier = Modifier.testTag("calendar_next_month")
                    ) {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = "Next month", tint = DggoNavy)
                    }
                }

                HorizontalDivider()

                if (showYearGrid) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(availableYears) { yr ->
                            val isSelected = yr == viewYear
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) DggoNavy else Color.Transparent,
                                border = if (yr == today.year && !isSelected) BorderStroke(1.dp, DggoGold) else null,
                                modifier = Modifier
                                    .clickable {
                                        viewYear = yr
                                        showYearGrid = false
                                    }
                            ) {
                                Text(
                                    text = yr.toString(),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                        // Weekday Headers
                        Row(modifier = Modifier.fillMaxWidth()) {
                            WEEKDAY_HEADERS.forEach { dayName ->
                                Text(
                                    text = dayName,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))

                        val firstWeekday = dayOfWeekSundayZero(viewYear, viewMonth, 1)
                        val totalDays = daysInMonth(viewYear, viewMonth)
                        val totalCells = firstWeekday + totalDays
                        val rows = (totalCells + 6) / 7

                        for (row in 0 until rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                for (col in 0 until 7) {
                                    val cellIndex = row * 7 + col
                                    val dayNum = cellIndex - firstWeekday + 1
                                    if (dayNum in 1..totalDays) {
                                        val candidate = CalendarYmd(viewYear, viewMonth, dayNum)
                                        val isSelected = candidate == selected
                                        val isToday = candidate == today
                                        val isDisabled = (minDate != null && candidate < minDate) ||
                                            (maxDate != null && candidate > maxDate)

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> DggoNavy
                                                        isToday -> DggoGold.copy(alpha = 0.22f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .clickable(enabled = !isDisabled) {
                                                    selected = candidate
                                                }
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = when {
                                                    isSelected -> Color.White
                                                    isDisabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    isToday -> DggoNavy
                                                    else -> MaterialTheme.colorScheme.onSurface
                                                }
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        if (viewMonth == 2) {
                            Text(
                                text = if (isLeapYear(viewYear)) "$viewYear is a leap year (29 days in February)" else "28 days in February $viewYear",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            )
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val clamped = when {
                                minDate != null && today < minDate -> minDate
                                maxDate != null && today > maxDate -> maxDate
                                else -> today
                            }
                            selected = clamped
                            viewYear = clamped.year
                            viewMonth = clamped.month
                            showYearGrid = false
                        }
                    ) {
                        Text("Today", color = DggoNavy)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = { onConfirm(selected.toIso()) },
                            colors = ButtonDefaults.buttonColors(containerColor = DggoNavy, contentColor = Color.White),
                            modifier = Modifier.testTag("calendar_confirm_btn")
                        ) {
                            Text("Confirm")
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clickable read-only date input field that displays DD/MM/YYYY and opens DggoCalendarDatePickerDialog.
 */
@Composable
fun DggoDatePickerField(
    label: String,
    valueIso: String,
    onValueIsoChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    minIsoDate: String? = null,
    maxIsoDate: String? = null,
    allowClear: Boolean = false,
    isError: Boolean = false,
    supportingText: String? = null,
    testTag: String = "date_picker_field"
) {
    var open by remember { mutableStateOf(false) }
    val displayText = if (valueIso.isNotBlank()) formatIsoToDisplay(valueIso) else ""

    Box(modifier = modifier) {
        OutlinedTextField(
            value = displayText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            placeholder = { Text("DD/MM/YYYY") },
            singleLine = true,
            isError = isError,
            supportingText = supportingText?.let { msg -> { Text(msg) } },
            leadingIcon = {
                Icon(
                    Icons.Rounded.CalendarMonth,
                    contentDescription = "Open calendar for $label",
                    tint = DggoNavy
                )
            },
            trailingIcon = if (allowClear && valueIso.isNotBlank()) {
                {
                    IconButton(onClick = { onValueIsoChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear $label", modifier = Modifier.size(18.dp))
                    }
                }
            } else null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(end = if (allowClear && valueIso.isNotBlank()) 48.dp else 0.dp)
                .clickable { open = true }
        )
    }

    if (open) {
        DggoCalendarDatePickerDialog(
            title = label,
            initialIsoDate = valueIso,
            minIsoDate = minIsoDate,
            maxIsoDate = maxIsoDate,
            onDismiss = { open = false },
            onConfirm = { iso ->
                onValueIsoChange(iso)
                open = false
            }
        )
    }
}

/**
 * Side-by-side Start / End Date Range Picker with built-in End >= Start validation.
 */
@Composable
fun DggoDateRangePickerRow(
    startLabel: String = "Start Date",
    endLabel: String = "End Date",
    startIso: String,
    endIso: String,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val startYmd = parseIsoToYmd(startIso)
    val endYmd = parseIsoToYmd(endIso)
    val invalidRange = startYmd != null && endYmd != null && endYmd < startYmd

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DggoDatePickerField(
                label = startLabel,
                valueIso = startIso,
                onValueIsoChange = { newStart ->
                    onStartChange(newStart)
                },
                allowClear = true,
                modifier = Modifier.weight(1f),
                testTag = "range_start_date"
            )
            DggoDatePickerField(
                label = endLabel,
                valueIso = endIso,
                onValueIsoChange = onEndChange,
                minIsoDate = startIso.takeIf { it.isNotBlank() },
                allowClear = true,
                isError = invalidRange,
                modifier = Modifier.weight(1f),
                testTag = "range_end_date"
            )
        }
        if (invalidRange) {
            Text(
                text = "End date must be on or after start date.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
