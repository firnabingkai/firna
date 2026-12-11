package com.example.data.local

import androidx.room.TypeConverter
import com.example.data.model.ExecutionResult
import com.example.data.model.StepType

class RoomConverters {
    @TypeConverter
    fun fromStepType(value: StepType): String = value.name

    @TypeConverter
    fun toStepType(value: String): StepType =
        runCatching { StepType.valueOf(value) }.getOrDefault(StepType.TAP)

    @TypeConverter
    fun fromExecutionResult(value: ExecutionResult): String = value.name

    @TypeConverter
    fun toExecutionResult(value: String): ExecutionResult =
        runCatching { ExecutionResult.valueOf(value) }.getOrDefault(ExecutionResult.FAILED)
}
