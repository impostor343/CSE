package io.github.impostor343.cseroadmap.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

data class CurriculumMeta(
    val total: Int = 1179,
    val groupSize: Int = 30,
    val revisionOffsets: List<Int> = listOf(3, 7, 21, 45)
)

data class ModuleItem(
    val id: String,
    val name: String,
    val phase: String,
    val startDay: Int,
    val endDay: Int,
    val sessionCount: Int,
    val topicIds: List<String>,
    val overview: String = ""
)

data class TopicItem(
    val id: String,
    val name: String,
    val moduleId: String,
    val moduleName: String,
    val startDay: Int,
    val endDay: Int,
    val sessionDays: List<Int>,
    val goal: String = ""
)

data class SessionItem(
    val day: Int,
    val id: String,
    val phase: String,
    val moduleId: String,
    val moduleName: String,
    val topicId: String,
    val topicName: String,
    val title: String,
    val task: String = "",
    val build: String = "",
    val exitCheck: String = "",
    val deliverables: String = "",
    val estimatedTime: String = "",
    val prerequisites: String = "",
    val resourceHint: String = "",
    val milestone: String = "",
    val tags: List<String> = emptyList()
)

data class ProjectVersion(
    val id: String,
    val name: String,
    val day: Int?,
    val summary: String,
    val features: List<String>
)

data class ProjectItem(
    val id: String,
    val name: String,
    val tier: String,
    val summary: String,
    val stack: String,
    val moduleId: String,
    val firstMilestoneDay: Int?,
    val versions: List<ProjectVersion>
)

data class GuideEntry(
    val title: String,
    val subtitle: String,
    val body: String,
    val url: String = ""
)

data class ExtrasData(
    val sections: Map<String, List<GuideEntry>> = emptyMap()
)

data class CurriculumData(
    val meta: CurriculumMeta = CurriculumMeta(),
    val modules: List<ModuleItem> = emptyList(),
    val topics: List<TopicItem> = emptyList(),
    val sessions: List<SessionItem> = emptyList(),
    val projects: List<ProjectItem> = emptyList(),
    val extras: ExtrasData = ExtrasData(),
    val moduleBooks: Map<String, List<String>> = emptyMap(),
    val moduleIcons: Map<String, String> = emptyMap(),
    val topicIcons: Map<String, String> = emptyMap()
) {
    val sessionsByDay: Map<Int, SessionItem> by lazy { sessions.associateBy { it.day } }
    val modulesById: Map<String, ModuleItem> by lazy { modules.associateBy { it.id } }
    val topicsById: Map<String, TopicItem> by lazy { topics.associateBy { it.id } }
    val projectsById: Map<String, ProjectItem> by lazy { projects.associateBy { it.id } }
    val sessionsByModule: Map<String, List<SessionItem>> by lazy { sessions.groupBy { it.moduleId } }
    val topicsByModule: Map<String, List<TopicItem>> by lazy { topics.groupBy { it.moduleId } }

    fun session(day: Int): SessionItem? = sessionsByDay[day]
    fun module(id: String): ModuleItem? = modulesById[id]
    fun topic(id: String): TopicItem? = topicsById[id]
    fun project(id: String): ProjectItem? = projectsById[id]
    fun moduleIconKey(id: String): String = moduleIcons[id] ?: "book"
    fun topicIconKey(id: String, fallbackModuleId: String = ""): String =
        topicIcons[id] ?: moduleIcons[fallbackModuleId] ?: "book"
}

data class QuestionItem(
    val id: String,
    val moduleId: String,
    val moduleName: String,
    val topicId: String,
    val topicName: String,
    val day: Int?,
    val difficulty: String,
    val type: String,
    val prompt: String,
    val hint: String,
    val answer: String,
    val tags: List<String>
)

data class TopicProjectItem(
    val id: String,
    val topicId: String,
    val topicName: String,
    val moduleId: String,
    val moduleName: String,
    val tier: String,
    val title: String,
    val summary: String,
    val deliverables: String,
    val stack: String
)

data class LibraryCategory(
    val id: String,
    val name: String,
    val description: String = ""
)

data class LibraryBook(
    val id: String,
    val areas: List<String>,
    val title: String,
    val author: String,
    val url: String,
    val pdf: String,
    val kind: String,
    val level: String,
    val license: String,
    val note: String
)

data class FreeResourceItem(
    val id: String,
    val area: String,
    val name: String,
    val url: String,
    val pdf: String
)

data class LibraryCatalog(
    val categories: List<LibraryCategory> = emptyList(),
    val books: List<LibraryBook> = emptyList(),
    val freeResources: List<FreeResourceItem> = emptyList()
) {
    val booksById: Map<String, LibraryBook> by lazy { books.associateBy { it.id } }
}

/**
 * Compact display title helper preserving original Bytewise readability while letting users tap to expand.
 */
object TitleShortener {
    private val prefixPattern = Regex("^(Day\\s*\\d+\\s*[:\\-–—]\\s*|Session\\s*\\d+\\s*[:\\-–—]\\s*)", RegexOption.IGNORE_CASE)

    fun shorten(raw: String, maxChars: Int = 58): String {
        val cleaned = raw.trim().replace(prefixPattern, "").replace(Regex("\\s+"), " ")
        if (cleaned.length <= maxChars) return cleaned
        val cut = cleaned.substring(0, maxChars)
        val lastSpace = cut.lastIndexOf(' ')
        return if (lastSpace > maxChars / 2) cut.substring(0, lastSpace).trimEnd(',', ';', ':', '-') + "…"
        else cut.trimEnd() + "…"
    }

    fun isTruncated(raw: String, maxChars: Int = 58): Boolean =
        raw.trim().replace(prefixPattern, "").length > maxChars
}

/**
 * Thread-safe local date & time helpers without relying on java.time desugaring quirks.
 */
object DateUtils {
    private val isoDatePattern = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun isIsoDate(value: String?): Boolean = value != null && isoDatePattern.matches(value.trim())

    fun todayIso(): String = formatIsoDate(Date())

    fun nowIsoUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    fun nowLocalTime(): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return fmt.format(Date())
    }

    fun formatIsoDate(date: Date): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(date)
    }

    fun parseIsoDate(iso: String): Calendar? {
        if (!isIsoDate(iso)) return null
        return try {
            val parts = iso.split("-")
            Calendar.getInstance().apply {
                set(Calendar.YEAR, parts[0].toInt())
                set(Calendar.MONTH, parts[1].toInt() - 1)
                set(Calendar.DAY_OF_MONTH, parts[2].toInt())
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun addDays(iso: String, deltaDays: Int): String {
        val cal = parseIsoDate(iso) ?: Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return formatIsoDate(cal.time)
    }

    fun daysBetween(fromIso: String, toIso: String): Int {
        val a = parseIsoDate(fromIso) ?: return 0
        val b = parseIsoDate(toIso) ?: return 0
        val diffMs = b.timeInMillis - a.timeInMillis
        return Math.round(diffMs.toDouble() / 86_400_000.0).toInt()
    }

    fun isWeekend(iso: String): Boolean {
        val cal = parseIsoDate(iso) ?: return false
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
    }

    fun formatHumanDate(iso: String): String {
        val today = todayIso()
        val delta = daysBetween(today, iso)
        val cal = parseIsoDate(iso) ?: return iso
        val shortFmt = SimpleDateFormat("EEE, MMM d", Locale.US).format(cal.time)
        return when (delta) {
            0 -> "Today · $shortFmt"
            1 -> "Tomorrow · $shortFmt"
            -1 -> "Yesterday · $shortFmt"
            else -> shortFmt
        }
    }

    fun formatMonthYear(year: Int, monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    }

    fun formatShortDate(iso: String): String {
        val cal = parseIsoDate(iso) ?: return iso
        return SimpleDateFormat("MMM d", Locale.US).format(cal.time)
    }

    fun formatRelativeDays(delta: Int): String = when {
        delta == 0 -> "Today"
        delta == 1 -> "Tomorrow"
        delta == -1 -> "Yesterday"
        delta > 1 -> "In $delta d"
        else -> "${abs(delta)}d ago"
    }

    fun formatMinutes(minutes: Int): String {
        if (minutes <= 0) return "0m"
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}h ${m}m"
            h > 0 -> "${h}h"
            else -> "${m}m"
        }
    }

    fun formatTimerSeconds(totalSec: Int): String {
        val clamped = totalSec.coerceAtLeast(0)
        val m = clamped / 60
        val s = clamped % 60
        return String.format(Locale.US, "%02d:%02d", m, s)
    }
}
