package com.example.data.repository

import android.content.Context
import com.example.data.export.TapFlowJsonSerializer
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ScheduleEntity
import com.example.data.local.ScheduleWithDetails
import com.example.data.local.StepEntity
import com.example.data.local.TapFlowEntity
import com.example.data.local.TapFlowWithSteps
import com.example.scheduler.AlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AutomationRepository(
    private val context: Context,
    private val database: AppDatabase = AppDatabase.getInstance(context),
    private val scheduler: AlarmScheduler = AlarmScheduler(context)
) {
    private val tapFlowDao = database.tapFlowDao()
    private val scheduleDao = database.scheduleDao()
    private val logDao = database.executionLogDao()

    val schedulesFlow: Flow<List<ScheduleWithDetails>> = scheduleDao.observeAllSchedules()
    val tapFlowsFlow: Flow<List<TapFlowWithSteps>> = tapFlowDao.observeAllTapFlows()
    val logsFlow: Flow<List<ExecutionLogEntity>> = logDao.observeLogs()

    suspend fun getSchedule(scheduleId: Long): ScheduleWithDetails? = withContext(Dispatchers.IO) {
        scheduleDao.getScheduleWithDetails(scheduleId)
    }

    suspend fun saveSchedule(schedule: ScheduleEntity): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val savedId = if (schedule.id == 0L) {
            scheduleDao.insertSchedule(schedule.copy(createdAt = now, updatedAt = now))
        } else {
            val existingCreatedAt = scheduleDao.getScheduleWithDetails(schedule.id)?.schedule?.createdAt ?: now
            scheduler.cancelScheduleAlarm(schedule.id)
            scheduleDao.updateSchedule(schedule.copy(createdAt = existingCreatedAt, updatedAt = now))
            schedule.id
        }
        val persisted = scheduleDao.getScheduleWithDetails(savedId)?.schedule
        if (persisted != null) {
            scheduler.scheduleNextFor(persisted)
        }
        savedId
    }

    suspend fun toggleScheduleEnabled(scheduleId: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        scheduleDao.setScheduleEnabled(scheduleId, enabled)
        val persisted = scheduleDao.getScheduleWithDetails(scheduleId)?.schedule
        if (persisted != null) {
            scheduler.scheduleNextFor(persisted)
        }
    }

    suspend fun deleteSchedule(scheduleId: Long) = withContext(Dispatchers.IO) {
        scheduler.cancelScheduleAlarm(scheduleId)
        scheduleDao.deleteScheduleById(scheduleId)
    }

    suspend fun duplicateSchedule(scheduleId: Long): Long? = withContext(Dispatchers.IO) {
        val existing = scheduleDao.getScheduleWithDetails(scheduleId)?.schedule ?: return@withContext null
        val now = System.currentTimeMillis()
        val newId = scheduleDao.insertSchedule(
            existing.copy(
                id = 0L,
                name = "${existing.name} (Copy)",
                isEnabled = false,
                nextTriggerAtMillis = null,
                createdAt = now,
                updatedAt = now
            )
        )
        newId
    }

    suspend fun getTapFlow(tapFlowId: Long): TapFlowWithSteps? = withContext(Dispatchers.IO) {
        tapFlowDao.getTapFlowWithSteps(tapFlowId)
    }

    suspend fun saveTapFlow(tapFlow: TapFlowEntity, steps: List<StepEntity>): Long =
        withContext(Dispatchers.IO) {
            tapFlowDao.saveTapFlowWithSteps(tapFlow, steps)
        }

    suspend fun deleteTapFlow(tapFlowId: Long) = withContext(Dispatchers.IO) {
        tapFlowDao.deleteTapFlowById(tapFlowId)
        scheduler.resyncAllAlarms()
    }

    suspend fun duplicateTapFlow(tapFlowId: Long): Long? = withContext(Dispatchers.IO) {
        val existing = tapFlowDao.getTapFlowWithSteps(tapFlowId) ?: return@withContext null
        val copyFlow = existing.tapFlow.copy(
            id = 0L,
            name = "${existing.tapFlow.name} (Copy)"
        )
        val copySteps = existing.orderedSteps.map { it.copy(id = 0L, tapFlowId = 0L) }
        tapFlowDao.saveTapFlowWithSteps(copyFlow, copySteps)
    }

    suspend fun exportTapFlowJson(tapFlowId: Long): String? = withContext(Dispatchers.IO) {
        val flow = tapFlowDao.getTapFlowWithSteps(tapFlowId) ?: return@withContext null
        TapFlowJsonSerializer.exportSingleTapFlow(flow.tapFlow.name, flow.orderedSteps)
    }

    suspend fun exportAllTapFlowsJson(): String = withContext(Dispatchers.IO) {
        val all = tapFlowDao.getAllTapFlowsOnce()
        TapFlowJsonSerializer.exportTapFlows(all)
    }

    suspend fun importTapFlowsJson(json: String): Int = withContext(Dispatchers.IO) {
        val graphs = TapFlowJsonSerializer.importTapFlows(json)
        for (graph in graphs) {
            tapFlowDao.saveTapFlowWithSteps(graph.tapFlow, graph.steps)
        }
        graphs.size
    }

    suspend fun resyncAlarms() = withContext(Dispatchers.IO) {
        scheduler.resyncAllAlarms()
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        logDao.clearLogs()
        com.example.data.local.AppSettings.getInstance(context).setLastAutoDisableLogId(0L)
    }
}
