package dev.saviola.personalworkout.data

import dev.saviola.personalworkout.domain.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class LocalWorkoutsTest {
    private val context = RuntimeEnvironment.getApplication()
    private var db = WorkoutDatabase.open(context)
    private var store = LocalWorkouts(db)
    private val exercise = ExerciseDefinition(
        "custom:press", "Press", "Press upward", "strength", "dumbbell", false, false, true, null,
    )
    private val first = ProgramEntry("first", exercise.id, WorkMode.Repetitions, 8, 1, 30)
    private val second = first.copy(id = "second", target = 10)
    private val program = WorkoutProgram(ProgramDetails("p", "Morning", 0, 1, 1, 1), listOf(first, second))

    @After fun close() = db.close()

    @Test fun templateIsInstalledOnlyOnceEvenAfterEditOrDeletion() = runBlocking {
        val movement = exercise.copy(id = "builtin:press")
        val template = program.copy(entries = listOf(first.copy(exerciseId = movement.id)))
        suspend fun load() = store.loadBundledCatalog(listOf(movement), listOf(template))
        load()
        assertEquals(template, store.program("p"))
        val edited = template.copy(details = template.details.copy(name = "Personal program"))
        store.saveProgram(edited)
        load()
        assertEquals(edited, store.program("p"))
        store.deleteProgram("p")
        load()
        assertNull(store.program("p"))
    }

    @Test fun installedTemplateTitlesFollowLocaleUntilEdited() = runBlocking {
        val movement = exercise.copy(id = "builtin:press")
        val uk = program.copy(details = program.details.copy(name = "Ранок", createdAtMillis = 0, updatedAtMillis = 0),
            entries = listOf(first.copy(exerciseId = movement.id)))
        val en = uk.copy(details = uk.details.copy(name = "Morning"))
        suspend fun load(template: WorkoutProgram) = store.loadBundledCatalog(listOf(movement), listOf(template))
        for (template in listOf(uk, en, uk)) {
            load(template)
            assertEquals(template, store.program("p"))
        }
        val edited = uk.copy(details = uk.details.copy(name = "Моя програма", updatedAtMillis = 1))
        store.saveProgram(edited)
        load(en)
        assertEquals(edited, store.program("p"))
    }

    @Test fun revisedTemplateUpdatesOnlyUntouchedEntries() = runBlocking {
        val original = exercise.copy(id = "builtin:row")
        val right = original.copy(id = "builtin:row_right")
        val left = original.copy(id = "builtin:row_left")
        val old = program.copy(details = program.details.copy(createdAtMillis = 0, updatedAtMillis = 0),
            entries = listOf(first.copy(exerciseId = original.id)))
        val revised = old.copy(entries = listOf(first.copy(exerciseId = right.id), second.copy(exerciseId = left.id)))
        store.loadBundledCatalog(listOf(original), listOf(old))
        suspend fun upgrade() = store.loadBundledCatalog(listOf(original.copy(archived = true), right, left), listOf(revised))
        upgrade()
        assertEquals(revised, store.program("p"))
        val edited = revised.copy(details = revised.details.copy(updatedAtMillis = 10), entries = revised.entries.reversed())
        store.saveProgram(edited)
        upgrade()
        assertEquals(edited, store.program("p"))
        store.deleteProgram("p")
        upgrade()
        assertNull(store.program("p"))
    }

    @Test fun archivedEntriesRemainEditableButCannotBeAddedAndUsedModesCannotBeRemoved() = runBlocking {
        store.saveExercise(exercise)
        store.saveProgram(program)
        val archived = exercise.copy(name = "New name", archived = true)
        store.saveExercise(archived)
        assertEquals(listOf(archived), store.loadBundledCatalog(emptyList()))
        assertTrue(runCatching { store.saveExercise(archived.copy(supportsTime = true, supportsReps = false)) }
            .exceptionOrNull() is IllegalArgumentException)
        val edited = program.copy(entries = listOf(first.copy(target = 3)))
        store.saveProgram(edited)
        assertTrue(runCatching { store.saveProgram(program) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(edited, store.program("p"))
        assertEquals(archived, store.exercises().single())
    }

    @Test fun checkpointAndStepsSurviveReopenAndFinalizeTogetherOnce() = runBlocking {
        val initial = PlayerState(Phase.RepWork)
        val names = mapOf(exercise.id to exercise.name)
        store.startWorkout(ActiveWorkout("s", program, names, initial, 0), java.time.ZoneId.of("UTC"))
        val step = PerformedStep(first.id, exercise.id, exercise.name, 1, 1, first.mode, first.target,
            StepStatus.Completed, 700, 5, 2.5)
        val rest = PlayerState(Phase.Rest, revision = 1, extendedRestMillis = 16_000)
        repeat(2) { store.checkpoint("s", rest, listOf(step), null, 1000) }
        db.close()
        db = WorkoutDatabase.open(context)
        store = LocalWorkouts(db)
        assertEquals(ActiveWorkout("s", program, names, rest, 0), store.activeWorkout())
        val end = PlayerState(Phase.Interrupted, revision = 3)
        // Duplicate set identity makes insertion into immutable history fail after staging.
        assertTrue(runCatching {
            store.checkpoint("s", end, listOf(step), SessionStatus.Interrupted, 2000)
        }.isFailure)
        assertNull(store.session("s"))
        assertEquals(rest, store.activeWorkout()!!.state)
        repeat(2) {
            val recorded = store.checkpoint("s", end, emptyList(), SessionStatus.Interrupted, 3000,
                listOf(PlayerEffect.RestEnded(0, 100)))
            assertEquals(listOf(step.copy(restElapsedMillis = 100)), recorded)
        }
        assertNull(store.activeWorkout())
        assertEquals(SessionStatus.Interrupted, store.sessionLog().single().status)
        assertEquals(2, store.sessionLog().single().plannedSets)
        assertEquals(listOf(step.copy(restElapsedMillis = 100)), store.session("s")!!.steps)
    }

    @Test fun skippingEverySetReturnsResultsWithoutSavingHistory() = runBlocking {
        val initial = PlayerState(Phase.RepWork)
        store.startWorkout(ActiveWorkout("skips", program, emptyMap(), initial, 0), java.time.ZoneId.of("UTC"))
        val skipped = PerformedStep(first.id, exercise.id, exercise.name, 1, 1, first.mode, first.target,
            StepStatus.Skipped, 100, null, null)
        val end = PlayerState(Phase.Completed, revision = 1)
        assertEquals(listOf(skipped), store.checkpoint("skips", end, listOf(skipped), SessionStatus.Completed, 100))
        assertNull(store.checkpoint("skips", end, listOf(skipped), SessionStatus.Completed, 100))
        assertNull(store.activeWorkout())
        assertTrue(store.sessionLog().isEmpty())
    }

    private fun legacyDatabase(version: Int, seed: (android.database.sqlite.SQLiteDatabase) -> Unit) {
        db.close()
        val schema = javaClass.getResource("/dev.saviola.personalworkout.data.WorkoutDatabase/$version.json")!!.readText()
        val entities = org.json.JSONObject(schema).getJSONObject("database").getJSONArray("entities")
        context.openOrCreateDatabase("workouts.db", 0, null).use { legacy ->
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                fun create(sql: String) = legacy.execSQL(sql.replace("\${TABLE_NAME}", table))
                create(entity.getString("createSql"))
                val indices = entity.optJSONArray("indices") ?: continue
                for (i in 0 until indices.length()) create(indices.getJSONObject(i).getString("createSql"))
            }
            seed(legacy)
            legacy.version = version
        }
        db = WorkoutDatabase.open(context)
        store = LocalWorkouts(db)
    }

    @Test fun oldStepsKeepTheirSnapshotsWithoutInventingRest() = runBlocking {
        legacyDatabase(3) { legacy ->
            legacy.execSQL("INSERT INTO sessions VALUES ('s','p','Old program',0,16000,'1970-01-01','UTC','Completed',1)")
            legacy.execSQL("INSERT INTO performed_steps VALUES ('s',0,'e','custom:x','Old name',1,1,'Repetitions',10,'Completed',1200,8,5.0)")
        }
        val session = store.session("s")!!
        assertEquals("Old program", session.details.programName)
        assertEquals(PerformedStep("e", "custom:x", "Old name", 1, 1, WorkMode.Repetitions, 10,
            StepStatus.Completed, 1200, 8, 5.0, null), session.steps.single())
    }

    @Test fun versionEightRecoversPausedRoundWithoutAnyReplacements() = runBlocking {
        legacyDatabase(8) { legacy ->
            legacy.execSQL("INSERT INTO active_session VALUES (1,'s',0,'UTC','p','Routine',0,2,0,0,'TimedWork',1,250,1,5,NULL)")
            legacy.execSQL("INSERT INTO active_entries VALUES (0,'Hold','e','custom:x','Timed',15,1,0,NULL,NULL)")
        }
        val active = checkNotNull(store.activeWorkout())
        assertTrue(active.replacements.isEmpty())
        val session = WorkoutEngine(ExecutionPlan(active.program, active.replacements)) { 0L }
        session.recover(active.state)
        assertTrue(session.state.paused)
        assertEquals(2, session.plan.sets[session.state.index].round)
        assertEquals(14_750L, session.remainingMillis)
    }

    @Test fun versionSevenPreservesPersonalArtworkProgramAndHistory() = runBlocking {
        val images = ExerciseImages(context)
        val bytes = android.util.Base64.decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aWQAAAABJRU5ErkJggg==", 0)
        val key = images.restore(bytes)
        legacyDatabase(7) { legacy ->
            legacy.execSQL("INSERT INTO exercises VALUES ('custom:x','Photo','Cue','strength','bodyweight',0,1,1,?,0)", arrayOf(key))
            legacy.execSQL("INSERT INTO programs VALUES (0,'p','Personal',0,1,1,1)")
            legacy.execSQL("INSERT INTO entries VALUES ('p',0,'e','custom:x','Timed',5,1,0,NULL,NULL)")
            legacy.execSQL("INSERT INTO sessions VALUES ('s','p','Snapshot',0,5000,'1970-01-01','UTC','Interrupted',1)")
        }
        assertEquals(key, store.exercises().single().media)
        assertArrayEquals(bytes, images.file(key)!!.readBytes())
        assertEquals("custom:x", store.program("p")!!.entries.single().exerciseId)
        assertEquals("Snapshot", store.session("s")!!.details.programName)
        assertNull(store.session("s")!!.details.plannedSets)
        assertTrue(db.workouts().artwork().isEmpty())
    }

    @Test fun prototypeUpgradeRetiresOldProgramsAndCanBackUpTheNewCatalog() = runBlocking {
        legacyDatabase(4) { db ->
            for (id in listOf("builtin:squat", "custom:squat")) {
                db.execSQL("INSERT INTO exercises VALUES (?, 'Squat','Cue','strength','bodyweight',0,1,1,NULL,0)", arrayOf(id))
            }
            db.execSQL("INSERT INTO programs VALUES (0,'old','Prototype',0,1,0,0)")
            db.execSQL("INSERT INTO entries VALUES ('old',0,'entry','builtin:squat','Timed',5,1,0,NULL,NULL)")
            db.execSQL("INSERT INTO sessions VALUES ('s','old','Prototype',0,5000,'1970-01-01','UTC','Completed',1)")
        }
        val current = exercise.copy(id = "builtin:gentle_march")
        val template = program.copy(entries = listOf(first.copy(exerciseId = current.id)))
        store.loadBundledCatalog(listOf(current), listOf(template))
        db.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
        assertEquals(setOf("custom:squat", current.id), store.exercises().map { it.id }.toSet())
        assertEquals(listOf(template.details), store.programs())
        val backups = WorkoutBackups(context, store, listOf(current))
        val bytes = java.io.ByteArrayOutputStream()
        backups.export { bytes }
        val freshDb = androidx.room.Room.inMemoryDatabaseBuilder(context, WorkoutDatabase::class.java).build()
        try {
            val freshStore = LocalWorkouts(freshDb)
            val restore = WorkoutBackups(context, freshStore, listOf(current))
            restore.restore(restore.preview { bytes.toByteArray().inputStream() })
            assertEquals(template, freshStore.program(template.details.id))
            assertEquals("Prototype", freshStore.session("s")!!.details.programName)
            assertEquals(setOf("custom:squat", current.id), freshStore.exercises().map { it.id }.toSet())
        } finally {
            freshDb.close()
        }
    }

    @Test fun versionOneProgramsKeepTheirOrderAndCanBeMovedAfterUpgrade() = runBlocking<Unit> {
        legacyDatabase(1) { it.execSQL("INSERT INTO programs VALUES ('a','A',10,1,1,1),('b','B',8,2,1,2)") }
        assertEquals(listOf("b", "a"), store.programs().map { it.id })
        val older = store.program("a")!!
        store.saveProgram(older.copy(details = older.details.copy(name = "Edited", updatedAtMillis = 3)))
        assertEquals(listOf("b", "a"), store.programs().map { it.id })
        store.moveProgram("a", -1)
        db.close()
        db = WorkoutDatabase.open(context)
        assertEquals(listOf("Edited", "B"), LocalWorkouts(db).programs().map { it.name })
    }

    @Test fun reorderSurvivesReopenAndInvalidReplacementRollsBack() = runBlocking<Unit> {
        store.saveExercise(exercise)
        store.saveProgram(program)
        val reversed = program.copy(entries = listOf(second, first))
        store.saveProgram(reversed)
        db.close()
        db = WorkoutDatabase.open(context)
        store = LocalWorkouts(db)
        assertEquals(reversed, store.program("p"))
        assertEquals(listOf(exercise), store.exercises())
        for (invalid in listOf(first.copy(exerciseId = "unknown"), first.copy(mode = WorkMode.Timed))) {
            val failure = runCatching { store.saveProgram(program.copy(entries = listOf(invalid))) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
            assertEquals(reversed, store.program("p"))
        }
        assertThrows(IllegalArgumentException::class.java) { program.copy(entries = listOf(first, first)) }
    }

    @Test fun historyIsIndependentOfProgramsAndDuplicateWritesAreAtomic() = runBlocking {
        store.saveExercise(exercise)
        store.saveProgram(program)
        val details = SessionDetails("s", "p", "Morning", 0, 60000, "1970-01-01", "UTC", SessionStatus.Completed)
        val step = PerformedStep("first", exercise.id, "Press", 1, 1, WorkMode.Repetitions, 8,
            StepStatus.Completed, 5000, 7, null)
        val session = SessionRecord(details, listOf(step))
        assertTrue(runCatching { store.recordSession(session.copy(steps = listOf(step, step))) }.isFailure)
        assertNull(store.session("s"))
        store.recordSession(session)
        assertTrue(runCatching { store.recordSession(session.copy(steps = emptyList())) }.isFailure)
        store.saveExercise(exercise.copy(name = "Renamed", archived = true))
        store.deleteProgram("p")
        assertNull(store.program("p"))
        assertTrue(store.programs().isEmpty())
        db.close()
        db = WorkoutDatabase.open(context)
        assertEquals(session, LocalWorkouts(db).session("s"))
    }
}
