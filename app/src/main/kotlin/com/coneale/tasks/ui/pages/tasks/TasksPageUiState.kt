package com.coneale.tasks.ui.pages.tasks

import com.coneale.tasks.logic.database.TaskEntity
import com.coneale.tasks.logic.model.SortingDirection
import com.coneale.tasks.logic.model.SortingOption

data class TasksPageUiState(
    val originalTaskList: List<TaskEntity> = emptyList(),
    val selectedTaskIds: Set<Int> = emptySet(),
    val inSearchMode: Boolean = false,
    val inSelectionMode: Boolean = false,
    val sortingOption: SortingOption = SortingOption.Sequential,
    val sortingDirection: SortingDirection = SortingDirection.Ascending,
    val searchQuery: String = "",
    val showDeleteConfirmDialog: Boolean = false
)