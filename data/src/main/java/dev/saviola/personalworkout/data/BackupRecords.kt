package dev.saviola.personalworkout.data

import dev.saviola.personalworkout.domain.*
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

internal data class BackupRecords(
    val exercises: List<ExerciseDefinition>,
    val programs: List<WorkoutProgram>,
    val sessions: List<SessionRecord>,
    val overrides: List<ArtworkOverride> = emptyList(),
) {
    val mediaKeys get() = (exercises.mapNotNull { it.media } + overrides.map { it.fileKey }).toSet()

    fun validate(bundled: List<ExerciseDefinition>) {
        require(exercises.all { it.id.startsWith("custom:") })
        val definitions = (exercises + bundled).associateBy { it.id }
        require(definitions.size == exercises.size + bundled.size)
        require(overrides.distinctBy { it.exerciseId }.size == overrides.size)
        for (item in overrides) {
            if (item.exerciseId.startsWith("builtin:") && item.exerciseId !in definitions) throw MissingBundledArtwork()
            require(item.exerciseId in definitions && item.mimeType == ExerciseImages.mimeType(item.fileKey))
        }
        require(programs.distinctBy { it.details.id }.size == programs.size)
        require(sessions.distinctBy { it.details.id }.size == sessions.size)
        val entries = mutableSetOf<String>()
        for (program in programs) for (entry in program.entries) {
            require(entries.add(entry.id))
            val exercise = requireNotNull(definitions[entry.exerciseId])
            require(if (entry.mode == WorkMode.Repetitions) exercise.supportsReps else exercise.supportsTime)
        }
        for (session in sessions) {
            session.details.plannedSets?.let { require(session.steps.size <= it) }
            require(session.steps.distinctBy { Triple(it.entryId, it.round, it.setNumber) }.size == session.steps.size)
        }
    }
}

/** Positional fields are part of version 1; a different layout requires a new version. */
class MissingBundledArtwork : IllegalArgumentException("Backup references an unavailable built-in exercise")

internal object BackupCodec {
    private const val MAGIC = 0x5057424B // PWBK
    private const val MAX_ROWS = 100_000
    private const val MAX_STRING_BYTES = 1024 * 1024

    fun write(records: BackupRecords, output: OutputStream, version: Int = 2) = with(DataOutputStream(output)) {
        require(version in 1..2)
        val rowCount = records.exercises.size.toLong() +
            records.programs.sumOf { 1L + it.entries.size } + records.sessions.sumOf { 1L + it.steps.size } +
            (if (version == 2) records.overrides.size else 0)
        require(rowCount <= MAX_ROWS)
        writeInt(MAGIC)
        writeInt(version)
        writeInt(records.exercises.size)
        for (e in records.exercises) {
            text(e.id); text(e.name); text(e.instructions); text(e.category); text(e.equipment)
            writeBoolean(e.isStatic); writeBoolean(e.supportsTime); writeBoolean(e.supportsReps)
            optionalText(e.media); writeBoolean(e.archived)
        }
        writeInt(records.programs.size)
        for ((p, entries) in records.programs) {
            text(p.id); text(p.name); writeInt(p.preparationSeconds); writeInt(p.rounds)
            writeLong(p.createdAtMillis); writeLong(p.updatedAtMillis)
            writeInt(entries.size)
            for (e in entries) {
                text(e.id); text(e.exerciseId); text(e.mode.name); writeInt(e.target); writeInt(e.sets)
                writeInt(e.restSeconds); optionalWeight(e.weightKg); optionalText(e.note)
            }
        }
        writeInt(records.sessions.size)
        for ((s, steps) in records.sessions) {
            text(s.id); text(s.programId); text(s.programName); writeLong(s.startedAtMillis); writeLong(s.endedAtMillis)
            text(s.localDate); text(s.zoneId); text(s.status.name); writeInt(s.recordVersion)
            if (version == 2) writeInt(s.plannedSets ?: 0)
            writeInt(steps.size)
            for (step in steps) {
                text(step.entryId); text(step.exerciseId); text(step.exerciseName); writeInt(step.round); writeInt(step.setNumber)
                text(step.mode.name); writeInt(step.target); text(step.status.name); writeLong(step.elapsedMillis)
                writeBoolean(step.actualReps != null); step.actualReps?.let(::writeInt)
                optionalWeight(step.actualWeightKg)
                writeBoolean(step.restElapsedMillis != null); step.restElapsedMillis?.let(::writeLong)
            }
        }
        if (version == 2) {
            writeInt(records.overrides.size)
            for (item in records.overrides) {
                text(item.exerciseId); text(item.fileKey); text(item.mimeType)
            }
        }
    }

    fun read(input: InputStream): BackupRecords = with(DataInputStream(input)) {
        require(readInt() == MAGIC)
        val version = readInt()
        require(version in 1..2) { "Unsupported backup format" }
        var remainingRows = MAX_ROWS
        fun count(): Int = readInt().also { require(it in 0..remainingRows); remainingRows -= it }
        val exercises = List(count()) {
            ExerciseDefinition(text(), text(), text(), text(), text(), flag(), flag(), flag(), optionalText(), flag())
        }
        val programs = List(count()) {
            val details = ProgramDetails(text(), text(), readInt(), readInt(), readLong(), readLong())
            WorkoutProgram(details, List(count()) {
                ProgramEntry(text(), text(), WorkMode.valueOf(text()), readInt(), readInt(), readInt(),
                    optionalWeight(), optionalText())
            })
        }
        val sessions = List(count()) {
            val details = SessionDetails(text(), text(), text(), readLong(), readLong(), text(), text(),
                SessionStatus.valueOf(text()), readInt(), if (version == 2) readInt().takeUnless { it == 0 } else null)
            SessionRecord(details, List(count()) {
                PerformedStep(text(), text(), text(), readInt(), readInt(), WorkMode.valueOf(text()), readInt(),
                    StepStatus.valueOf(text()), readLong(), if (flag()) readInt() else null,
                    optionalWeight(), if (flag()) readLong() else null)
            })
        }
        val overrides = if (version == 2) List(count()) { ArtworkOverride(text(), text(), text()) } else emptyList()
        require(read() == -1)
        BackupRecords(exercises, programs, sessions, overrides)
    }

    private fun DataOutputStream.text(value: String) {
        val bytes = value.encodeToByteArray()
        require(bytes.size <= MAX_STRING_BYTES)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.text(): String {
        val size = readInt()
        require(size in 0..MAX_STRING_BYTES)
        return ByteArray(size).also(::readFully).decodeToString(throwOnInvalidSequence = true)
    }

    private fun DataInputStream.flag(): Boolean = when (readUnsignedByte()) {
        0 -> false
        1 -> true
        else -> throw IllegalArgumentException("Invalid Boolean")
    }

    private fun DataOutputStream.optionalText(value: String?) {
        writeBoolean(value != null)
        value?.let { text(it) }
    }
    private fun DataInputStream.optionalText() = if (flag()) text() else null
    private fun DataOutputStream.optionalWeight(value: Double?) {
        writeBoolean(value != null)
        value?.let(::writeDouble)
    }
    private fun DataInputStream.optionalWeight() = if (flag()) readDouble() else null
}
