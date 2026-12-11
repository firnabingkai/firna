package com.example.data.export

import com.example.data.local.StepEntity
import com.example.data.local.TapFlowEntity
import com.example.data.local.TapFlowWithSteps
import com.example.data.model.StepType
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

@JsonClass(generateAdapter = true)
data class ExportTapFlowBundleDto(
    val schemaVersion: Int = 3,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val tapFlows: List<ExportTapFlowDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExportTapFlowDto(
    val schemaVersion: Int = 3,
    val name: String = "Imported Tap Flow",
    val steps: List<ExportStepDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExportStepDto(
    val title: String = "",
    val type: String,
    val x1: Int = 0,
    val y1: Int = 0,
    val x2: Int = 0,
    val y2: Int = 0,
    val durationMs: Long = 500L,
    val packageName: String = "",
    val textQuery: String = "",
    val exactMatch: Boolean = false
)

data class ImportedTapFlowGraph(
    val tapFlow: TapFlowEntity,
    val steps: List<StepEntity>
)

object TapFlowJsonSerializer {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val bundleAdapter = moshi.adapter(ExportTapFlowBundleDto::class.java).indent("  ")
    private val singleFlowAdapter = moshi.adapter(ExportTapFlowDto::class.java).indent("  ")

    fun exportTapFlows(flows: List<TapFlowWithSteps>): String {
        val dto = ExportTapFlowBundleDto(
            schemaVersion = 3,
            exportedAtMillis = System.currentTimeMillis(),
            tapFlows = flows.map { it.toExportDto() }
        )
        return bundleAdapter.toJson(dto)
    }

    fun exportSingleTapFlow(name: String, steps: List<StepEntity>): String {
        val dto = ExportTapFlowDto(
            schemaVersion = 3,
            name = name,
            steps = steps.sortedBy { it.sortOrder }.map { it.toExportDto() }
        )
        return singleFlowAdapter.toJson(dto)
    }

    fun importTapFlows(json: String): List<ImportedTapFlowGraph> {
        val trimmed = json.trim()
        if (trimmed.isEmpty()) throw IllegalArgumentException("JSON file is empty")

        val bundle = runCatching { bundleAdapter.fromJson(trimmed) }.getOrNull()
        val rawFlows = when {
            bundle != null && bundle.tapFlows.isNotEmpty() -> bundle.tapFlows
            else -> {
                val single = runCatching { singleFlowAdapter.fromJson(trimmed) }.getOrNull()
                if (single != null && (single.steps.isNotEmpty() || single.name.isNotBlank())) {
                    listOf(single)
                } else {
                    emptyList()
                }
            }
        }

        if (rawFlows.isEmpty()) {
            throw IllegalArgumentException("No valid Tap Flows found in JSON")
        }

        return rawFlows.map { dto ->
            ImportedTapFlowGraph(
                tapFlow = TapFlowEntity(
                    id = 0L,
                    name = dto.name.trim().ifEmpty { "Imported Tap Flow" }
                ),
                steps = dto.steps.mapIndexed { idx, stepDto ->
                    stepDto.toStepEntity(idx)
                }
            )
        }
    }

    fun ExportStepDto.toStepEntity(sortOrder: Int): StepEntity {
        val stepType = runCatching { StepType.valueOf(type.uppercase()) }
            .getOrDefault(StepType.TAP)
        return StepEntity(
            id = 0L,
            tapFlowId = 0L,
            sortOrder = sortOrder,
            title = title.trim(),
            type = stepType,
            x1 = x1.coerceAtLeast(0),
            y1 = y1.coerceAtLeast(0),
            x2 = x2.coerceAtLeast(0),
            y2 = y2.coerceAtLeast(0),
            durationMs = durationMs.coerceAtLeast(0L),
            packageName = packageName.trim(),
            textQuery = textQuery.trim(),
            exactMatch = exactMatch
        )
    }

    private fun StepEntity.toExportDto(): ExportStepDto = ExportStepDto(
        title = title,
        type = type.name,
        x1 = x1,
        y1 = y1,
        x2 = x2,
        y2 = y2,
        durationMs = durationMs,
        packageName = packageName,
        textQuery = textQuery,
        exactMatch = exactMatch
    )

    private fun TapFlowWithSteps.toExportDto(): ExportTapFlowDto = ExportTapFlowDto(
        name = tapFlow.name,
        steps = orderedSteps.map { it.toExportDto() }
    )
}
