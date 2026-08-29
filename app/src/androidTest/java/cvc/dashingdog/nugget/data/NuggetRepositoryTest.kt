package cvc.dashingdog.nugget.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import cvc.dashingdog.nugget.logic.FakeDateProvider
import cvc.dashingdog.nugget.logic.NuggetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import cvc.dashingdog.nugget.logic.PermissionState
import cvc.dashingdog.nugget.logic.BatteryOptimizationState

/**
 * Instrumented tests for NuggetRepository — real Android environment, real
 * DataStore<Preferences>, real file I/O.
 *
 * ALL input-validation tests live here now (not as a JVM test), including
 * the rejection paths. Reasoning (Chris): a JVM test asserting on the raw
 * predicate (e.g. `text.length > NuggetRepository.MAX_NUGGET_LENGTH`)
 * references the same constant it's meant to be guarding, so it can never
 * actually fail when that constant changes — it isn't testing saveNugget()
 * at all, just re-checking arithmetic. A behavioral test that calls
 * saveNugget() and asserts on the real SaveResult is the one that means
 * something: if MAX_NUGGET_LENGTH changes from 180 to 200 (intentionally
 * or otherwise), THIS suite either still passes (intentional, boundary
 * moved correctly) or fails with a clear "expected RejectedTooLong, got
 * Success" assertion — far more diagnosable than a DataStore internals
 * error, especially for anyone else who forks/branches this project later.
 *
 * Each test gets its own uniquely-named file under the app's cache dir to
 * avoid cross-test interference.
 */
@RunWith(AndroidJUnit4::class)
class NuggetRepositoryTest {

    private lateinit var testFile: File
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        testFile = File(context.cacheDir, "nugget_test_${System.nanoTime()}.preferences_pb")
    }

    private fun newRepository(fixedNow: LocalDateTime = LocalDateTime.of(2026, 8, 26, 10, 0)) =
        NuggetRepository(
            NuggetDataStore(PreferenceDataStoreFactory.create(produceFile = { testFile })),
            FakeDateProvider(fixedNow)
        )

    // --- Input validation (requirements §7, §8) ---

    @Test
    fun blankText_rejected_stateUnchanged() = runBlocking {
        val repo = newRepository()

        val result = repo.saveNugget("")

        assertEquals(NuggetRepository.SaveResult.RejectedBlank, result)
        assertEquals(NuggetState.NO_NUGGET_SET, repo.state.first().nuggetState)
    }

    @Test
    fun whitespaceOnlyText_rejected_stateUnchanged() = runBlocking {
        val repo = newRepository()

        val result = repo.saveNugget("   ")

        assertEquals(NuggetRepository.SaveResult.RejectedBlank, result)
        assertEquals(NuggetState.NO_NUGGET_SET, repo.state.first().nuggetState)
    }

    @Test
    fun textOverMaxLength_rejected_stateUnchanged() = runBlocking {
        val repo = newRepository()
        val tooLong = "a".repeat(NuggetRepository.MAX_NUGGET_LENGTH + 1)

        val result = repo.saveNugget(tooLong)

        assertEquals(NuggetRepository.SaveResult.RejectedTooLong, result)
        assertEquals(NuggetState.NO_NUGGET_SET, repo.state.first().nuggetState)
    }

    @Test
    fun textAtExactlyMaxLength_accepted_savesAndRoundTripsCorrectly() = runBlocking {
        val repo = newRepository()
        val exactlyMax = "a".repeat(NuggetRepository.MAX_NUGGET_LENGTH)

        val result = repo.saveNugget(exactlyMax)

        assertEquals(NuggetRepository.SaveResult.Success, result)
        val state = repo.state.first()
        assertEquals(exactlyMax, state.nuggetText)
        assertEquals(NuggetState.NUGGET_SET, state.nuggetState)
        assertEquals(LocalDate.of(2026, 8, 26), state.postedDate)
    }

    @Test
    fun singleCharacterText_accepted_savesAndRoundTripsCorrectly() = runBlocking {
        val repo = newRepository()

        val result = repo.saveNugget("x")

        assertEquals(NuggetRepository.SaveResult.Success, result)
        assertEquals("x", repo.state.first().nuggetText)
    }

    // --- Overwrite behavior (§4A NuggetOverwritten transition, §8) ---

    @Test
    fun overwriteSameDay_lastWriteWins_noDuplicate() = runBlocking {
        val repo = newRepository()

        repo.saveNugget("morning thought")
        repo.saveNugget("actually, this one instead")

        val state = repo.state.first()
        assertEquals("actually, this one instead", state.nuggetText)
        assertEquals(NuggetState.NUGGET_SET, state.nuggetState)
    }

    // --- Process-death simulation ---

    @Test
    fun writeViaOneInstance_readViaFreshInstance_matchesOnDisk() = runBlocking {
        // Give the "writer" DataStore its own explicit scope so we can
        // actually cancel it — simulating the app process dying — before
        // opening a second DataStore on the same file. Without this,
        // DataStore correctly refuses two concurrently-live instances on
        // one file (IllegalStateException: "multiple DataStores active for
        // the same file"), which is real DataStore behavior, not a bug:
        // the earlier version of this test never closed `writer` before
        // constructing `reader`, so it was accidentally testing DataStore's
        // own safety check rather than process-death recovery.
        val writerScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val writer = NuggetRepository(
            NuggetDataStore(
                PreferenceDataStoreFactory.create(scope = writerScope, produceFile = { testFile })
            ),
            FakeDateProvider(LocalDateTime.of(2026, 8, 26, 10, 0))
        )
        writer.saveNugget("persisted across process death")

        // Simulate process death: cancel the writer's scope so its
        // DataStore instance genuinely releases the file before we open a
        // fresh one.
        writerScope.cancel()

        val reader = newRepository()
        assertEquals("persisted across process death", reader.state.first().nuggetText)
    }

    // --- Permission / battery optimization sync (Phase 3) ---

    /**
     * PermissionChecker queries real OS state, not a fake — so we can't
     * assert an exact expected value here (device-dependent). What's
     * behaviorally meaningful and worth locking in: a fresh repository
     * starts at UNKNOWN for both fields (keys absent from a new DataStore
     * file), and after one sync call, both have resolved to a real,
     * non-UNKNOWN value on any device/emulator that supports the relevant
     * APIs (all current test targets do — see dev-practices notes).
     */
    @Test
    fun syncPermissionStates_resolvesFromUnknown() = runBlocking {
        val repo = newRepository()

        val before = repo.state.first()
        assertEquals(PermissionState.UNKNOWN, before.permissionState)
        assertEquals(BatteryOptimizationState.UNKNOWN, before.batteryOptimizationState)

        repo.syncPermissionStates(context)

        val after = repo.state.first()
        assert(after.permissionState != PermissionState.UNKNOWN) {
            "Expected permissionState to resolve away from UNKNOWN after sync"
        }
        assert(after.batteryOptimizationState != BatteryOptimizationState.UNKNOWN) {
            "Expected batteryOptimizationState to resolve away from UNKNOWN after sync"
        }
    }

    /**
     * Calling sync twice in a row (nothing changed in between) should be
     * idempotent — same resolved values both times. This is the
     * observable half of the "only write when changed" optimization in
     * syncPermissionStates(): we can't directly observe whether the second
     * call skipped the DataStore write, but we CAN confirm it didn't
     * corrupt or flip the persisted state, which is what actually matters.
     */
    @Test
    fun syncPermissionStates_calledTwice_isIdempotent() = runBlocking {
        val repo = newRepository()

        repo.syncPermissionStates(context)
        val first = repo.state.first()

        repo.syncPermissionStates(context)
        val second = repo.state.first()

        assertEquals(first.permissionState, second.permissionState)
        assertEquals(first.batteryOptimizationState, second.batteryOptimizationState)
    }

    // --- Reminder time configuration (Phase 3) ---

    @Test
    fun setReminderTime_persistsNewValue() = runBlocking {
        val repo = newRepository()

        repo.setReminderTime(context, 375) // 06:15

        assertEquals(375, repo.state.first().reminderMinutesSinceMidnight)
    }

    @Test
    fun setReminderTime_overwritesPreviousValue() = runBlocking {
        val repo = newRepository()

        repo.setReminderTime(context, 375) // 06:15
        repo.setReminderTime(context, 1200) // 20:00

        assertEquals(1200, repo.state.first().reminderMinutesSinceMidnight)
    }
}