package dev.saviola.personalworkout.exercises

import android.database.sqlite.SQLiteException
import android.graphics.BitmapFactory
import dev.saviola.personalworkout.WorkoutSheet
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class ExerciseFilters(query: String = "", equipment: Int = 0, category: Int = 0) {
    var query by mutableStateOf(query)
    var equipment by mutableIntStateOf(equipment)
    var category by mutableIntStateOf(category)
}

@Composable
internal fun rememberExerciseFilters(): ExerciseFilters = rememberSaveable(saver = listSaver(
    save = { listOf(it.query, it.equipment, it.category) },
    restore = { ExerciseFilters(it[0] as String, it[1] as Int, it[2] as Int) },
)) { ExerciseFilters() }

@Composable
internal fun ExerciseLibrary(filters: ExerciseFilters, load: suspend () -> List<ExerciseDefinition>, save: suspend (ExerciseDefinition?, ExerciseDefinition) -> Unit) {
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
    val browserState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val detail = exercises.find { it.id == selected && !it.archived }
    var editing by rememberSaveable { mutableStateOf(false) }
    fun refreshed() {
        editing = false
        selected = null
        records = null
        attempt++
    }
    if (editing) {
        CustomExerciseEditor(detail, save, ::refreshed) { editing = false }
        return
    }
    if (detail != null) {
        WorkoutSheet(R.string.exercise_details, R.string.back_library, { selected = null }) {
            ExerciseDetails(detail, edit = { editing = true })
        }
    }
    browserState.SaveableStateProvider("library") {
        ExerciseBrowser(exercises, filters = filters, onOpen = { selected = it }, create = { editing = true })
    }
}

@Composable
internal fun ExerciseBrowser(exercises: List<ExerciseDefinition>, onOpen: (String) -> Unit, create: (() -> Unit)? = null,
    filters: ExerciseFilters = rememberExerciseFilters(), cardAction: (@Composable (String, String) -> Unit)? = null) {
    val query = filters.query
    val equipment = filters.equipment
    val category = filters.category
    val resources = LocalContext.current.resources
    val available = exercises.filterNot { it.archived }.map { it.id }.toSet()
    val matches = catalog.filter { it.id in available && (equipment == 0 || it.equipment == equipment) &&
        (category == 0 || it.category == category) && resources.getString(it.name).contains(query.trim(), ignoreCase = true) }
    val custom = exercises.filter { it.id.startsWith("custom:") && !it.archived &&
        (equipment == 0 || resources.getResourceEntryName(equipment) == it.equipment) &&
        (category == 0 || resources.getResourceEntryName(category) == it.category) &&
        it.name.contains(query.trim(), ignoreCase = true) }
    val cards = custom.map { ExerciseTile(it.id, it.name, metadataLabel(it.category), metadataLabel(it.equipment), it.media) } +
        matches.map { ExerciseTile(it.id, stringResource(it.name), stringResource(it.category), stringResource(it.equipment), null) }
    val header: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
            OutlinedTextField(query, { filters.query = it }, label = { Text(stringResource(R.string.search_exercises)) },
                shape = RoundedCornerShape(16.dp),
                leadingIcon = { Icon(painterResource(R.drawable.search_library), null, Modifier.size(20.dp)) },
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant),
                trailingIcon = if (query.isEmpty()) null else {
                    {
                        IconButton(onClick = { filters.query = "" }) {
                            Icon(painterResource(R.drawable.clear_query), stringResource(R.string.clear_exercise_search))
                        }
                    }
                }, singleLine = true, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterMenu(R.string.all_equipment, exerciseEquipment, equipment) { filters.equipment = it }
                FilterMenu(R.string.all_categories, exerciseCategories, category) { filters.category = it }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                Text(stringResource(R.string.library_result_count, cards.size),
                    modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically),
                    style = MaterialTheme.typography.labelLarge)
                if (create != null) OutlinedButton(onClick = create) { Text(stringResource(R.string.create_exercise)) }
            }
            if (cards.isEmpty()) {
                Text(stringResource(R.string.no_matches))
                if (query.isNotEmpty() || equipment != 0 || category != 0) {
                    OutlinedButton(onClick = { filters.query = ""; filters.equipment = 0; filters.category = 0 }) {
                        Text(stringResource(R.string.reset_library_filters))
                    }
                }
            }
        }
    }
    if (cardAction == null) {
        ExerciseGrid(cards, onOpen, header)
    } else {
        LazyColumn {
            item(key = "header") { header() }
            items(cards, key = { it.id }) { exercise ->
                Row(Modifier.fillMaxWidth().clickable { onOpen(exercise.id) }.padding(vertical = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(WorkoutSpacing.optionGap)) {
                    Surface(Modifier.size(48.dp), shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        ExerciseThumbnail(exercise.id, exercise.media)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.exercise_card_metadata, exercise.category, exercise.equipment),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    cardAction(exercise.id, exercise.name)
                }
                HorizontalDivider()
            }
        }
    }
}

private data class ExerciseTile(val id: String, val name: String, val category: String, val equipment: String, val media: String?)

@Composable
private fun ExerciseGrid(cards: List<ExerciseTile>, onOpen: (String) -> Unit, header: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 12.dp
        val columns = ((maxWidth + gap) / (156.dp + gap)).toInt().coerceAtLeast(1)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(gap)) {
            item(key = "header") { header() }
            items(cards.chunked(columns), key = { it.first().id }) { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (card in row) {
                        OutlinedCard(onClick = { onOpen(card.id) }, modifier = Modifier.weight(1f).fillMaxHeight(),
                            shape = RoundedCornerShape(22.dp), colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                                Box(Modifier.fillMaxWidth().height(112.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    ExerciseThumbnail(card.id, card.media)
                                }
                            }
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                                Text(card.name, style = MaterialTheme.typography.titleMedium)
                                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                                    Text(stringResource(R.string.exercise_card_metadata, card.category, card.equipment),
                                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ExerciseThumbnail(exerciseId: String, media: String?) {
    val context = LocalContext.current
    val picture = catalog.find { it.id == exerciseId }?.picture
    val bitmap by produceState<android.graphics.Bitmap?>(null, context, picture, media) {
        value = null
        value = if (picture != null) withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(context.resources, picture, BitmapFactory.Options().apply { inSampleSize = 2 })
        } else media?.let { dev.saviola.personalworkout.data.ExerciseImages(context).read(it) }
    }
    val image = bitmap
    if (image == null) ExercisePlaceholder()
    else Image(image.asImageBitmap(), null, Modifier.fillMaxSize())
}

@Composable
internal fun FilterMenu(all: Int, options: List<Int>, selection: Int, includeAll: Boolean = true, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, shape = MaterialTheme.shapes.extraLarge,
            colors = ButtonDefaults.outlinedButtonColors(containerColor = if (selection == 0)
                MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.secondaryContainer)) {
            Text(stringResource(if (selection == 0) all else selection))
        }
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
    val label = (exerciseCategories + exerciseEquipment).find { resources.getResourceEntryName(it) == key }
    return label?.let { stringResource(it) } ?: key
}

@Composable
internal fun ExercisePicture(key: String?, exerciseId: String? = null) {
    val bundled = catalog.find { it.id == exerciseId }
    if (bundled != null) {
        Image(painterResource(bundled.picture), contentDescription = null, modifier = Modifier.fillMaxWidth().height(180.dp))
        return
    }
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
