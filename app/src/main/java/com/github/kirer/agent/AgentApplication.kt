package com.github.kirer.agent

import android.app.Application
import android.content.Context
import com.github.kirer.agent.data.AgentRepository
import com.github.kirer.agent.data.local.AgentDatabase
import com.github.kirer.agent.data.settings.AppSettings
import com.github.kirer.agent.execution.AccessibilityDriver
import com.github.kirer.agent.model.ModelGateway
import com.github.kirer.agent.model.OpenAiCompatibleModelGateway
import com.github.kirer.agent.orchestrator.OrchestratorAgent
import com.github.kirer.agent.notification.NotificationDriver
import com.github.kirer.agent.policy.ApprovalManager
import com.github.kirer.agent.runtime.RuntimeManager
import com.github.kirer.agent.scheduler.ResourceLockManager
import com.github.kirer.agent.skill.SkillStore
import com.github.kirer.agent.accessibility.AgentAccessibilityService
import com.github.kirer.agent.background.MaintenanceWorker
import com.github.kirer.agent.background.AgentForegroundService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val database: AgentDatabase = AgentDatabase.getInstance(context)
    val repository: AgentRepository = AgentRepository(database)
    val settings: AppSettings = AppSettings(context.applicationContext)
    val modelGateway: ModelGateway = OpenAiCompatibleModelGateway(configProvider = { settings.modelConfig() })
    val resourceLockManager: ResourceLockManager = ResourceLockManager()
    val runtimeManager: RuntimeManager = RuntimeManager(
        repository,
        resourceLockManager,
        assistant = OrchestratorAgent(context.applicationContext, repository, settings, modelGateway, resourceLockManager),
        context = context.applicationContext,
        foregroundChange = { active ->
            if (active) AgentForegroundService.start(context.applicationContext)
            else AgentForegroundService.stop()
        },
    )
    val notificationDriver: NotificationDriver = NotificationDriver(context.applicationContext, settings)
    val approvalManager: ApprovalManager = ApprovalManager(repository, notificationDriver)
    val accessibilityDriver: AccessibilityDriver = AccessibilityDriver()
    val skillStore: SkillStore = SkillStore(repository)
}

class AgentApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        AgentAccessibilityService.onUserIntervention = {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                container.runtimeManager.pauseForUserIntervention()
            }
        }
        MaintenanceWorker.schedule(this)
    }
}
