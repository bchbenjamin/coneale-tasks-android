package com.coneale.tasks.ui.pages.overview

import com.coneale.tasks.logic.database.TaskEntity
import com.coneale.tasks.logic.model.DarkMode

data class OverviewUiState(
    val darkMode: DarkMode = DarkMode.FollowSystem,
    val totalTasks: Int = 0,
    val completedTasks: Int = 0,
    val pendingTasks: Int = 0,
    val todayTasks: List<TaskEntity> = emptyList(),
    val nextWeekTasks: List<TaskEntity> = emptyList(),
    val pinnedTasks: List<TaskEntity> = emptyList()
)
