package dev.saviola.personalworkout.exercises

import android.database.sqlite.SQLiteException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.domain.ExerciseDefinition

@Composable
internal fun ExerciseLibrary(load: suspend () -> List<ExerciseDefinition>) {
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
    val detail = catalog.find { it.id == selected }
    BackHandler(enabled = detail != null) { selected = null }
    if (detail != null) {
        val record = exercises.first { it.id == detail.id }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            TextButton(onClick = { selected = null }) { Text(stringResource(R.string.back_library)) }
            val name = stringResource(detail.name)
            val cue = stringResource(detail.cue)
            Text(name, style = MaterialTheme.typography.titleLarge)
            ExercisePlaceholder()
            Text(cue)
            Text(stringResource(detail.category))
            Text(stringResource(detail.equipment))
            if (record.supportsTime) Text(stringResource(R.string.timed))
            if (record.supportsReps) Text(stringResource(R.string.reps))
        }
        return
    }
    OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.search_exercises)) },
        singleLine = true, modifier = Modifier.fillMaxWidth())
    Row {
        FilterMenu(R.string.all_equipment, catalog.map { it.equipment }.distinct(), equipment) { equipment = it }
        FilterMenu(R.string.all_categories, catalog.map { it.category }.distinct(), category) { category = it }
    }
    val resources = LocalContext.current.resources
    val available = exercises.map { it.id }.toSet()
    val matches = catalog.filter { it.id in available && (equipment == 0 || it.equipment == equipment) &&
        (category == 0 || it.category == category) && resources.getString(it.name).contains(query.trim(), ignoreCase = true) }
    if (matches.isEmpty()) Text(stringResource(R.string.no_matches))
    LazyColumn {
        items(matches, key = { it.id }) { item ->
            TextButton(onClick = { selected = item.id }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(item.name)) }
        }
    }
}

@Composable
private fun FilterMenu(all: Int, options: List<Int>, selection: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) { Text(stringResource(if (selection == 0) all else selection)) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            for (option in listOf(0) + options) {
                DropdownMenuItem(text = { Text(stringResource(if (option == 0) all else option)) },
                    onClick = { onSelect(option); expanded = false })
            }
        }
    }
}

@Composable
internal fun ExercisePlaceholder() {
    Image(painterResource(R.drawable.exercise_placeholder), contentDescription = null,
        modifier = Modifier.fillMaxWidth().height(64.dp),
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary))
}
