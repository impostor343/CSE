package io.github.impostor343.cseroadmap.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Dual-mode date-wise schedule engine:
 * 1) Interactive Manual Builder (no AI required): auto-distribute by pace/weekends, add/remove dates,
 *    move/assign sessions, shift schedule, set day focus.
 * 2) AI Prompt Builder + Lenient JSON/Reply Parser + .json Export compatible with original Bytewise plans.
 */
object PlannerLogic {

    data class ManualPlanConfig(
        val startDate: String = DateUtils.todayIso(),
        val sessionsPerDay: Int = 1,
        val skipWeekends: Boolean = false,
        val includeCompleted: Boolean = false,
        val includeHeldOrSkipped: Boolean = false,
        val focusNote: String = ""
    )

    fun buildManualPlan(
        module: ModuleItem,
        sessions: List<SessionItem>,
        uiState: BytewiseUiState,
        config: ManualPlanConfig
    ): ModulePlanRecord {
        val eligible = sessions
            .sortedBy { it.day }
            .filter { s ->
                val done = uiState.isDayCompleted(s.day)
                val st = uiState.effectiveSessionStatus(s.day)
                val heldOrSkipped = st == SessionStatus.ON_HOLD || st == SessionStatus.SKIPPED
                (config.includeCompleted || !done) && (config.includeHeldOrSkipped || !heldOrSkipped)
            }

        val perDay = config.sessionsPerDay.coerceIn(1, 6)
        val entries = mutableListOf<PlanDateEntry>()
        var cursorDate = if (DateUtils.isIsoDate(config.startDate)) config.startDate else DateUtils.todayIso()

        var idx = 0
        while (idx < eligible.size) {
            if (config.skipWeekends && DateUtils.isWeekend(cursorDate)) {
                cursorDate = DateUtils.addDays(cursorDate, 1)
                continue
            }
            val batch = eligible.subList(idx, (idx + perDay).coerceAtMost(eligible.size))
            val topicHint = batch.map { it.topicName }.distinct().take(2).joinToString(" · ")
            entries.add(
                PlanDateEntry(
                    date = cursorDate,
                    days = batch.map { it.day },
                    focus = config.focusNote.ifBlank { topicHint }
                )
            )
            idx += batch.size
            cursorDate = DateUtils.addDays(cursorDate, 1)
        }

        val start = entries.firstOrNull()?.date ?: config.startDate
        val end = entries.lastOrNull()?.date ?: start
        val paceLabel = buildString {
            append("$perDay/day")
            if (config.skipWeekends) append(" · weekdays")
            append(" · ${eligible.size} sessions")
        }

        return ModulePlanRecord(
            moduleId = module.id,
            moduleName = module.name,
            startDate = start,
            endDate = end,
            paceSummary = paceLabel,
            reason = "Manual date-wise plan",
            source = "manual",
            entries = entries,
            updatedAt = DateUtils.nowIsoUtc()
        )
    }

    fun shiftPlan(plan: ModulePlanRecord, deltaDays: Int): ModulePlanRecord {
        if (deltaDays == 0 || plan.entries.isEmpty()) return plan
        val shifted = plan.entries.map { entry ->
            entry.copy(date = DateUtils.addDays(entry.date, deltaDays))
        }.sortedBy { it.date }
        return plan.copy(
            startDate = shifted.first().date,
            endDate = shifted.last().date,
            entries = shifted,
            updatedAt = DateUtils.nowIsoUtc()
        )
    }

    fun assignDayToDate(
        existingPlan: ModulePlanRecord?,
        module: ModuleItem,
        day: Int,
        targetDate: String,
        focus: String = ""
    ): ModulePlanRecord {
        val cleaned = existingPlan?.entries
            ?.mapNotNull { entry ->
                val kept = entry.days.filter { it != day }
                if (kept.isEmpty()) null else entry.copy(days = kept)
            }
            ?.toMutableList()
            ?: mutableListOf()

        val existingIdx = cleaned.indexOfFirst { it.date == targetDate }
        if (existingIdx >= 0) {
            val cur = cleaned[existingIdx]
            cleaned[existingIdx] = cur.copy(
                days = (cur.days + day).distinct().sorted(),
                focus = if (focus.isNotBlank()) focus else cur.focus
            )
        } else {
            cleaned.add(PlanDateEntry(date = targetDate, days = listOf(day), focus = focus))
        }

        val sorted = cleaned.sortedBy { it.date }
        val start = sorted.firstOrNull()?.date ?: targetDate
        val end = sorted.lastOrNull()?.date ?: targetDate
        val totalDays = sorted.sumOf { it.days.size }

        return ModulePlanRecord(
            moduleId = module.id,
            moduleName = module.name,
            startDate = start,
            endDate = end,
            paceSummary = "$totalDays scheduled across ${sorted.size} date(s)",
            reason = existingPlan?.reason?.ifBlank { "Manual schedule" } ?: "Manual schedule",
            source = existingPlan?.source ?: "manual",
            entries = sorted,
            updatedAt = DateUtils.nowIsoUtc()
        )
    }

    fun removeDayFromPlan(plan: ModulePlanRecord, day: Int): ModulePlanRecord? {
        val remaining = plan.entries.mapNotNull { entry ->
            val kept = entry.days.filter { it != day }
            if (kept.isEmpty()) null else entry.copy(days = kept)
        }.sortedBy { it.date }
        if (remaining.isEmpty()) return null
        return plan.copy(
            startDate = remaining.first().date,
            endDate = remaining.last().date,
            entries = remaining,
            updatedAt = DateUtils.nowIsoUtc()
        )
    }

    /**
     * Reflows all incomplete sessions scheduled before today into upcoming dates starting from today
     * while preserving already-completed sessions on their original dates.
     */
    fun rebalancePlanFromToday(
        plan: ModulePlanRecord,
        completedDays: Set<Int>,
        todayIso: String = DateUtils.todayIso(),
        maxPerDay: Int = 2
    ): Pair<ModulePlanRecord, Int> {
        val overdueDays = mutableListOf<Int>()
        val keptEntries = mutableListOf<PlanDateEntry>()

        for (entry in plan.entries.sortedBy { it.date }) {
            if (entry.date < todayIso) {
                val doneHere = entry.days.filter { it in completedDays }
                val missedHere = entry.days.filter { it !in completedDays }
                overdueDays.addAll(missedHere)
                if (doneHere.isNotEmpty()) {
                    keptEntries.add(entry.copy(days = doneHere))
                }
            } else {
                keptEntries.add(entry)
            }
        }
        if (overdueDays.isEmpty()) return plan to 0

        val byDate = keptEntries.associateBy { it.date }.toMutableMap()
        var cursor = todayIso
        val cap = maxPerDay.coerceIn(1, 5)
        for (day in overdueDays.distinct().sorted()) {
            while ((byDate[cursor]?.days?.size ?: 0) >= cap) {
                cursor = DateUtils.addDays(cursor, 1)
            }
            val cur = byDate[cursor]
            byDate[cursor] = if (cur != null) {
                cur.copy(days = (cur.days + day).distinct().sorted())
            } else {
                PlanDateEntry(date = cursor, days = listOf(day), focus = "Catch-up rebalance")
            }
        }
        val sorted = byDate.values.sortedBy { it.date }
        val updated = plan.copy(
            startDate = sorted.first().date,
            endDate = sorted.last().date,
            entries = sorted,
            updatedAt = DateUtils.nowIsoUtc()
        )
        return updated to overdueDays.size
    }

    fun buildAiPrompt(
        module: ModuleItem,
        sessions: List<SessionItem>,
        uiState: BytewiseUiState,
        startDate: String,
        targetPace: String,
        constraints: String
    ): String {
        val remaining = sessions.sortedBy { it.day }.filter { !uiState.isDayCompleted(it.day) }
        val sb = StringBuilder()
        sb.appendLine("Create a realistic date-wise study plan for my Bytewise CSE Roadmap module.")
        sb.appendLine("Module: ${module.id} — ${module.name} (${remaining.size} remaining of ${sessions.size} sessions)")
        sb.appendLine("Start date: $startDate")
        if (targetPace.isNotBlank()) sb.appendLine("Preferred pace: $targetPace")
        if (constraints.isNotBlank()) sb.appendLine("Constraints: $constraints")
        sb.appendLine()
        sb.appendLine("Sessions to schedule (day | title | time):")
        remaining.forEach { s ->
            sb.appendLine("${s.day} | ${TitleShortener.shorten(s.title, 70)} | ${s.estimatedTime}")
        }
        sb.appendLine()
        sb.appendLine("Return ONLY valid JSON (no prose outside the JSON block) in this exact shape:")
        sb.appendLine(
            """
            {
              "moduleId": "${module.id}",
              "moduleName": "${module.name}",
              "paceSummary": "short summary",
              "reason": "why this pacing works",
              "plan": [
                { "date": "YYYY-MM-DD", "days": [1, 2], "focus": "short daily focus" }
              ]
            }
            """.trimIndent()
        )
        return sb.toString()
    }

    fun exportPlanJson(plan: ModulePlanRecord): String {
        val arr = JSONArray()
        plan.entries.sortedBy { it.date }.forEach { entry ->
            arr.put(JSONObject().apply {
                put("date", entry.date)
                put("days", JSONArray(entry.days))
                put("focus", entry.focus)
            })
        }
        return JSONObject().apply {
            put("format", "bytewise-module-plan")
            put("version", 1)
            put("moduleId", plan.moduleId)
            put("moduleName", plan.moduleName)
            put("startDate", plan.startDate)
            put("endDate", plan.endDate)
            put("paceSummary", plan.paceSummary)
            put("reason", plan.reason)
            put("source", plan.source)
            put("plan", arr)
            put("updatedAt", plan.updatedAt.ifEmpty { DateUtils.nowIsoUtc() })
        }.toString(2)
    }

    /**
     * Leniently parses pasted ChatGPT/Claude replies or exported .json plan files.
     */
    fun parseAiOrJsonPlan(
        rawText: String,
        fallbackModule: ModuleItem,
        curriculum: CurriculumData
    ): Result<ModulePlanRecord> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Paste a JSON plan first."))

        // Extract JSON object from markdown code fences or prose
        val extracted = extractJsonBlock(trimmed)
        return try {
            val obj = JSONObject(extracted)
            val modId = obj.optString("moduleId", "").ifBlank { fallbackModule.id }
            val resolvedMod = curriculum.module(modId) ?: fallbackModule
            val arr = obj.optJSONArray("plan")
                ?: obj.optJSONArray("entries")
                ?: obj.optJSONArray("schedule")
                ?: obj.optJSONArray("dates")
                ?: return Result.failure(IllegalArgumentException("Missing 'plan' or 'entries' array in JSON."))

            val byDate = linkedMapOf<String, Pair<MutableList<Int>, String>>()
            val seenDays = hashSetOf<Int>()
            val maxDay = curriculum.sessions.size.coerceAtLeast(1179)

            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val date = item.optString("date", item.optString("scheduledDate", "")).trim()
                if (!DateUtils.isIsoDate(date)) continue
                val focus = item.optString("focus", item.optString("dayFocus", item.optString("note", ""))).trim()

                val parsedDays = mutableListOf<Int>()
                val daysArr = item.optJSONArray("days") ?: item.optJSONArray("sessions")
                if (daysArr != null) {
                    for (j in 0 until daysArr.length()) {
                        val rawVal = daysArr.opt(j)
                        val d = when (rawVal) {
                            is Number -> rawVal.toInt()
                            is String -> Regex("\\d+").find(rawVal)?.value?.toIntOrNull() ?: 0
                            is JSONObject -> rawVal.optInt("day", 0)
                            else -> 0
                        }
                        if (d in 1..maxDay && seenDays.add(d)) parsedDays.add(d)
                    }
                } else {
                    val singleDay = item.optInt("day", 0)
                    if (singleDay in 1..maxDay && seenDays.add(singleDay)) parsedDays.add(singleDay)
                }

                if (parsedDays.isNotEmpty()) {
                    val existing = byDate[date]
                    if (existing != null) {
                        existing.first.addAll(parsedDays)
                    } else {
                        byDate[date] = parsedDays to focus
                    }
                }
            }

            if (byDate.isEmpty()) {
                return Result.failure(IllegalArgumentException("No valid YYYY-MM-DD dates with session numbers found."))
            }

            val entries = byDate.entries
                .sortedBy { it.key }
                .map { (date, pair) ->
                    PlanDateEntry(date = date, days = pair.first.distinct(), focus = pair.second)
                }
            val totalScheduled = entries.sumOf { it.days.size }

            Result.success(
                ModulePlanRecord(
                    moduleId = resolvedMod.id,
                    moduleName = resolvedMod.name,
                    startDate = entries.first().date,
                    endDate = entries.last().date,
                    paceSummary = obj.optString("paceSummary", "$totalScheduled sessions · ${entries.size} days"),
                    reason = obj.optString("reason", "Imported plan"),
                    source = "ai",
                    entries = entries,
                    updatedAt = DateUtils.nowIsoUtc()
                )
            )
        } catch (ex: Exception) {
            Result.failure(IllegalArgumentException("Could not parse plan JSON: ${ex.message}"))
        }
    }

    private fun extractJsonBlock(text: String): String {
        val fenced = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(text)
        if (fenced != null) return fenced.groupValues[1].trim()
        val firstBrace = text.indexOf('{')
        val lastBrace = text.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            return text.substring(firstBrace, lastBrace + 1)
        }
        return text
    }
}
