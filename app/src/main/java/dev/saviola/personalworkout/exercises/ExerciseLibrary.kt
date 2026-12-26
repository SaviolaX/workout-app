package dev.saviola.personalworkout.exercises

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.designsystem.WorkoutSpacing
import dev.saviola.personalworkout.domain.ExerciseDefinition

@Composable
internal fun ExerciseLibrary(load: suspend () -> List<ExerciseDefinition>, save: suspend (ExerciseDefinition?, ExerciseDefinition) -> Unit) {
    var records by remember { mutableStateOf<List<ExerciseDefinition>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(attempt) {
        failed = false
        try { records = load() } catch (_: SQLiteException) { failed = true }
    }
    if (failed) {
        Text(stringResource(R.string.library_error))
        Button(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
        return
    }
    val exercises = records ?: run { CircularProgressIndicator(); return }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var equipment by rememberSaveable { mutableIntStateOf(0) }
    var category by rememberSaveable { mutableIntStateOf(0) }
    val detail = exercises.find { it.id == selected && !it.archived }
    var editing by rememberSaveable { mutableStateOf(false) }
    fun refreshed() {
        editing = false
        selected = null
        records = null
        attempt++
    }
    BackHandler(enabled = detail != null) { selected = null }
    if (editing) {
        CustomExerciseEditor(detail, save, ::refreshed) { editing = false }
        return
    }
    if (detail != null) {
        val builtin = catalog.find { it.id == detail.id }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TextButton(onClick = { selected = null }) { Text(stringResource(R.string.back_library)) }
            val name = builtin?.let { stringResource(it.name) } ?: detail.name
            val cue = builtin?.let { stringResource(it.cue) } ?: detail.instructions
            Text(name, style = MaterialTheme.typography.titleLarge)
            ExercisePicture(detail.media)
            Text(cue)
            Text(builtin?.let { stringResource(it.category) } ?: metadataLabel(detail.category))
            Text(builtin?.let { stringResource(it.equipment) } ?: metadataLabel(detail.equipment))
            if (detail.supportsTime) Text(stringResource(R.string.timed))
            if (detail.supportsReps) Text(stringResource(R.string.reps))
            if (builtin == null) TextButton(onClick = { editing = true }) { Text(stringResource(R.string.edit_item)) }
        }
        return
    }
    val resources = LocalContext.current.resources
    val available = exercises.filterNot { it.archived }.map { it.id }.toSet()
    val matches = catalog.filter { it.id != LEGACY_REVERSE_LUNGE_ID && it.id in available && (equipment == 0 || it.equipment == equipment) &&
        (category == 0 || it.category == category) && resources.getString(it.name).contains(query.trim(), ignoreCase = true) }
    val custom = exercises.filter { it.id.startsWith("custom:") && !it.archived &&
        (equipment == 0 || resources.getResourceEntryName(equipment) == it.equipment) &&
        (category == 0 || resources.getResourceEntryName(category) == it.category) &&
        it.name.contains(query.trim(), ignoreCase = true) }
    val resultCount = matches.size + custom.size
    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
        verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.search_exercises)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                FlowRow {
                    FilterMenu(R.string.all_equipment, catalog.map { it.equipment }.distinct(), equipment) { equipment = it }
                    FilterMenu(R.string.all_categories, catalog.map { it.category }.distinct(), category) { category = it }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Text(stringResource(R.string.library_result_count, resultCount),
                        modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically),
                        style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { editing = true }) { Text(stringResource(R.string.create_exercise)) }
                }
                if (resultCount == 0) {
                    Text(stringResource(R.string.no_matches))
                    if (query.isNotEmpty() || equipment != 0 || category != 0) {
                        TextButton(onClick = { query = ""; equipment = 0; category = 0 }) {
                            Text(stringResource(R.string.reset_library_filters))
                        }
                    }
                }
            }
        }
        items(custom, key = { it.id }) { item ->
            ExerciseCard(item.name, metadataLabel(item.category), metadataLabel(item.equipment)) { selected = item.id }
        }
        items(matches, key = { it.id }) { item ->
            ExerciseCard(stringResource(item.name), stringResource(item.category), stringResource(item.equipment)) { selected = item.id }
        }
    }
}

@Composable
private fun ExerciseCard(name: String, category: String, equipment: String, open: () -> Unit) {
    OutlinedCard(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(WorkoutSpacing.screen), verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.exercise_card_metadata, category, equipment),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun FilterMenu(all: Int, options: List<Int>, selection: Int, includeAll: Boolean = true, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(stringResource(if (selection == 0) all else selection)) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (option in if (includeAll) listOf(0) + options else options) {
                DropdownMenuItem(text = { Text(stringResource(if (option == 0) all else option)) },
                    onClick = { onSelect(option); expanded = false })
            }
        }
    }
}

@Composable
internal fun metadataLabel(key: String): String {
    val resources = LocalContext.current.resources
    val label = catalog.flatMap { listOf(it.category, it.equipment) }.find { resources.getResourceEntryName(it) == key }
    return label?.let { stringResource(it) } ?: key
}

@Composable
internal fun ExercisePicture(key: String?) {
    val context = LocalContext.current
    val image by produceState<android.graphics.Bitmap?>(null, key) {
        value = null
        if (key != null) value = dev.saviola.personalworkout.data.ExerciseImages(context).read(key)
    }
    val bitmap = image
    if (bitmap == null) ExercisePlaceholder()
    else Image(bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth().height(128.dp))
}

@Composable
internal fun ExercisePlaceholder() {
    Image(painterResource(R.drawable.exercise_placeholder), contentDescription = null,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary))
}
