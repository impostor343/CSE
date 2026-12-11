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
    val goal: String = "",
    val projectIds: List<String> = emptyList()
)

data class TopicSelfCheckSkill(
    val id: String,
    val statement: String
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
    val outcome: String = "",
    val task: String = "",
    val build: String = "",
    val mastery: String = "",
    val exitCheck: String = "",
    val deliverables: String = "",
    val estimatedTime: String = "",
    val prerequisites: String = "",
    val resourceHint: String = "",
    val milestone: String = "",
    val questionIds: List<String> = emptyList(),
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
    val sessionsByTopic: Map<String, List<SessionItem>> by lazy { sessions.groupBy { it.topicId } }

    fun session(day: Int): SessionItem? = sessionsByDay[day]
    fun module(id: String): ModuleItem? = modulesById[id]
    fun topic(id: String): TopicItem? = topicsById[id]
    fun project(id: String): ProjectItem? = projectsById[id]
    fun moduleIconKey(id: String): String = moduleIcons[id] ?: "book"
    fun topicIconKey(id: String, fallbackModuleId: String = ""): String =
        topicIcons[id] ?: moduleIcons[fallbackModuleId] ?: "book"

    /**
     * Returns questions strictly corresponding to the selected topic.
     * Matches exact topicId first, plus any questions explicitly linked via the topic's session questionIds.
     * Never falls back to random or unrelated topics.
     */
    fun questionsForTopic(topicId: String, allQuestions: List<QuestionItem>): List<QuestionItem> {
        if (allQuestions.isEmpty()) return emptyList()
        val topic = topicsById[topicId] ?: return emptyList()
        val topicSessions = sessionsByTopic[topicId].orEmpty()
        val explicitQuestionIds = topicSessions.flatMap { it.questionIds }.toSet()
        val topicDaysSet = topic.sessionDays.toSet()

        val seen = linkedSetOf<String>()
        val result = mutableListOf<QuestionItem>()

        // 1. Exact topicId match
        allQuestions.forEach { q ->
            if (q.topicId == topicId && seen.add(q.id)) {
                result.add(q)
            }
        }
        // 2. Explicitly referenced by a session inside this topic
        if (explicitQuestionIds.isNotEmpty()) {
            allQuestions.forEach { q ->
                if (q.id in explicitQuestionIds && seen.add(q.id)) {
                    result.add(q)
                }
            }
        }
        // 3. Curated module-level questions tagged specifically to this topic's session days
        if (topicDaysSet.isNotEmpty()) {
            allQuestions.forEach { q ->
                if (q.moduleId == topic.moduleId &&
                    q.topicId == topic.moduleId &&
                    q.sessionDays.any { it in topicDaysSet } &&
                    seen.add(q.id)
                ) {
                    result.add(q)
                }
            }
        }
        return result
    }

    /**
     * Generates deterministic, practical "Can I do this?" self-check statements derived directly
     * from the topic's real curriculum sessions, outcome, mastery criteria, and topic questions.
     */
    fun selfCheckSkillsForTopic(
        topicId: String,
        topicQuestions: List<QuestionItem> = emptyList()
    ): List<TopicSelfCheckSkill> {
        val topic = topicsById[topicId] ?: return emptyList()
        val topicSessions = sessionsByTopic[topicId].orEmpty().sortedBy { it.day }
        val cleanName = topic.name.trim().trimEnd('.', ':', ';')
        val statements = linkedSetOf<String>()

        // 1. Core concept mental model from the topic itself
        statements.add("Can I explain $cleanName clearly from first principles without looking at notes?")

        // 2. Concrete session focus skills (extract distinct session angles after "—" when present)
        val angles = topicSessions.mapNotNull { s ->
            val parts = s.title.split("—", " - ", ": ")
            if (parts.size >= 2) parts.last().trim().trimEnd('.') else null
        }.filter { it.length in 6..72 }.distinct()

        angles.take(2).forEach { angle ->
            val lower = angle.replaceFirstChar { it.lowercase() }
            statements.add("Can I apply $cleanName in practice ($lower)?")
        }

        // 3. Real curriculum outcome or mastery criteria
        val rawOutcome = topic.goal.ifBlank { topicSessions.firstOrNull()?.outcome.orEmpty() }
        if (rawOutcome.isNotBlank()) {
            val firstClause = rawOutcome.split(";", ".").firstOrNull()?.trim().orEmpty()
            if (firstClause.length in 12..110) {
                val lowered = firstClause.replaceFirstChar { it.lowercase() }
                statements.add("Can I $lowered?")
            }
        }

        // 4. Real question acceptance criteria or troubleshooting edge case
        val firstCriteria = topicQuestions
            .map { it.acceptanceCriteria.trim().trimEnd('.') }
            .firstOrNull { it.length in 14..110 }
        if (firstCriteria != null) {
            val lowered = firstCriteria.replaceFirstChar { it.lowercase() }
            statements.add("Can I verify my solution: $lowered?")
        } else {
            statements.add("Can I implement a small working example and test boundary or failure cases for $cleanName?")
        }

        // 5. Ensure at least 4 crisp practical statements (cap at 5 so self-check stays focused)
        if (statements.size < 4) {
            statements.add("Can I spot common mistakes, trade-offs, and debugging steps for $cleanName?")
        }
        if (statements.size < 4) {
            statements.add("Can I solve a fresh problem on $cleanName independently before checking hints?")
        }

        return statements.take(5).mapIndexed { index, text ->
            TopicSelfCheckSkill(
                id = "${topic.id}::skill_$index",
                statement = text
            )
        }
    }
}

data class QuestionItem(
    val id: String,
    val moduleId: String,
    val moduleName: String,
    val topicId: String,
    val topicName: String,
    val day: Int?,
    val title: String = "",
    val difficulty: String,
    val type: String,
    val prompt: String,
    val acceptanceCriteria: String = "",
    val hint: String = "",
    val answer: String = "",
    val how: String = "",
    val platform: String = "",
    val url: String = "",
    val estimatedMinutes: Int = 0,
    val prerequisites: String = "",
    val sessionDays: List<Int> = emptyList(),
    val tags: List<String> = emptyList()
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
