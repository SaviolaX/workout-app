package dev.saviola.personalworkout

import dev.saviola.personalworkout.programs.*
import dev.saviola.personalworkout.domain.PlannedDuration
import org.junit.Assert.*
import org.junit.Test

class ProgramDraftTest {
    private val entry = EntryDraft("builtin:squat", weight = "2,5", note = "Slow")
    private val draft = ProgramDraft(name = "Routine", entries = listOf(entry))

    @Test fun validatesInputBeforePersistence() {
        assertNotNull(draft.copy(entries = emptyList()).validated())
        for (bad in listOf(draft.copy(name = " "), draft.copy(preparation = "-1"), draft.copy(rounds = "101"),
            draft.copy(rounds = "100", entries = listOf(entry.copy(sets = "100"), entry.copy(id = freshId()))))) {
            assertNull(bad.validated())
        }
        for (bad in listOf(entry.copy(target = "0"), entry.copy(target = "86401"), entry.copy(sets = ""),
            entry.copy(rest = "3601"), entry.copy(weight = "NaN"), entry.copy(weight = "-1"))) {
            assertNull(draft.copy(entries = listOf(bad)).validated())
        }
    }

    @Test fun countsPreparationBetweenSetRestsAndManualSetsSeparately() {
        val reps = entry.copy(mode = dev.saviola.personalworkout.domain.WorkMode.Repetitions, target = "8", rest = "30")
        val timed = entry.copy(id = freshId(), target = "20", rest = "15")
        val mixed = draft.copy(name = "", entries = listOf(reps, timed))
        assertEquals(PlannedDuration(60, 1), mixed.plannedDuration())
        assertEquals(PlannedDuration(125, 2), mixed.copy(rounds = "2").plannedDuration())
        assertEquals(PlannedDuration(0, 0), mixed.copy(entries = emptyList()).plannedDuration())
        assertNull(mixed.copy(rounds = "").plannedDuration())
        val twoTimed = entry.copy(sets = "2")
        assertEquals(PlannedDuration(90, 0), draft.copy(entries = listOf(twoTimed)).plannedDuration())
        assertEquals(PlannedDuration(90, 2), draft.copy(entries = listOf(twoTimed.copy(rest = "10"),
            reps.copy(id = freshId(), sets = "2", rest = "0"))).plannedDuration())
    }

    @Test fun copyCanBeEditedWithoutSharingEntryIds() {
        val copy = ProgramDraft(draft.validated()!!).duplicate("Copy")
        assertNotEquals(draft.id, copy.id)
        assertNotEquals(entry.id, copy.entries.single().id)
        val saved = copy.validated()!!.entries.single()
        assertEquals(entry.entry().copy(id = saved.id), saved)
        assertEquals(2.5, saved.weightKg!!, 0.0)
    }
}
