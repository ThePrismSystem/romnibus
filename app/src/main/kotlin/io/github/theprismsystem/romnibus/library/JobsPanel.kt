@file:DeviceOnly

package io.github.theprismsystem.romnibus.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.core.jobs.JobState
import io.github.theprismsystem.romnibus.core.view.JobLine
import io.github.theprismsystem.romnibus.shell.JobAction
import io.github.theprismsystem.romnibus.shell.actionFor
import io.github.theprismsystem.romnibus.shell.jobName
import io.github.theprismsystem.romnibus.ui.FailedMark
import io.github.theprismsystem.romnibus.ui.InkButton
import io.github.theprismsystem.romnibus.ui.OutlineButton
import io.github.theprismsystem.romnibus.ui.ProgressStrip
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable

/** Every job not done, then the last few done: each with its state, its progress and what can be done with it. */
@Composable
fun JobsPanel(
    lines: List<JobLine>,
    onAct: (JobId, JobAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.xl, end = Spacing.xl, top = Spacing.lg, bottom = Spacing.lg),
    ) {
        if (lines.isEmpty()) {
            Text(stringResource(R.string.jobs_none), style = TimetableType.body, color = timetable.inkSecondary)
        }
        lines.forEach { JobRow(it, onAct) }
    }
}

@Composable
private fun JobRow(
    job: JobLine,
    onAct: (JobId, JobAction) -> Unit,
) {
    val colors = timetable
    val name = jobName(job.kind)?.let { stringResource(it) } ?: job.kind
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag("job-${job.id}")
            .padding(vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (job.state == JobState.DONE || job.total == 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = TimetableType.keeper, color = colors.ink, modifier = Modifier.weight(1f))
                Text(stringResource(job.state.label), style = TimetableType.secondary, color = colors.inkSecondary)
            }
        } else {
            ProgressStrip(name, job.done, job.total, figures = R.string.progress_steps)
        }
        when {
            job.state == JobState.FAILED ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FailedMark()
                    Text(
                        job.error ?: stringResource(R.string.job_failed),
                        style = TimetableType.body,
                        color = colors.ink,
                    )
                }
            job.state != JobState.DONE && job.total > 0 ->
                Text(stringResource(job.state.label), style = TimetableType.secondary, color = colors.inkSecondary)
        }
        actionFor(job.state)?.let { action -> ActionButton(job.id, action, onAct) }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
}

// Retry is the way forward for a failed job, so it's filled; Pause and Resume are outlined.
@Composable
private fun ActionButton(
    id: JobId,
    action: JobAction,
    onAct: (JobId, JobAction) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val modifier = Modifier.onFocusChanged { focused = it.isFocused }.testTag("${action.name.lowercase()}-$id")
    when (action) {
        JobAction.RETRY -> InkButton(stringResource(R.string.job_retry), focused, { onAct(id, action) }, modifier)
        JobAction.PAUSE -> OutlineButton(stringResource(R.string.job_pause), focused, { onAct(id, action) }, modifier)
        JobAction.RESUME -> OutlineButton(stringResource(R.string.job_resume), focused, { onAct(id, action) }, modifier)
    }
}
