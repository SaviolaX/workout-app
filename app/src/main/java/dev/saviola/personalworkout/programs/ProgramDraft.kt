package dev.saviola.personalworkout.programs

import dev.saviola.personalworkout.domain.*
import java.util.UUID

internal fun freshId(): String = UUID.randomUUID().toString()

internal data class EntryDraft(
    val exerciseId: String,
    val id: String = freshId(),
    val mode: WorkMode = WorkMode.Timed,
    val target: String = "30",
    val sets: String = "1",
    val rest: String = "20",
    val weight: String = "",
    val note: String = "",
) {
    constructor(entry: ProgramEntry) : this(entry.exerciseId, entry.id, entry.mode, entry.target.toString(),
        entry.sets.toString(), entry.restSeconds.toString(), entry.weightKg?.toString().orEmpty(), entry.note.orEmpty())

    fun entry() = ProgramEntry(id, exerciseId, mode, target.toInt(), sets.toInt(), rest.toInt(),
        weight.takeIf { it.isNotBlank() }?.replace(',', '.')?.toDouble(), note.takeIf { it.isNotBlank() })
}

internal data class ProgramDraft(
    val id: String = freshId(),
    val created: Long = System.currentTimeMillis(),
    val name: String = "",
    val preparation: String = "10",
    val rounds: String = "1",
    val entries: List<EntryDraft> = emptyList(),
) {
    constructor(program: WorkoutProgram) : this(program.details.id, program.details.createdAtMillis,
        program.details.name, program.details.preparationSeconds.toString(), program.details.rounds.toString(),
        program.entries.map(::EntryDraft))

    fun duplicate(copyName: String) = copy(id = freshId(), created = System.currentTimeMillis(), name = copyName,
        entries = entries.map { it.copy(id = freshId()) })

    fun estimatedSeconds(): Long? = try {
        dev.saviola.personalworkout.domain.estimatedSeconds(entries.map { it.entry() }, rounds.toInt().also { require(it in 1..100) })
    } catch (_: IllegalArgumentException) {
        null
    }

    fun validated(): WorkoutProgram? = try {
        WorkoutProgram(ProgramDetails(id, name.trim(), preparation.toInt(), rounds.toInt(), created,
            System.currentTimeMillis().coerceAtLeast(created)), entries.map { it.entry() })
    } catch (_: IllegalArgumentException) {
        null
    }
}
