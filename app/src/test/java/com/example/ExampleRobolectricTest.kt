package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.ExecutionLogEntity
import com.example.data.local.ScheduleEntity
import com.example.data.local.StepEntity
import com.example.data.local.TapFlowEntity
import com.example.data.model.ExecutionResult
import com.example.data.model.StepType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: AppDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("AUTOPOS", appName)
    }

    @Test
    fun `room saves and links tap flow with schedule`() = runTest {
        val flowId = db.tapFlowDao().saveTapFlowWithSteps(
            tapFlow = TapFlowEntity(name = "Morning Flow"),
            steps = listOf(
                StepEntity(type = StepType.TAP, x1 = 100, y1 = 200),
                StepEntity(type = StepType.WAIT, durationMs = 750L)
            )
        )
        val scheduleId = db.scheduleDao().insertSchedule(
            ScheduleEntity(
                name = "Morning Schedule",
                tapFlowId = flowId,
                isEnabled = true,
                timeRangesCsv = "08:00-08:30",
                daysCsv = "1,3,5"
            )
        )

        val loaded = db.scheduleDao().getScheduleWithDetails(scheduleId)
        assertNotNull(loaded)
        assertEquals("Morning Schedule", loaded!!.schedule.name)
        assertNotNull(loaded.tapFlowWithSteps)
        assertEquals("Morning Flow", loaded.tapFlowWithSteps!!.tapFlow.name)
        assertEquals(2, loaded.tapFlowWithSteps!!.orderedSteps.size)

        db.executionLogDao().insertLog(
            ExecutionLogEntity(
                scheduleId = scheduleId,
                profileName = "Morning Schedule",
                triggerSource = "Manual",
                startedAtMillis = 1000L,
                finishedAtMillis = 2000L,
                result = ExecutionResult.SUCCESS,
                message = "Completed 2/2 steps"
            )
        )
        val logs = db.executionLogDao().observeLogs().first()
        assertEquals(1, logs.size)
        assertEquals(ExecutionResult.SUCCESS, logs[0].result)
    }
}
