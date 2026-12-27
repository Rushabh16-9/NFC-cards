package com.nfcraft.feature.tasks

import android.content.Context
import com.nfcraft.core.model.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Executes balanced, nested condition (`if`/`else`/`end`) and loop (`repeat`/`end repeat`)
 * blocks in order, resolves `{{variable}}` placeholders, supports dry-run simulation,
 * and collects per-step traces.
 */
class TaskSequenceRunner(private val factory: TaskExecutorFactory = DefaultTaskExecutorFactory()) {
    private data class Frame(val parentActive: Boolean, val taken: Boolean, var inElse: Boolean = false) {
        val active: Boolean get() = parentActive && if (inElse) !taken else taken
    }

    private data class RepeatFrame(val startIndex: Int, var remaining: Int)

    data class ExecutionReport(
        val result: TaskResult,
        val traces: List<TaskStepTrace>,
    )

    suspend fun execute(context: Context, records: List<TaskRecord>): TaskResult =
        executeDetailed(context, records, dryRun = false).result

    suspend fun executeDetailed(
        context: Context,
        records: List<TaskRecord>,
        dryRun: Boolean = false,
        onStep: ((TaskStepTrace) -> Unit)? = null,
    ): ExecutionReport {
        val traces = mutableListOf<TaskStepTrace>()
        // Validate structure before any actions, including blocks that will be skipped.
        val ifStructure = mutableListOf<Boolean>()
        var repeatDepth = 0
        for (record in records) {
            val descriptor = factory.catalog().firstOrNull { it.mimeType == record.descriptor.mimeType }
                ?: return ExecutionReport(TaskResult.Failure("Unknown task ${record.descriptor.mimeType}"), traces)
            try {
                validate(record.copy(descriptor = descriptor))
            } catch (e: IllegalArgumentException) {
                return ExecutionReport(TaskResult.Failure(e.message ?: "Invalid parameters"), traces)
            }
            if (descriptor.category == TaskCategory.CONDITION) {
                when (descriptor.number) {
                    19 -> {
                        if (ifStructure.isEmpty() || ifStructure.last()) {
                            return ExecutionReport(TaskResult.Failure("Unmatched or repeated else"), traces)
                        }
                        ifStructure[ifStructure.lastIndex] = true
                    }
                    20 -> {
                        if (ifStructure.isEmpty()) {
                            return ExecutionReport(TaskResult.Failure("Unmatched end if"), traces)
                        }
                        ifStructure.removeAt(ifStructure.lastIndex)
                    }
                    else -> ifStructure.add(false)
                }
            } else if (descriptor.category == TaskCategory.SMART_AUTOMATION) {
                when (descriptor.number) {
                    21 -> repeatDepth++
                    22 -> {
                        if (repeatDepth == 0) {
                            return ExecutionReport(TaskResult.Failure("Unmatched end repeat"), traces)
                        }
                        repeatDepth--
                    }
                }
            }
        }
        if (ifStructure.isNotEmpty()) return ExecutionReport(TaskResult.Failure("Unclosed if block"), traces)
        if (repeatDepth > 0) return ExecutionReport(TaskResult.Failure("Unclosed repeat block"), traces)

        val stack = mutableListOf<Frame>()
        val repeats = mutableListOf<RepeatFrame>()
        var pc = 0
        var totalIterations = 0
        val maxIterations = 250

        while (pc < records.size) {
            currentCoroutineContext().ensureActive()
            if (++totalIterations > maxIterations) {
                return ExecutionReport(TaskResult.Failure("Loop iteration limit exceeded"), traces)
            }
            val raw = records[pc]
            val resolvedArgs = raw.args.map { VariableStore.interpolate(context, it) }
            val record = raw.copy(args = resolvedArgs)
            val active = stack.lastOrNull()?.active ?: true
            val startTime = System.currentTimeMillis()

            if (record.descriptor.category == TaskCategory.CONDITION) {
                when (record.descriptor.number) {
                    19 -> {
                        stack.last().inElse = true
                        recordTrace(traces, pc, record, "BRANCH", "Entered else branch", startTime, onStep)
                    }
                    20 -> {
                        stack.removeAt(stack.lastIndex)
                        recordTrace(traces, pc, record, "BRANCH", "Ended if block", startTime, onStep)
                    }
                    else -> {
                        val result = if (active) {
                            if (dryRun) {
                                TaskResult.ConditionBranch(true)
                            } else {
                                factory.executorFor(record)?.execute(context, record)
                                    ?: TaskResult.Failure("Condition executor unavailable")
                            }
                        } else {
                            TaskResult.ConditionBranch(false)
                        }
                        if (result !is TaskResult.ConditionBranch) {
                            recordTrace(traces, pc, record, "FAILED", result.toString(), startTime, onStep)
                            return ExecutionReport(result, traces)
                        }
                        stack.add(Frame(active, result.taken))
                        recordTrace(
                            traces,
                            pc,
                            record,
                            if (dryRun) "SIM_IF" else "IF=${result.taken}",
                            if (result.taken) "Branch taken" else "Branch skipped",
                            startTime,
                            onStep,
                        )
                    }
                }
                pc++
                continue
            }

            if (record.descriptor.category == TaskCategory.SMART_AUTOMATION && record.descriptor.number in 21..22) {
                if (record.descriptor.number == 21) {
                    val count = (record.args.getOrNull(0)?.toIntOrNull() ?: 1).coerceIn(1, 50)
                    if (active) {
                        repeats.add(RepeatFrame(pc, count))
                        recordTrace(traces, pc, record, "LOOP", "Start repeat ×$count", startTime, onStep)
                    } else {
                        repeats.add(RepeatFrame(pc, 1))
                        recordTrace(traces, pc, record, "SKIPPED", "Repeat skipped", startTime, onStep)
                    }
                    pc++
                } else {
                    val frame = repeats.lastOrNull()
                    if (frame != null && active && frame.remaining > 1) {
                        frame.remaining--
                        recordTrace(traces, pc, record, "LOOP", "Remaining ${frame.remaining}", startTime, onStep)
                        pc = frame.startIndex + 1
                    } else {
                        if (frame != null) repeats.removeAt(repeats.lastIndex)
                        recordTrace(traces, pc, record, "LOOP", "End repeat", startTime, onStep)
                        pc++
                    }
                }
                continue
            }

            if (active) {
                if (dryRun) {
                    val hasExec = factory.executorFor(record) != null
                    recordTrace(
                        traces,
                        pc,
                        record,
                        if (hasExec) "SIM_OK" else "CATALOG_ONLY",
                        if (hasExec) "Simulated successfully" else "Catalog-only (no device executor)",
                        startTime,
                        onStep,
                    )
                } else {
                    val result = factory.executorFor(record)?.execute(context, record)
                        ?: TaskResult.Failure("Task is catalog-only: ${record.descriptor.label}")
                    val status = when (result) {
                        TaskResult.Success -> "OK"
                        is TaskResult.Failure -> "FAILED"
                        TaskResult.Aborted -> "ABORTED"
                        is TaskResult.ConditionBranch -> "OK"
                    }
                    val detail = when (result) {
                        TaskResult.Success -> "Completed"
                        is TaskResult.Failure -> result.message
                        TaskResult.Aborted -> "Aborted"
                        is TaskResult.ConditionBranch -> "Branched"
                    }
                    recordTrace(traces, pc, record, status, detail, startTime, onStep)
                    if (result != TaskResult.Success) return ExecutionReport(result, traces)
                }
            } else {
                recordTrace(traces, pc, record, "SKIPPED", "Inside inactive branch", startTime, onStep)
            }
            pc++
        }
        return ExecutionReport(TaskResult.Success, traces)
    }

    private fun recordTrace(
        traces: MutableList<TaskStepTrace>,
        index: Int,
        record: TaskRecord,
        status: String,
        detail: String,
        startTime: Long,
        onStep: ((TaskStepTrace) -> Unit)?,
    ) {
        val trace = TaskStepTrace(
            stepIndex = index,
            mimeType = record.descriptor.mimeType,
            label = record.descriptor.label,
            resolvedArgs = record.args,
            status = status,
            detail = detail,
            durationMs = (System.currentTimeMillis() - startTime).coerceAtLeast(0L),
        )
        traces.add(trace)
        onStep?.invoke(trace)
    }
}
