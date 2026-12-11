package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.data.model.ExecutionResult
import com.example.data.model.StepType

@Entity(tableName = "tap_flows")
data class TapFlowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "steps",
    foreignKeys = [
        ForeignKey(
            entity = TapFlowEntity::class,
            parentColumns = ["id"],
            childColumns = ["tapFlowId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["tapFlowId"])]
)
data class StepEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tapFlowId: Long = 0,
    val sortOrder: Int = 0,
    val title: String = "",
    val type: StepType,
    val x1: Int = 0,
    val y1: Int = 0,
    val x2: Int = 0,
    val y2: Int = 0,
    val durationMs: Long = 500L,
    val packageName: String = "",
    val textQuery: String = "",
    val exactMatch: Boolean = false
)

@Entity(
    tableName = "schedules",
    foreignKeys = [
        ForeignKey(
            entity = TapFlowEntity::class,
            parentColumns = ["id"],
            childColumns = ["tapFlowId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["tapFlowId"])]
)
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val tapFlowId: Long? = null,
    val isEnabled: Boolean = true,
    val timeRangesCsv: String = "09:00-09:15",
    val daysCsv: String = "1,2,3,4,5,6,7",
    val nextTriggerAtMillis: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "execution_logs")
data class ExecutionLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: Long?,
    val profileName: String,
    val triggerSource: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long,
    val result: ExecutionResult,
    val message: String
)

data class TapFlowWithSteps(
    @Embedded val tapFlow: TapFlowEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "tapFlowId"
    )
    val steps: List<StepEntity>
) {
    val orderedSteps: List<StepEntity>
        get() = steps.sortedBy { it.sortOrder }
}

data class ScheduleWithDetails(
    @Embedded val schedule: ScheduleEntity,
    @Relation(
        entity = TapFlowEntity::class,
        parentColumn = "tapFlowId",
        entityColumn = "id"
    )
    val tapFlowWithSteps: TapFlowWithSteps?
)
