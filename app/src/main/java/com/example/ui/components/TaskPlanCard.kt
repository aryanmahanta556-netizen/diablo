package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.TaskPlan
import com.example.domain.TaskStepStatus
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.rememberReducedMotion

/**
 * Collapsible, hairline task-plan card showing real step-by-step execution progress
 * from DIABLO's multi-step agent loop (safe steps run automatically, approval steps pause).
 */
@Composable
fun TaskPlanCard(
    plan: TaskPlan,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    var expanded by remember(plan.createdAt) { mutableStateOf(true) }

    val doneCount = plan.steps.count { it.status == TaskStepStatus.DONE }
    val totalCount = plan.steps.size
    val awaitingCount = plan.steps.count { it.status == TaskStepStatus.AWAITING_APPROVAL }
    val failedOrDeniedCount = plan.steps.count {
        it.status == TaskStepStatus.FAILED || it.status == TaskStepStatus.DENIED
    }

    val summaryText = when {
        plan.wasStopped -> "Stopped · $doneCount of $totalCount done"
        awaitingCount > 0 -> "Paused for approval · $doneCount of $totalCount done"
        !plan.isComplete -> "Working · $doneCount of $totalCount done"
        failedOrDeniedCount > 0 -> "Finished · $doneCount done, $failedOrDeniedCount skipped or blocked"
        else -> "Completed · $doneCount of $totalCount done"
    }

    val accentColor = when {
        plan.wasStopped || failedOrDeniedCount > 0 && plan.isComplete -> cs.error
        awaitingCount > 0 -> StatusAmber
        plan.isComplete -> StatusEmerald
        else -> cs.primary
    }

    Surface(
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_plan_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = !expanded }
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .testTag("task_plan_toggle")
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plan.goal.ifBlank { "Task plan" },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "Collapse plan" else "Expand plan",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                if (plan.isComplete) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("task_plan_dismiss")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss task plan",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(180)) + expandVertically(tween(200)),
                exit = if (reducedMotion) fadeOut(tween(0)) else fadeOut(tween(140)) + shrinkVertically(tween(160))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    plan.steps.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            when (step.status) {
                                TaskStepStatus.DONE -> Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Done",
                                    tint = StatusEmerald,
                                    modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                )
                                TaskStepStatus.RUNNING -> CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = cs.primary,
                                    modifier = Modifier.padding(top = 2.dp).size(15.dp)
                                )
                                TaskStepStatus.AWAITING_APPROVAL -> Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "Awaiting approval",
                                    tint = StatusAmber,
                                    modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                )
                                TaskStepStatus.DENIED, TaskStepStatus.FAILED -> Icon(
                                    imageVector = Icons.Filled.Cancel,
                                    contentDescription = step.status.label,
                                    tint = cs.error,
                                    modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                )
                                TaskStepStatus.SKIPPED -> Icon(
                                    imageVector = Icons.Filled.RemoveCircleOutline,
                                    contentDescription = "Skipped",
                                    tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                )
                                TaskStepStatus.PENDING -> Icon(
                                    imageVector = Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = "Pending",
                                    tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.padding(top = 2.dp).size(16.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (step.status == TaskStepStatus.SKIPPED) {
                                        cs.onSurfaceVariant.copy(alpha = 0.7f)
                                    } else {
                                        cs.onSurface
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (step.note.isNotBlank()) {
                                    Spacer(Modifier.height(1.dp))
                                    Text(
                                        text = step.note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (step.status) {
                                            TaskStepStatus.DENIED, TaskStepStatus.FAILED -> cs.error
                                            TaskStepStatus.AWAITING_APPROVAL -> StatusAmber
                                            else -> cs.onSurfaceVariant
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
