package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TapFlowDao {
    @Transaction
    @Query("SELECT * FROM tap_flows ORDER BY id ASC")
    fun observeAllTapFlows(): Flow<List<TapFlowWithSteps>>

    @Transaction
    @Query("SELECT * FROM tap_flows ORDER BY id ASC")
    suspend fun getAllTapFlowsOnce(): List<TapFlowWithSteps>

    @Transaction
    @Query("SELECT * FROM tap_flows WHERE id = :tapFlowId")
    suspend fun getTapFlowWithSteps(tapFlowId: Long): TapFlowWithSteps?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTapFlow(tapFlow: TapFlowEntity): Long

    @Update
    suspend fun updateTapFlow(tapFlow: TapFlowEntity)

    @Query("DELETE FROM tap_flows WHERE id = :tapFlowId")
    suspend fun deleteTapFlowById(tapFlowId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSteps(steps: List<StepEntity>)

    @Query("DELETE FROM steps WHERE tapFlowId = :tapFlowId")
    suspend fun deleteStepsForTapFlow(tapFlowId: Long)

    @Transaction
    suspend fun saveTapFlowWithSteps(
        tapFlow: TapFlowEntity,
        steps: List<StepEntity>
    ): Long {
        val now = System.currentTimeMillis()
        val savedId = if (tapFlow.id == 0L) {
            insertTapFlow(tapFlow.copy(createdAt = now, updatedAt = now))
        } else {
            val existingCreatedAt = getTapFlowWithSteps(tapFlow.id)?.tapFlow?.createdAt ?: now
            updateTapFlow(tapFlow.copy(createdAt = existingCreatedAt, updatedAt = now))
            tapFlow.id
        }

        deleteStepsForTapFlow(savedId)
        val normalized = steps.mapIndexed { idx, step ->
            step.copy(id = 0L, tapFlowId = savedId, sortOrder = idx)
        }
        if (normalized.isNotEmpty()) {
            insertSteps(normalized)
        }
        return savedId
    }

    @Transaction
    suspend fun appendStepToFlow(tapFlowId: Long, newStep: StepEntity) {
        val existing = getTapFlowWithSteps(tapFlowId) ?: return
        val nextOrder = (existing.orderedSteps.maxOfOrNull { it.sortOrder } ?: -1) + 1
        insertSteps(
            listOf(
                newStep.copy(
                    id = 0L,
                    tapFlowId = tapFlowId,
                    sortOrder = nextOrder
                )
            )
        )
        updateTapFlow(existing.tapFlow.copy(updatedAt = System.currentTimeMillis()))
    }

    @Transaction
    suspend fun removeStepFromFlow(tapFlowId: Long, stepId: Long) {
        val existing = getTapFlowWithSteps(tapFlowId) ?: return
        val remaining = existing.orderedSteps.filterNot { it.id == stepId }
        deleteStepsForTapFlow(tapFlowId)
        val normalized = remaining.mapIndexed { idx, step ->
            step.copy(id = 0L, tapFlowId = tapFlowId, sortOrder = idx)
        }
        if (normalized.isNotEmpty()) {
            insertSteps(normalized)
        }
        updateTapFlow(existing.tapFlow.copy(updatedAt = System.currentTimeMillis()))
    }
}

@Dao
interface ScheduleDao {
    @Transaction
    @Query("SELECT * FROM schedules ORDER BY id ASC")
    fun observeAllSchedules(): Flow<List<ScheduleWithDetails>>

    @Transaction
    @Query("SELECT * FROM schedules ORDER BY id ASC")
    suspend fun getAllSchedulesOnce(): List<ScheduleWithDetails>

    @Transaction
    @Query("SELECT * FROM schedules WHERE id = :scheduleId")
    suspend fun getScheduleWithDetails(scheduleId: Long): ScheduleWithDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: ScheduleEntity): Long

    @Update
    suspend fun updateSchedule(schedule: ScheduleEntity)

    @Query("DELETE FROM schedules WHERE id = :scheduleId")
    suspend fun deleteScheduleById(scheduleId: Long)

    @Query("UPDATE schedules SET isEnabled = :enabled WHERE id = :scheduleId")
    suspend fun setScheduleEnabled(
        scheduleId: Long,
        enabled: Boolean
    )

    @Query("UPDATE schedules SET nextTriggerAtMillis = :nextTriggerAtMillis WHERE id = :scheduleId")
    suspend fun updateNextTriggerAt(scheduleId: Long, nextTriggerAtMillis: Long?)

    @Query("UPDATE schedules SET isEnabled = 0, nextTriggerAtMillis = NULL")
    suspend fun disableAllSchedules()
}

@Dao
interface ExecutionLogDao {
    @Query("SELECT * FROM execution_logs ORDER BY startedAtMillis DESC, id DESC LIMIT 200")
    fun observeLogs(): Flow<List<ExecutionLogEntity>>

    @Query("SELECT * FROM execution_logs ORDER BY startedAtMillis DESC, id DESC LIMIT :limit")
    suspend fun getRecentLogs(limit: Int = 10): List<ExecutionLogEntity>

    @Insert
    suspend fun insertLog(log: ExecutionLogEntity): Long

    @Query("UPDATE execution_logs SET message = :message WHERE id = :logId")
    suspend fun updateLogMessage(logId: Long, message: String)

    @Query("DELETE FROM execution_logs")
    suspend fun clearLogs()
}
