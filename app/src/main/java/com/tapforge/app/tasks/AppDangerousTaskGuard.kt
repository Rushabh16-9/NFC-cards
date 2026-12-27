package com.tapforge.app.tasks

import com.nfcraft.core.model.TaskDescriptor
import com.nfcraft.feature.tasks.DangerousTaskGuard
import com.tapforge.app.data.Settings

class AppDangerousTaskGuard(
    private val settings: Settings,
    private val confirmations: TaskConfirmationController,
) : DangerousTaskGuard {
    override suspend fun confirm(descriptor: TaskDescriptor): Boolean {
        if (!settings.dangerousTasks) return false
        return confirmations.requestConfirmation(descriptor)
    }
}
