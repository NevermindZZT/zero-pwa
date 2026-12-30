package com.letter.zeropwa.ui.main

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.letter.zeropwa.R
import com.letter.zeropwa.data.PwaSortOrder
import com.letter.zeropwa.ui.components.ExpressiveIconBadge
import com.letter.zeropwa.ui.components.ExpressiveSheetHeader

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortOrderBottomSheet(
    currentOrder: PwaSortOrder,
    onSelectOrder: (PwaSortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExpressiveSheetHeader(
                title = stringResource(R.string.sort_order_title),
                subtitle = stringResource(R.string.sort_order_desc),
                icon = Icons.AutoMirrored.Filled.Sort,
                onDismiss = onDismiss
            )

            PwaSortOrder.entries.forEach { order ->
                val selected = currentOrder == order
                val title = when (order) {
                    PwaSortOrder.MANUAL -> stringResource(R.string.sort_manual)
                    PwaSortOrder.LAST_OPENED -> stringResource(R.string.sort_last_opened)
                    PwaSortOrder.NAME -> stringResource(R.string.sort_name)
                    PwaSortOrder.CREATED_AT -> stringResource(R.string.sort_created_at)
                }
                val subtitle = when (order) {
                    PwaSortOrder.MANUAL -> stringResource(R.string.sort_manual_desc)
                    PwaSortOrder.LAST_OPENED -> stringResource(R.string.sort_last_opened_desc)
                    PwaSortOrder.NAME -> stringResource(R.string.sort_name_desc)
                    PwaSortOrder.CREATED_AT -> stringResource(R.string.sort_created_at_desc)
                }
                Surface(
                    onClick = {
                        onSelectOrder(order)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveIconBadge(
                            icon = sortOrderIcon(order),
                            size = 42.dp,
                            iconSize = 20.dp,
                            shape = RoundedCornerShape(14.dp),
                            containerColor = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        RadioButton(
                            selected = selected,
                            onClick = null
                        )
                    }
                }
            }
        }
    }
}

private fun sortOrderIcon(order: PwaSortOrder): ImageVector = when (order) {
    PwaSortOrder.MANUAL -> Icons.AutoMirrored.Filled.Sort
    PwaSortOrder.LAST_OPENED -> Icons.Default.History
    PwaSortOrder.NAME -> Icons.Default.SortByAlpha
    PwaSortOrder.CREATED_AT -> Icons.Default.Schedule
}
