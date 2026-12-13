package com.frootsnoops.brickognize.ui.components

import android.content.Intent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frootsnoops.brickognize.R
import com.frootsnoops.brickognize.domain.model.BrickItem

@Composable
fun PartCard(part: BrickItem, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.part_delete_title)) },
            text = { Text(stringResource(R.string.part_delete_message, part.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete()
                        showDeleteConfirm = false
                    }
                ) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = {
                        showDeleteConfirm = true
                    }
                )
            }
    ) {
        val context = LocalContext.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.size(60.dp)
            ) {
                val sizePx = with(androidx.compose.ui.platform.LocalDensity.current) { 60.dp.roundToPx() }
                BrickPartImage(
                    part = part,
                    modifier = Modifier.fillMaxSize(),
                    sizePx = sizePx
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = part.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = stringResource(R.string.part_id, part.id),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                part.category?.let { category ->
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                if (part.binLocations.isNotEmpty()) {
                    Text(
                        text = part.binLocations.joinToString(", ") { it.label },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // BrickLink icon button to view part on BrickLink
            IconButton(
                onClick = {
                    val url = "https://www.bricklink.com/v2/catalog/catalogitem.page?P=${part.id}#T=C"
                    val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))
                    context.startActivity(intent)
                },
                modifier = Modifier.size(32.dp * 1.1f)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.bricklink_icon),
                    contentDescription = stringResource(R.string.view_on_bricklink),
                    tint = Color.Unspecified
                )
            }
        }
    }
}
