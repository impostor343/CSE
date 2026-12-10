package io.github.impostor343.cseroadmap.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fast, lenient asset JSON loader for Bytewise curriculum, library, practice bank, and topic projects.
 * Uses org.json directly to handle mixed/optional field shapes cleanly without reflection overhead.
 */
object CurriculumAssetLoader {

    private fun readAssetText(context: Context, path: String): String? {
        return try {
            context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    private fun JSONObject.str(vararg keys: String, fallback: String = ""): String {
        for (k in keys) {
            if (!isNull(k)) {
                val v = optString(k, "").trim()
                if (v.isNotEmpty()) return v
            }
        }
        return fallback
    }

    private fun JSONObject.nullableInt(vararg keys: String): Int? {
        for (k in keys) {
            if (!isNull(k)) {
                val raw = opt(k)
                when (raw) {
                    is Number -> {
                        val n = raw.toInt()
                        if (n > 0) return n
                    }
                    is String -> {
                        val digits = Regex("\\d+").find(raw)?.value?.toIntOrNull()
                        if (digits != null && digits > 0) return digits
                    }
                }
            }
        }
        return null
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val out = ArrayList<String>(length())
        for (i in 0 until length()) {
            val s = optString(i, "").trim()
            if (s.isNotEmpty()) out.add(s)
        }
        return out
    }

    private fun JSONArray?.toIntList(): List<Int> {
        if (this == null) return emptyList()
        val out = ArrayList<Int>(length())
        for (i in 0 until length()) {
            val n = optInt(i, -1)
            if (n > 0) out.add(n)
        }
        return out
    }

    suspend fun loadCoreCurriculum(context: Context): CurriculumData = withContext(Dispatchers.IO) {
        val raw = readAssetText(context, "data/curriculum.json") ?: return@withContext CurriculumData()
        val root = JSONObject(raw)

        val metaObj = root.optJSONObject("meta")
        val revArr = metaObj?.optJSONArray("revisionOffsets").toIntList()
        val meta = CurriculumMeta(
            total = metaObj?.optInt("total", 1179) ?: 1179,
            groupSize = metaObj?.optInt("groupSize", 30) ?: 30,
            revisionOffsets = if (revArr.isNotEmpty()) revArr else listOf(3, 7, 21, 45)
        )

        val sessionsArr = root.optJSONArray("sessions")
        val sessions = ArrayList<SessionItem>(sessionsArr?.length() ?: 0)
        if (sessionsArr != null) {
            for (i in 0 until sessionsArr.length()) {
                val obj = sessionsArr.optJSONObject(i) ?: continue
                val day = obj.optInt("day", i + 1)
                val tags = obj.optJSONArray("tags").toStringList()
                val rawDeliverables = when (val d = obj.opt("deliverables")) {
                    is JSONArray -> d.toStringList().joinToString("\n• ", prefix = "• ")
                    is String -> d.trim()
                    else -> ""
                }
                val rawExit = when (val e = obj.opt("exitCheck")) {
                    is JSONArray -> e.toStringList().joinToString("\n")
                    is String -> e.trim()
                    else -> obj.str("exit_check", "check", "verify")
                }
                sessions.add(
                    SessionItem(
                        day = day,
                        id = obj.str("id", fallback = "D%04d".format(day)),
                        phase = obj.str("phase", "stage"),
                        moduleId = obj.str("moduleId", "module_id"),
                        moduleName = obj.str("moduleName", "module", "module_name"),
                        topicId = obj.str("topicId", "topic_id"),
                        topicName = obj.str("topicName", "topic", "topic_name"),
                        title = obj.str("title", "name", fallback = "Day $day"),
                        task = obj.str("task", "study", "focus", "description", "summary"),
                        build = obj.str("build", "practice", "projectTask", "handsOn"),
                        exitCheck = rawExit,
                        deliverables = rawDeliverables,
                        estimatedTime = obj.str("estimatedTime", "time", "duration", fallback = "60–90m"),
                        prerequisites = obj.str("prerequisites", "prereq"),
                        resourceHint = obj.str("resourceHint", "resources", "reference"),
                        milestone = obj.str("milestone", "projectMilestone"),
                        tags = tags
                    )
                )
            }
        }
        sessions.sortBy { it.day }

        val sessionsByModule = sessions.groupBy { it.moduleId }
        val sessionsByTopic = sessions.groupBy { it.topicId }

        val topicsArr = root.optJSONArray("topics")
        val topics = ArrayList<TopicItem>(topicsArr?.length() ?: 0)
        if (topicsArr != null) {
            for (i in 0 until topicsArr.length()) {
                val obj = topicsArr.optJSONObject(i) ?: continue
                val id = obj.str("id", fallback = "T${i + 1}")
                val topicSessions = sessionsByTopic[id].orEmpty()
                val days = obj.optJSONArray("days").toIntList().ifEmpty { topicSessions.map { it.day } }
                topics.add(
                    TopicItem(
                        id = id,
                        name = obj.str("name", "title", fallback = id),
                        moduleId = obj.str("moduleId", "module_id", fallback = topicSessions.firstOrNull()?.moduleId.orEmpty()),
                        moduleName = obj.str("moduleName", "module", fallback = topicSessions.firstOrNull()?.moduleName.orEmpty()),
                        startDay = obj.optInt("startDay", days.minOrNull() ?: 1),
                        endDay = obj.optInt("endDay", days.maxOrNull() ?: 1),
                        sessionDays = days,
                        goal = obj.str("goal", "summary", "description")
                    )
                )
            }
        }

        val modulesArr = root.optJSONArray("modules")
        val modules = ArrayList<ModuleItem>(modulesArr?.length() ?: 0)
        if (modulesArr != null) {
            for (i in 0 until modulesArr.length()) {
                val obj = modulesArr.optJSONObject(i) ?: continue
                val id = obj.str("id", fallback = "M${i + 1}")
                val modSessions = sessionsByModule[id].orEmpty()
                val modTopics = topics.filter { it.moduleId == id }.map { it.id }
                val startDay = obj.optInt("startDay", modSessions.minOfOrNull { it.day } ?: 1)
                val endDay = obj.optInt("endDay", modSessions.maxOfOrNull { it.day } ?: startDay)
                modules.add(
                    ModuleItem(
                        id = id,
                        name = obj.str("name", "title", fallback = id),
                        phase = obj.str("phase", "stage", fallback = modSessions.firstOrNull()?.phase.orEmpty()),
                        startDay = startDay,
                        endDay = endDay,
                        sessionCount = obj.optInt("count", modSessions.size).coerceAtLeast(modSessions.size),
                        topicIds = obj.optJSONArray("topicIds").toStringList().ifEmpty { modTopics },
                        overview = obj.str("overview", "summary", "description")
                    )
                )
            }
        }

        val projectsArr = root.optJSONArray("projects")
        val projects = ArrayList<ProjectItem>(projectsArr?.length() ?: 0)
        if (projectsArr != null) {
            for (i in 0 until projectsArr.length()) {
                val obj = projectsArr.optJSONObject(i) ?: continue
                val id = obj.str("id", fallback = "P${i + 1}")
                val versArr = obj.optJSONArray("versions")
                val versions = ArrayList<ProjectVersion>(versArr?.length() ?: 0)
                if (versArr != null) {
                    for (j in 0 until versArr.length()) {
                        val vObj = versArr.optJSONObject(j) ?: continue
                        val vId = vObj.str("id", fallback = "${id}_v${j + 1}")
                        val featArr = vObj.optJSONArray("features").toStringList()
                            .ifEmpty { vObj.optJSONArray("deliverables").toStringList() }
                        versions.add(
                            ProjectVersion(
                                id = vId,
                                name = vObj.str("name", "version", "title", fallback = "v${j + 1}"),
                                day = vObj.nullableInt("day", "milestoneDay"),
                                summary = vObj.str("summary", "scope", "goal", "description"),
                                features = featArr
                            )
                        )
                    }
                }
                projects.add(
                    ProjectItem(
                        id = id,
                        name = obj.str("name", "title", fallback = id),
                        tier = obj.str("tier", "size", "level", fallback = "Medium"),
                        summary = obj.str("summary", "description", "goal"),
                        stack = obj.str("stack", "tech", "languages"),
                        moduleId = obj.str("moduleId", "module_id"),
                        firstMilestoneDay = obj.nullableInt("firstMilestoneDay", "startDay", "day"),
                        versions = versions
                    )
                )
            }
        }

        val extrasMap = linkedMapOf<String, List<GuideEntry>>()
        val extrasObj = root.optJSONObject("extras")
        if (extrasObj != null) {
            val keys = extrasObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val arr = extrasObj.optJSONArray(key)
                if (arr != null && arr.length() > 0) {
                    val entries = ArrayList<GuideEntry>(arr.length())
                    for (i in 0 until arr.length()) {
                        val rawItem = arr.opt(i)
                        when (rawItem) {
                            is JSONObject -> {
                                val title = rawItem.str("title", "name", "topic", "item", "label", "area", fallback = "Guide ${i + 1}")
                                val subtitle = rawItem.str("category", "type", "when", "phase", "level", "role")
                                val bodyParts = mutableListOf<String>()
                                val primaryBody = rawItem.str("description", "summary", "notes", "note", "body", "details", "command", "purpose", "action", "rule")
                                if (primaryBody.isNotEmpty()) bodyParts.add(primaryBody)
                                val extraKeys = rawItem.keys()
                                while (extraKeys.hasNext()) {
                                    val ek = extraKeys.next()
                                    if (ek in setOf("title", "name", "topic", "item", "label", "area", "category", "type", "when", "phase", "level", "role", "description", "summary", "notes", "note", "body", "details", "command", "purpose", "action", "rule", "url", "link")) continue
                                    val ev = rawItem.optString(ek, "").trim()
                                    if (ev.isNotEmpty() && !ev.startsWith("[") && !ev.startsWith("{")) {
                                        bodyParts.add("${ek.replaceFirstChar { it.uppercase() }}: $ev")
                                    }
                                }
                                entries.add(
                                    GuideEntry(
                                        title = title,
                                        subtitle = subtitle,
                                        body = bodyParts.joinToString("\n"),
                                        url = rawItem.str("url", "link")
                                    )
                                )
                            }
                            is String -> {
                                if (rawItem.isNotBlank()) {
                                    entries.add(GuideEntry(title = rawItem.trim(), subtitle = "", body = ""))
                                }
                            }
                        }
                    }
                    if (entries.isNotEmpty()) extrasMap[key] = entries
                }
            }
        }

        // Load module -> books mapping
        val moduleBooks = linkedMapOf<String, List<String>>()
        readAssetText(context, "data/module-books.json")?.let { mbRaw ->
            try {
                val mbRoot = JSONObject(mbRaw)
                val modsObj = mbRoot.optJSONObject("modules") ?: mbRoot
                val keys = modsObj.keys()
                while (keys.hasNext()) {
                    val modId = keys.next()
                    val arr = modsObj.optJSONArray(modId)
                    if (arr != null) {
                        moduleBooks[modId] = arr.toStringList()
                    }
                }
            } catch (_: Exception) {
            }
        }

        // Load module & topic icon assignments from topic-module-icons.json
        val moduleIcons = linkedMapOf<String, String>()
        val topicIcons = linkedMapOf<String, String>()
        readAssetText(context, "data/topic-module-icons.json")?.let { iconRaw ->
            try {
                val iconRoot = JSONObject(iconRaw)
                iconRoot.optJSONObject("moduleIcons")?.let { mObj ->
                    val mKeys = mObj.keys()
                    while (mKeys.hasNext()) {
                        val id = mKeys.next()
                        val entry = mObj.opt(id)
                        val iconName = when (entry) {
                            is JSONObject -> entry.optString("icon", "").trim()
                            is String -> entry.trim()
                            else -> ""
                        }
                        if (iconName.isNotEmpty()) moduleIcons[id] = iconName
                    }
                }
                iconRoot.optJSONObject("topicIcons")?.let { tObj ->
                    val tKeys = tObj.keys()
                    while (tKeys.hasNext()) {
                        val id = tKeys.next()
                        val entry = tObj.opt(id)
                        val iconName = when (entry) {
                            is JSONObject -> entry.optString("icon", "").trim()
                            is String -> entry.trim()
                            else -> ""
                        }
                        if (iconName.isNotEmpty()) topicIcons[id] = iconName
                    }
                }
            } catch (_: Exception) {
            }
        }

        CurriculumData(
            meta = meta.copy(total = sessions.size.coerceAtLeast(meta.total)),
            modules = modules,
            topics = topics,
            sessions = sessions,
            projects = projects,
            extras = ExtrasData(extrasMap),
            moduleBooks = moduleBooks,
            moduleIcons = moduleIcons,
            topicIcons = topicIcons
        )
    }

    suspend fun loadLibraryCatalog(context: Context): LibraryCatalog = withContext(Dispatchers.IO) {
        val categories = mutableListOf<LibraryCategory>()
        val books = mutableListOf<LibraryBook>()
        val freeResources = mutableListOf<FreeResourceItem>()

        readAssetText(context, "data/library.json")?.let { raw ->
            try {
                val root = JSONObject(raw)
                val catsArr = root.optJSONArray("categories")
                if (catsArr != null) {
                    for (i in 0 until catsArr.length()) {
                        val obj = catsArr.optJSONObject(i) ?: continue
                        categories.add(
                            LibraryCategory(
                                id = obj.str("id", fallback = "cat_$i"),
                                name = obj.str("name", "title", fallback = "Category"),
                                description = obj.str("description", "note")
                            )
                        )
                    }
                }
                val booksArr = root.optJSONArray("books")
                if (booksArr != null) {
                    for (i in 0 until booksArr.length()) {
                        val obj = booksArr.optJSONObject(i) ?: continue
                        val areas = obj.optJSONArray("areas").toStringList()
                            .ifEmpty { listOfNotNull(obj.str("area", "category").takeIf { it.isNotEmpty() }) }
                        books.add(
                            LibraryBook(
                                id = obj.str("id", fallback = "book_$i"),
                                areas = areas,
                                title = obj.str("title", "name", fallback = "Untitled"),
                                author = obj.str("author", "authors"),
                                url = obj.str("url", "link"),
                                pdf = obj.str("pdf", "pdfUrl"),
                                kind = obj.str("kind", "type", fallback = "Book"),
                                level = obj.str("level", "difficulty"),
                                license = obj.str("license"),
                                note = obj.str("note", "description", "summary")
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        readAssetText(context, "data/free-resources.json")?.let { raw ->
            try {
                val root = JSONObject(raw)
                val arr = root.optJSONArray("items")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        freeResources.add(
                            FreeResourceItem(
                                id = obj.str("id", fallback = "res_$i"),
                                area = obj.str("area", "category", fallback = "General"),
                                name = obj.str("name", "title", fallback = "Resource"),
                                url = obj.str("url", "link"),
                                pdf = obj.str("pdf")
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }

        LibraryCatalog(
            categories = categories,
            books = books,
            freeResources = freeResources
        )
    }

    suspend fun loadQuestions(context: Context): List<QuestionItem> = withContext(Dispatchers.IO) {
        val raw = readAssetText(context, "data/question-bank.json") ?: return@withContext emptyList()
        val out = ArrayList<QuestionItem>(2600)
        try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("questions") ?: return@withContext emptyList()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    QuestionItem(
                        id = obj.str("id", fallback = "Q${i + 1}"),
                        moduleId = obj.str("moduleId", "module_id"),
                        moduleName = obj.str("moduleName", "module"),
                        topicId = obj.str("topicId", "topic_id"),
                        topicName = obj.str("topicName", "topic"),
                        day = obj.nullableInt("day"),
                        difficulty = obj.str("difficulty", "level", fallback = "Core"),
                        type = obj.str("type", "kind", fallback = "Concept"),
                        prompt = obj.str("question", "prompt", "q", "title"),
                        hint = obj.str("hint", "approach", "clue"),
                        answer = obj.str("answer", "solution", "explanation", "keyPoints"),
                        tags = obj.optJSONArray("tags").toStringList()
                    )
                )
            }
        } catch (_: Exception) {
        }
        out
    }

    suspend fun loadTopicProjects(context: Context): List<TopicProjectItem> = withContext(Dispatchers.IO) {
        val raw = readAssetText(context, "data/topic-projects.json") ?: return@withContext emptyList()
        val out = ArrayList<TopicProjectItem>(1000)
        try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray("items") ?: return@withContext emptyList()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    TopicProjectItem(
                        id = obj.str("id", fallback = "TP${i + 1}"),
                        topicId = obj.str("topicId", "topic_id"),
                        topicName = obj.str("topicName", "topic"),
                        moduleId = obj.str("moduleId", "module_id"),
                        moduleName = obj.str("moduleName", "module"),
                        tier = obj.str("tier", "size", "level", fallback = "Small"),
                        title = obj.str("title", "name"),
                        summary = obj.str("summary", "description", "goal"),
                        deliverables = obj.str("deliverables", "outcome"),
                        stack = obj.str("stack", "tech")
                    )
                )
            }
        } catch (_: Exception) {
        }
        out
    }
}
