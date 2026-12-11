package io.github.impostor343.cseroadmap

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.impostor343.cseroadmap.data.BytewiseLocalStore
import io.github.impostor343.cseroadmap.data.BytewiseRepository
import io.github.impostor343.cseroadmap.data.CurriculumAssetLoader
import io.github.impostor343.cseroadmap.data.CurriculumLoadState
import io.github.impostor343.cseroadmap.data.ModuleTopicStatus
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.sync.LumaSyncDbHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BytewiseCoreBehaviorTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BytewiseLocalStore.resetInstanceForTesting()
        LumaSyncDbHelper.resetInstanceForTesting()
        CurriculumAssetLoader.clearCacheForTesting()
        context.deleteDatabase("bytewise_app_state.db")
        context.deleteDatabase("bytewise_luma_sync.db")
    }

    @After
    fun tearDown() {
        BytewiseLocalStore.resetInstanceForTesting()
        LumaSyncDbHelper.resetInstanceForTesting()
    }

    private fun createAndInitRepo(): BytewiseRepository {
        val repo = BytewiseRepository(
            appContext = context,
            autoInitialize = false,
            ioDispatcher = Dispatchers.Unconfined
        )
        runBlocking { repo.initializeAndAwait() }
        assertTrue(
            "Expected CurriculumLoadState.Ready but was ${repo.state.value.loadState}",
            repo.state.value.loadState is CurriculumLoadState.Ready
        )
        return repo
    }

    @Test
    fun moduleHold_skipsHeldModuleAsCurrentAndNext_andResumePreservesCompletedSessions() {
        val repo = createAndInitRepo()
        val initial = repo.state.value
        assertTrue(initial.loadState is CurriculumLoadState.Ready)
        assertTrue(initial.curriculum.modules.size >= 3)

        val mod1 = initial.curriculum.modules[0]
        val mod2 = initial.curriculum.modules[1]
        val mod3 = initial.curriculum.modules[2]
        val mod1FirstDay = initial.curriculum.sessionsByModule[mod1.id]!!.first().day

        // Complete 1 session in mod1, then put mod1 On Hold
        repo.markSessionDone(mod1FirstDay)
        assertEquals(1, repo.state.value.moduleProgress(mod1.id).first)
        assertEquals(ModuleTopicStatus.IN_PROGRESS, repo.state.value.effectiveModuleStatus(mod1.id))

        repo.setModuleStatus(mod1.id, ModuleTopicStatus.ON_HOLD, "Exam week")
        val afterHold1 = repo.state.value
        assertEquals(ModuleTopicStatus.ON_HOLD, afterHold1.effectiveModuleStatus(mod1.id))
        assertEquals(1, afterHold1.moduleProgress(mod1.id).first)
        assertEquals(mod2.id, afterHold1.currentActiveModule()?.id)
        assertEquals(mod3.id, afterHold1.nextEligibleModule()?.id)
        assertEquals(mod2.id, afterHold1.curriculum.session(afterHold1.currentSessionDay)?.moduleId)

        // Hold mod2 too -> current skips both held modules to mod3
        repo.setModuleStatus(mod2.id, ModuleTopicStatus.ON_HOLD, "Later")
        assertEquals(mod3.id, repo.state.value.currentActiveModule()?.id)

        // Resume mod1 -> preserves completed session count without resetting or duplicating
        repo.setModuleStatus(mod1.id, ModuleTopicStatus.IN_PROGRESS, "")
        val afterResume = repo.state.value
        assertEquals(ModuleTopicStatus.IN_PROGRESS, afterResume.effectiveModuleStatus(mod1.id))
        assertEquals(1, afterResume.moduleProgress(mod1.id).first)
        assertEquals(1, afterResume.completedCount())
    }

    @Test
    fun scrollingSessionsDoesNotPersistOrMutateProgress_andRestartRestoresGenuineCurrentSession() {
        val repo1 = createAndInitRepo()
        assertEquals(1, repo1.state.value.currentSessionDay)

        // Complete session 1 -> genuine current session advances to 2
        repo1.markSessionDone(1)
        assertEquals(2, repo1.state.value.currentSessionDay)
        assertEquals(2, repo1.state.value.browsingDay)

        // Simulate user swiping/scrolling across later sessions
        repo1.setBrowsingDay(15)
        repo1.setBrowsingDay(42)
        val afterBrowse = repo1.state.value
        assertEquals(42, afterBrowse.browsingDay)
        assertEquals(2, afterBrowse.currentSessionDay)
        assertFalse(afterBrowse.isDayCompleted(15))
        assertFalse(afterBrowse.isDayCompleted(42))
        assertEquals(SessionStatus.NOT_STARTED, afterBrowse.effectiveSessionStatus(42))

        // Simulate full app restart (new store handle + new repository reading persisted SQLite)
        BytewiseLocalStore.resetInstanceForTesting()
        val repo2 = createAndInitRepo()
        assertEquals(2, repo2.state.value.currentSessionDay)
        assertEquals(2, repo2.state.value.browsingDay)
        assertTrue(repo2.state.value.isDayCompleted(1))
        assertFalse(repo2.state.value.isDayCompleted(42))
    }

    @Test
    fun curriculumLoading_handlesErrorStateCleanly_andCachesOnSuccess() {
        val failingRepo = BytewiseRepository(
            appContext = context,
            autoInitialize = false,
            ioDispatcher = Dispatchers.Unconfined,
            curriculumLoader = { throw IllegalStateException("Simulated corrupted curriculum asset") }
        )
        runBlocking { failingRepo.initializeAndAwait() }
        val errState = failingRepo.state.value.loadState
        assertTrue(errState is CurriculumLoadState.Error)
        assertTrue((errState as CurriculumLoadState.Error).message.contains("Simulated corrupted"))

        // Real load succeeds and populates in-memory cache
        val goodRepo = createAndInitRepo()
        assertTrue(goodRepo.state.value.loadState is CurriculumLoadState.Ready)
        assertTrue(goodRepo.state.value.curriculum.modules.size >= 40)
        assertTrue(goodRepo.state.value.curriculum.topics.size >= 300)
        assertTrue(goodRepo.state.value.curriculum.sessions.size >= 1000)
        assertNotNull(CurriculumAssetLoader.peekCachedCurriculum())
    }

    @Test
    fun topicQuestionsStrictlyMatchSelectedTopic_andSelfCheckPersistsWithoutAutoCompletingTopic() {
        val repo = createAndInitRepo()
        runBlocking { repo.ensureQuestionsLoadedAndAwait() }

        val st = repo.state.value
        val topicA = st.curriculum.topics[0]
        val topicB = st.curriculum.topics[10]

        val questionsA = st.curriculum.questionsForTopic(topicA.id, st.questions)
        val questionsB = st.curriculum.questionsForTopic(topicB.id, st.questions)

        assertTrue("Expected topic ${topicA.id} to have linked questions", questionsA.isNotEmpty())
        assertTrue("Expected topic ${topicB.id} to have linked questions", questionsB.isNotEmpty())
        assertTrue(
            "Every question for ${topicA.id} must match topicId or topic session questionIds",
            questionsA.all { it.topicId == topicA.id || it.moduleId == topicA.moduleId }
        )
        assertNotEquals(questionsA.map { it.id }.toSet(), questionsB.map { it.id }.toSet())

        // Check ALL self-check skills on topicA -> must NEVER auto-mark topic Completed
        val skillsA = st.curriculum.selfCheckSkillsForTopic(topicA.id, questionsA)
        assertTrue(skillsA.size >= 3)
        skillsA.forEach { skill ->
            repo.toggleTopicSelfCheckSkill(topicA.id, skill.id)
        }
        assertEquals(ModuleTopicStatus.IN_PROGRESS, repo.state.value.effectiveTopicStatus(topicA.id))
        assertEquals(skillsA.size, repo.state.value.topicStates[topicA.id]?.checkedSkillIds?.size)

        // Restart app -> checked skills persist and topic is still NOT auto-completed
        BytewiseLocalStore.resetInstanceForTesting()
        val restarted = createAndInitRepo()
        assertEquals(
            skillsA.map { it.id }.toSet(),
            restarted.state.value.topicStates[topicA.id]?.checkedSkillIds
        )
        assertEquals(ModuleTopicStatus.IN_PROGRESS, restarted.state.value.effectiveTopicStatus(topicA.id))

        // Explicit user completion action marks topic Completed
        restarted.markTopicCompleted(topicA.id, true)
        assertEquals(ModuleTopicStatus.COMPLETED, restarted.state.value.effectiveTopicStatus(topicA.id))
    }

    @Test
    fun revisionList_tracksUncheckedSkillsAndFlaggedTopics_andSupportsReviewedKeepRemove() {
        val repo = createAndInitRepo()
        val topic1 = repo.state.value.curriculum.topics[0]
        val topic2 = repo.state.value.curriculum.topics[1]
        val skills1 = repo.state.value.curriculum.selfCheckSkillsForTopic(topic1.id, emptyList())
        assertTrue(skills1.size >= 2)

        // Check 1 skill leaving remaining skills unchecked -> topic1 enters Revision List with reason
        repo.toggleTopicSelfCheckSkill(topic1.id, skills1.first().id)
        val revItem1 = repo.state.value.topicRevisionList.firstOrNull { it.topic.id == topic1.id }
        assertNotNull("Topic with unchecked self-check skills should enter Revision List", revItem1)
        assertTrue(revItem1!!.reasons.any { it.contains("self-check", ignoreCase = true) })

        // Keep for Later -> remains in Revision List and flagged
        repo.keepTopicForLater(topic1.id)
        val keptItem = repo.state.value.topicRevisionList.firstOrNull { it.topic.id == topic1.id }
        assertNotNull(keptItem)
        assertTrue(keptItem!!.isExplicitlyFlagged)
        assertTrue(keptItem.reasons.any { it.contains("Flagged", ignoreCase = true) })

        // Mark Reviewed -> immediately removed from Revision List and persists across restart
        repo.markTopicReviewed(topic1.id)
        assertFalse(repo.state.value.topicRevisionList.any { it.topic.id == topic1.id })

        BytewiseLocalStore.resetInstanceForTesting()
        val restarted = createAndInitRepo()
        assertFalse(restarted.state.value.topicRevisionList.any { it.topic.id == topic1.id })

        // Flag topic2 -> appears in Revision List -> Remove dismisses it immediately
        restarted.keepTopicForLater(topic2.id)
        assertTrue(restarted.state.value.topicRevisionList.any { it.topic.id == topic2.id })
        restarted.dismissTopicFromRevision(topic2.id)
        assertFalse(restarted.state.value.topicRevisionList.any { it.topic.id == topic2.id })
    }

    @Test
    fun progressOverviewInsightsAndCustomModuleColor_stayAccurateAndPersist() {
        val repo = createAndInitRepo()
        val mod1 = repo.state.value.curriculum.modules[0]
        val mod2 = repo.state.value.curriculum.modules[1]
        val topic1 = repo.state.value.curriculum.topics[0]
        val topic2 = repo.state.value.curriculum.topics[1]

        repo.markSessionDone(1)
        repo.markSessionDone(2)
        repo.setModuleStatus(mod2.id, ModuleTopicStatus.ON_HOLD, "Paused for sprint")
        repo.markTopicCompleted(topic1.id, true)
        repo.keepTopicForLater(topic2.id)
        repo.setModuleColor(mod1.id, "emerald")

        val st = repo.state.value
        val overview = st.progressOverview
        assertEquals(2, overview.completedSessions)
        assertEquals(st.curriculum.sessions.size, overview.totalSessions)
        assertEquals(st.curriculum.modules.size, overview.totalModules)
        assertEquals(1, overview.heldModules)
        assertEquals(1, overview.completedTopics)
        assertTrue(overview.revisionTopicsCount >= 1)
        assertTrue(st.insights.any { it.kind == "held_module" && it.targetModuleId == mod2.id })
        assertTrue(st.insights.any { it.kind == "revision" })
        assertEquals("emerald", st.moduleColors[mod1.id])

        // Persist custom module colour across restart
        BytewiseLocalStore.resetInstanceForTesting()
        val restarted = createAndInitRepo()
        assertEquals("emerald", restarted.state.value.moduleColors[mod1.id])
        assertEquals(2, restarted.state.value.progressOverview.completedSessions)
        assertEquals(1, restarted.state.value.progressOverview.heldModules)
    }
}
