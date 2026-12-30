// Asks where the time that was saved went, lets the graphs and activities be changed, and
// asks before a progress file is put back.
// Input  is how much time there is to share and the activities there are.
// Output is what was chosen. Nothing here saves anything.
//
// Usage: called from BudgetScreen.kt
package com.animeshdali.appbudget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.animeshdali.appbudget.R
import com.animeshdali.appbudget.usage.Activities
import com.animeshdali.appbudget.usage.Activity
import com.animeshdali.appbudget.usage.ActivityLog
import com.animeshdali.appbudget.usage.GraphChoice
import com.animeshdali.appbudget.usage.Progress
import com.animeshdali.appbudget.usage.SavedHistory
import java.util.concurrent.TimeUnit

// Function that asks where the time went.
// Variables:
// leftMillis is how much there is to share. It is taken as it was when the question opened,
//   because time goes on being saved while it is being answered.
// log is the activities there are.
// onAdd adds one by name, and says whether it did.
// onSubmit is given how much each activity got, in milliseconds.
// onClose shuts the question and changes nothing.
// first is what is already given when it opens, in minutes, which is nothing except in a
//   picture of it.
@Composable
internal fun SharePanel(
    leftMillis: Long,
    log: ActivityLog,
    onAdd: (String) -> Boolean,
    onSubmit: (Map<Int, Long>) -> Unit,
    onClose: () -> Unit,
    first: Map<Int, Long> = emptyMap(),
) {
    val whole = remember { TimeUnit.MILLISECONDS.toMinutes(leftMillis) }
    val given = remember { mutableStateMapOf<Int, Long>().apply { putAll(first) } }
    val left = whole - given.values.sum()

    Panel(
        title = stringResource(R.string.share_title),
        onClose = onClose,
        foot = {
            InkButton(
                onClick = {
                    onSubmit(given.filterValues { it > 0L }.mapValues { TimeUnit.MINUTES.toMillis(it.value) })
                },
                modifier = Modifier.fillMaxWidth(),
                paint = InkPaint.Orange,
                press = InkPress.FIRM,
                enabled = left < whole,
            ) { Text(stringResource(R.string.share_submit), style = MaterialTheme.typography.headlineMedium) }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // ---- How much there is, with the arc filling as it is given away ---------------
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                BudgetArc(
                    fractionUsed = if (whole > 0L) (whole - left).toFloat() / whole else 0f,
                    track = groove(),
                    used = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(duration(TimeUnit.MINUTES.toMillis(left)), style = MaterialTheme.typography.displaySmall)
                    Text(
                        stringResource(R.string.share_left),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ---- The activities ------------------------------------------------------------
            for (activity in log.shown) {
                val now = given[activity.id] ?: 0L
                ShareSlider(
                    activity = activity,
                    minutes = now,
                    whole = whole,
                    onChange = { given[activity.id] = Activities.minutes(it, left + now) },
                )
            }
            AddActivity(log, onAdd)
        }
    }
}

// Function that draws one activity and how much it is given.
// Variables:
// minutes is what it is given, and onChange is told where its slider was dragged to.
// whole is all there is to share, in minutes. Every slider runs that far, so that two given the
//   same look the same.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSlider(activity: Activity, minutes: Long, whole: Long, onChange: (Float) -> Unit) {
    val paint = activityPaint(activity.id)
    val amount = duration(TimeUnit.MINUTES.toMillis(minutes))
    val most = maxOf(1f, whole.toFloat())
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Dot(paint)
            Text(activity.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(amount, style = MaterialTheme.typography.bodyLarge)
        }
        Slider(
            value = minutes.toFloat(),
            onValueChange = onChange,
            valueRange = 0f..most,
            modifier = Modifier.semantics {
                contentDescription = activity.name
                stateDescription = amount
            },
            thumb = { BudgetThumb(paint) },
            track = { BudgetTrack(fraction = (minutes / most).coerceIn(0f, 1f), filled = paint) },
        )
    }
}

// Function that lets another activity be typed in.
@Composable
private fun AddActivity(log: ActivityLog, onAdd: (String) -> Boolean) {
    if (log.activities.size >= Activities.MOST && log.activities.all { it.shown }) {
        Note(stringResource(R.string.activity_full))
        return
    }
    var typed by remember { mutableStateOf("") }
    var refused by remember { mutableStateOf(false) }
    val add = {
        if (typed.isNotBlank()) {
            refused = !onAdd(typed)
            if (!refused) typed = ""
        }
    }
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it.take(Activities.LONGEST_NAME)
            refused = false
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.activity_add)) },
        isError = refused,
        supportingText = if (refused) {
            { Text(stringResource(R.string.activity_refused)) }
        } else {
            null
        },
        trailingIcon = {
            IconButton(onClick = add, enabled = typed.isNotBlank()) {
                Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.activity_add_said))
            }
        },
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { add() }),
        shape = MaterialTheme.shapes.small,
    )
}

// Function that lets the graphs be put in order or left out, and the activities changed.
// Variables:
// graphs is which are shown and in what order, and onGraphs changes that.
// log is the activities, onAdd adds one by name, and onRemove takes one away.
// onDone closes it.
@Composable
internal fun CustomisePanel(
    graphs: List<GraphChoice>,
    onGraphs: (List<GraphChoice>) -> Unit,
    log: ActivityLog,
    onAdd: (String) -> Boolean,
    onRemove: (Int) -> Unit,
    onDone: () -> Unit,
) {
    Panel(
        title = stringResource(R.string.customise_title),
        foot = {
            InkButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // ---- The graphs ----------------------------------------------------------------
            Heading(R.string.customise_graphs)
            graphs.forEachIndexed { n, choice ->
                GraphRow(
                    choice = choice,
                    mayRise = n > 0,
                    onShow = { on ->
                        onGraphs(graphs.map { if (it.graph == choice.graph) it.copy(shown = on) else it })
                    },
                    onUp = { onGraphs(SavedHistory.moveUp(graphs, choice.graph)) },
                )
            }
            Spacer(Modifier.height(20.dp))

            // ---- The activities ------------------------------------------------------------
            Heading(R.string.customise_activities)
            for (activity in log.shown) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Dot(activityPaint(activity.id))
                    Text(activity.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { onRemove(activity.id) }) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = stringResource(R.string.activity_remove, activity.name),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            AddActivity(log, onAdd)
        }
    }
}

// Function that draws one graph's name, its switch, and the arrow that moves it up.
@Composable
private fun GraphRow(choice: GraphChoice, mayRise: Boolean, onShow: (Boolean) -> Unit, onUp: () -> Unit) {
    val name = stringResource(titleOf(choice.graph))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onUp, enabled = mayRise) {
            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = stringResource(R.string.graph_move_up, name))
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .toggleable(value = choice.shown, role = Role.Switch, onValueChange = onShow),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Switch(checked = choice.shown, onCheckedChange = null)
        }
    }
}

// Function that asks before putting a file's progress in place of what is here.
// Variables:
// inFile is what the file holds.
// hereMillis is the time saved here, or null when it is not known, and hereDays the days in it.
// onRestore goes ahead, and onDismiss does not.
@Composable
internal fun RestorePanel(
    inFile: Progress,
    hereMillis: Long?,
    hereDays: Int,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    Panel(title = stringResource(R.string.restore_title)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Heading(R.string.restore_file)
            Figure(stringResource(R.string.saved_total), signed(inFile.soFar.savedMillis))
            Figure(stringResource(R.string.saved_days), inFile.soFar.days.toString())
            Figure(stringResource(R.string.restore_shared), duration(inFile.log.shares.sumOf { it.millis }))
            Spacer(Modifier.height(4.dp))
            Heading(R.string.restore_here)
            Figure(stringResource(R.string.saved_total), signed(hereMillis ?: 0L))
            Figure(stringResource(R.string.saved_days), hereDays.toString())
        }
        Spacer(Modifier.height(16.dp))
        Note(stringResource(R.string.restore_warning))
        Spacer(Modifier.height(16.dp))
        InkButton(onClick = onRestore, modifier = Modifier.fillMaxWidth(), paint = InkPaint.Orange) {
            Text(stringResource(R.string.restore_action), style = MaterialTheme.typography.titleMedium)
        }
        TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.action_cancel))
        }
    }
}

// Function that says a file was not one of the app's.
@Composable
internal fun WrongFilePanel(onDone: () -> Unit) {
    Panel(title = stringResource(R.string.restore_bad_title)) {
        Note(stringResource(R.string.restore_bad))
        Spacer(Modifier.height(20.dp))
        InkButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Heading(text: Int) = Text(
    stringResource(text),
    style = MaterialTheme.typography.titleMedium,
    modifier = Modifier.semantics { heading() },
)

@Composable
private fun Note(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth(),
)
