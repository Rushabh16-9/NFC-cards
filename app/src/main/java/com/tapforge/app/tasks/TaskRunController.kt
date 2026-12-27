package com.tapforge.app.tasks

import android.content.Context
import com.nfcraft.core.model.NdefRecordModel
import com.nfcraft.core.model.TaskCodec
import com.nfcraft.core.model.TaskRecord
import com.nfcraft.core.model.TaskResult
import com.nfcraft.core.model.TaskStepTrace
import com.nfcraft.feature.tasks.TaskCatalog
import com.nfcraft.feature.tasks.TaskSequenceRunner
import com.nfcraft.feature.tasks.VariableStore
import com.nfcraft.feature.tasks.WorkflowUriCodec
import com.tapforge.app.HapticEvent
import com.tapforge.app.Haptics
import com.tapforge.app.data.ExecutionLogEntry
import com.tapforge.app.data.ExecutionLogRepository
import com.tapforge.app.data.StepLogEntry
import com.tapforge.app.data.WorkflowStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TaskRunController(
    private val runner: TaskSequenceRunner,
    private val codec: TaskCodec,
    private val logs: ExecutionLogRepository,
    private val appContext: Context,
) {
    sealed interface RunState {
        data object Idle : RunState
        data class Running(val count: Int, val dryRun: Boolean = false) : RunState
        data class Finished(
            val result: TaskResult,
            val traces: List<TaskStepTrace>,
            val dryRun: Boolean = false,
        ) : RunState
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _state = MutableStateFlow<RunState>(RunState.Idle)
    val state: StateFlow<RunState> = _state.asStateFlow()

    fun detect(records: List<NdefRecordModel>): List<TaskRecord> =
        records.mapNotNull { record ->
            if (record is NdefRecordModel.MimeData) {
                codec.parse(record.mimeType, String(record.payload, Charsets.UTF_8))
            } else null
        }

    fun detectFromQr(qrText: String): WorkflowUriCodec.DecodedWorkflow? =
        WorkflowUriCodec.decode(qrText, TaskCatalog.descriptors)

    fun toTaskRecords(steps: List<WorkflowStep>): List<TaskRecord> {
        val byMime = TaskCatalog.descriptors.associateBy { it.mimeType }
        return steps.mapNotNull { step ->
            byMime[step.mimeType]?.let { TaskRecord(it, step.args) }
        }
    }

    fun runSteps(
        steps: List<WorkflowStep>,
        workflowName: String,
        channel: String,
        target: String,
        dryRun: Boolean = false,
    ) {
        run(toTaskRecords(steps), workflowName, channel, target, dryRun)
    }

    fun run(
        records: List<TaskRecord>,
        workflowName: String = "Automation",
        channel: String = "MANUAL",
        target: String = "",
        dryRun: Boolean = false,
    ) {
        if (records.isEmpty() || _state.value is RunState.Running) return
        if (channel == "NFC_TAG" && target.isNotBlank()) VariableStore.lastUid = target
        if (channel == "QR_SCAN" && target.isNotBlank()) VariableStore.lastQrText = target
        _state.value = RunState.Running(records.size, dryRun)
        scope.launch {
            val report = runner.executeDetailed(appContext, records, dryRun = dryRun)
            val ok = report.result == TaskResult.Success
            val summary = when (val res = report.result) {
                TaskResult.Success -> if (dryRun) "Dry-run passed (${report.traces.size} steps)" else "Completed ${records.size} task(s)"
                is TaskResult.Failure -> "Failed: ${res.message}"
                TaskResult.Aborted -> "Aborted"
                is TaskResult.ConditionBranch -> "Branched"
            }
            logs.append(
                ExecutionLogEntry(
                    triggerChannel = if (dryRun) "DRY_RUN" else channel,
                    triggerTarget = target.ifBlank { workflowName },
                    workflowName = workflowName,
                    stepCount = records.size,
                    success = ok,
                    summary = summary,
                    steps = report.traces.map {
                        StepLogEntry(it.mimeType, it.label, it.status, it.detail, it.durationMs)
                    },
                ),
            )
            if (!dryRun) {
                Haptics.play(appContext, if (ok) HapticEvent.WRITE else HapticEvent.FAIL)
            }
            _state.value = RunState.Finished(report.result, report.traces, dryRun)
        }
    }

    fun reset() {
        _state.value = RunState.Idle
    }
}
