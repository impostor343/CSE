package io.github.impostor343.cseroadmap.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import io.github.impostor343.cseroadmap.BytewiseApp
import io.github.impostor343.cseroadmap.data.BytewiseUiState
import io.github.impostor343.cseroadmap.data.ModulePlanRecord
import io.github.impostor343.cseroadmap.data.ModuleTopicStatus
import io.github.impostor343.cseroadmap.data.PracticeStatus
import io.github.impostor343.cseroadmap.data.ProjectStatus
import io.github.impostor343.cseroadmap.data.QuestionItem
import io.github.impostor343.cseroadmap.data.ReminderSettings
import io.github.impostor343.cseroadmap.data.SessionStatus
import io.github.impostor343.cseroadmap.ui.theme.AppearanceSettings
import io.github.impostor343.cseroadmap.util.ReminderScheduler
import kotlinx.coroutines.flow.StateFlow
import java.io.File

class BytewiseViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = (application as BytewiseApp).repository
    val uiState: StateFlow<BytewiseUiState> = repo.state

    fun onAppResumed() = repo.onAppResumed()
    fun retryLoadCurriculum() = repo.retryLoadCurriculum()
    fun ensureQuestionsLoaded() = repo.ensureQuestionsLoaded()
    fun ensureTopicProjectsLoaded() = repo.ensureTopicProjectsLoaded()
    fun triggerManualLumaSync() = repo.triggerManualLumaSync()
    fun clearSnackbar() = repo.clearSnackbar()

    fun setBrowsingDay(day: Int) = repo.setBrowsingDay(day)
    fun setCurrentSessionDay(day: Int, showSnackbar: Boolean = true) =
        repo.setCurrentSessionDay(day, showSnackbar)
    fun returnToCurrentSession() = repo.returnToCurrentSession()
    fun setActiveDay(day: Int) = repo.setBrowsingDay(day)
    fun jumpToNextIncomplete() = repo.jumpToNextIncomplete()

    fun markSessionDone(day: Int) = repo.markSessionDone(day)
    fun reopenSession(day: Int) = repo.reopenSession(day)
    fun setSessionStatus(day: Int, status: SessionStatus, holdReason: String = "") =
        repo.setSessionStatus(day, status, holdReason)
    fun toggleSessionPinned(day: Int) = repo.toggleSessionPinned(day)
    fun setDailyGoalTarget(target: Int) = repo.setDailyGoalTarget(target)
    fun rebalanceMissedPlans() = repo.rebalanceMissedPlans()

    fun setModuleStatus(moduleId: String, status: ModuleTopicStatus, holdReason: String = "", notes: String? = null) =
        repo.setModuleStatus(moduleId, status, holdReason, notes)
    fun setModuleColor(moduleId: String, colorId: String) =
        repo.setModuleColor(moduleId, colorId)

    fun setTopicStatus(topicId: String, status: ModuleTopicStatus, holdReason: String = "", notes: String? = null) =
        repo.setTopicStatus(topicId, status, holdReason, notes)
    fun toggleTopicSelfCheckSkill(topicId: String, skillId: String) =
        repo.toggleTopicSelfCheckSkill(topicId, skillId)
    fun markTopicCompleted(topicId: String, completed: Boolean) =
        repo.markTopicCompleted(topicId, completed)
    fun markTopicReviewed(topicId: String) = repo.markTopicReviewed(topicId)
    fun keepTopicForLater(topicId: String) = repo.keepTopicForLater(topicId)
    fun dismissTopicFromRevision(topicId: String) = repo.dismissTopicFromRevision(topicId)

    fun saveSessionNoteAndReview(
        day: Int,
        notes: String,
        summary: String,
        whatClicked: String,
        confusion: String,
        nextAction: String,
        difficulty: Int,
        confidence: Int
    ) = repo.saveSessionNoteAndReview(day, notes, summary, whatClicked, confusion, nextAction, difficulty, confidence)

    fun toggleExitCheckItem(day: Int, index: Int) = repo.toggleExitCheckItem(day, index)

    fun saveModulePlan(plan: ModulePlanRecord) = repo.saveModulePlan(plan)
    fun deleteModulePlan(moduleId: String) = repo.deleteModulePlan(moduleId)
    fun quickScheduleDay(day: Int, targetDate: String, focus: String = "") =
        repo.quickScheduleDay(day, targetDate, focus)
    fun removeDayFromPlans(day: Int) = repo.removeDayFromPlans(day)

    fun updateProjectState(projectId: String, status: ProjectStatus, repoUrl: String, notes: String) =
        repo.updateProjectState(projectId, status, repoUrl, notes)
    fun addProjectDevLog(projectId: String, text: String) = repo.addProjectDevLog(projectId, text)
    fun toggleProjectMilestone(projectId: String, versionId: String) = repo.toggleProjectMilestone(projectId, versionId)

    fun updatePracticeState(questionId: String, status: PracticeStatus, notes: String? = null) =
        repo.updatePracticeState(questionId, status, notes)

    fun updateResourceState(
        resourceId: String,
        completed: Boolean? = null,
        currentPage: Int? = null,
        totalPages: Int? = null,
        notes: String? = null
    ) = repo.updateResourceState(resourceId, completed, currentPage, totalPages, notes)

    fun attachOfflinePdf(resourceId: String, uri: Uri) = repo.attachOfflinePdf(resourceId, uri)
    fun detachOfflinePdf(resourceId: String) = repo.detachOfflinePdf(resourceId)

    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) = repo.updateAppearance(transform)

    fun updateReminders(settings: ReminderSettings) {
        repo.updateReminders(settings)
        ReminderScheduler.scheduleOrCancel(getApplication(), settings)
    }

    fun sendTestReminder() {
        ReminderScheduler.sendTestNotification(getApplication())
    }

    suspend fun exportBackupFile(): File = repo.exportBackupToCacheFile()
    fun restoreBackupFromUri(uri: Uri) = repo.restoreBackupFromUri(uri)

    fun selectFocusTimerDuration(minutes: Int, day: Int) = repo.selectFocusTimerDuration(minutes, day)
    fun toggleFocusTimer(day: Int) = repo.toggleFocusTimer(day)
    fun resetFocusTimer(day: Int) = repo.resetFocusTimer(day)

    fun pickQuickDrillQuestion(): QuestionItem? = repo.pickQuickDrillQuestion()
}
