package com.tapforge.app.di

import android.content.Context
import com.nfcraft.core.chip.DefaultChipIdentifier
import com.nfcraft.core.chip.DefaultSignatureVerifier
import com.nfcraft.core.model.ChipIdentifier
import com.nfcraft.core.model.NdefCodec
import com.nfcraft.core.model.SignatureVerifier
import com.nfcraft.core.model.TagWriter
import com.nfcraft.core.ndef.DefaultNdefCodec
import com.nfcraft.core.tag.DefaultTagWriter
import com.nfcraft.feature.profiles.DefaultProfileRepository
import com.nfcraft.feature.profiles.ProfileRepository
import com.nfcraft.feature.tasks.DefaultTaskCodec
import com.nfcraft.feature.tasks.TaskSequenceRunner
import com.nfcraft.feature.tasks.createDefaultTaskExecutorFactory
import com.tapforge.app.data.ExecutionLogRepository
import com.tapforge.app.data.Library
import com.tapforge.app.data.Settings
import com.tapforge.app.data.TriggerRulesRepository
import com.tapforge.app.engine.TagEngine
import com.tapforge.app.nfc.NfcController
import com.tapforge.app.nfc.TagOperations
import com.tapforge.app.tasks.AppDangerousTaskGuard
import com.tapforge.app.tasks.TaskConfirmationController
import com.tapforge.app.tasks.TaskRunController
import com.tapforge.app.ui.theme.ThemeRepository

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val settings = Settings(appContext)
    val themes = ThemeRepository.get(appContext)
    val library = Library.get(appContext)
    val rules = TriggerRulesRepository.get(appContext)
    val logs = ExecutionLogRepository.get(appContext)

    val ndefCodec: NdefCodec = DefaultNdefCodec()
    val chipIdentifier: ChipIdentifier = DefaultChipIdentifier()
    val signatureVerifier: SignatureVerifier = DefaultSignatureVerifier()
    val tagWriter: TagWriter = DefaultTagWriter()

    val taskConfirmations = TaskConfirmationController()
    private val dangerousGuard = AppDangerousTaskGuard(settings, taskConfirmations)
    val taskFactory = createDefaultTaskExecutorFactory(dangerousGuard)
    val taskCodec = DefaultTaskCodec(taskFactory)
    private val taskRunner = TaskSequenceRunner(taskFactory)
    val taskRunController = TaskRunController(taskRunner, taskCodec, logs, appContext)

    val profileRepository: ProfileRepository = DefaultProfileRepository(appContext)
    val tagEngine = TagEngine(ndefCodec, chipIdentifier, signatureVerifier)
    private val tagOperations = TagOperations(tagEngine, ndefCodec, taskCodec, chipIdentifier, tagWriter)
    val nfcController = NfcController(tagOperations)
}
