@file:DeviceOnly

package io.github.theprismsystem.romnibus.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.theprismsystem.romnibus.DeviceOnly
import io.github.theprismsystem.romnibus.R
import io.github.theprismsystem.romnibus.core.jobs.JobId
import io.github.theprismsystem.romnibus.ui.InkButton
import io.github.theprismsystem.romnibus.ui.Spacing
import io.github.theprismsystem.romnibus.ui.TimetableType
import io.github.theprismsystem.romnibus.ui.timetable
import java.text.NumberFormat

private val ROW = 48.dp
private val HEAD_RULE = 2.dp
private val MEASURE = 620.dp

/**
 * The prompt shown when the app opens with jobs a closed app left unfinished, before the job service starts. Each
 * job continues unless the user marks it to stay paused; Continue starts the rest.
 */
@Composable
fun ResumePrompt(
    prompt: Overlay.Resume,
    onToggle: (JobId) -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = timetable
    val numbers = NumberFormat.getIntegerInstance()
    Column(
        modifier
            .background(colors.ground)
            .testTag("resume-prompt")
            .padding(Spacing.xl)
            .widthIn(max = MEASURE),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(stringResource(R.string.resume_title), style = TimetableType.screenTitle, color = colors.ink)
        Text(stringResource(R.string.resume_body), style = TimetableType.body, color = colors.ink)
        Column {
            Box(Modifier.fillMaxWidth().height(HEAD_RULE).background(colors.ink))
            prompt.jobs.forEachIndexed { index, job ->
                val here = index == prompt.focus
                val paused = job.id in prompt.paused
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = ROW)
                        .background(if (here) colors.highlighter else colors.ground)
                        .clickable(role = Role.Checkbox) { onToggle(job.id) }
                        .padding(horizontal = Spacing.cell),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                ) {
                    Text(
                        jobName(job.kind)?.let { stringResource(it) } ?: job.kind,
                        style = TimetableType.keeper,
                        color = colors.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.progress_steps, numbers.format(job.done), numbers.format(job.total)),
                        style = TimetableType.secondary,
                        color = colors.ink,
                    )
                    Text(
                        stringResource(if (paused) R.string.resume_stays_paused else R.string.resume_continues),
                        style = if (paused) TimetableType.keeper else TimetableType.secondary,
                        color = colors.ink,
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rule))
            }
        }
        InkButton(stringResource(R.string.resume_continue), focused = false, onClick = onContinue)
    }
}
