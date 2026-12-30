package com.findme.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import com.findme.app.R
import com.findme.app.data.BookmarkMergeOutcome
import com.findme.app.data.BookmarkStore
import androidx.compose.ui.unit.dp
import com.findme.app.data.CoordinateFormat
import com.findme.app.data.PlaceInfo
import com.findme.app.data.formatCoordinate
import java.util.Locale

private val MIN_TOUCH_TARGET = 48.dp

@Composable
fun PlaceCard(placeInfo: PlaceInfo, onBookmarkSaved: () -> Unit = {}) {
    val context = LocalContext.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val scope = rememberCoroutineScope()
    val decimalCoordinates = formatCoordinate(
        placeInfo.coordinates.latitude,
        placeInfo.coordinates.longitude,
        CoordinateFormat.DECIMAL
    )
    val dmsCoordinates = formatCoordinate(
        placeInfo.coordinates.latitude,
        placeInfo.coordinates.longitude,
        CoordinateFormat.DMS
    )
    val sourceSummary = stringResource(R.string.source_summary)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.LocationOn,
                    contentDescription = "Place information",
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.place_info),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        // Bookmark this place
                        // Save asynchronously
                        scope.launch {
                            val outcome = BookmarkStore.saveBookmark(
                                placeInfo.coordinates.latitude,
                                placeInfo.coordinates.longitude,
                                placeInfo.displayName,
                                null
                            )
                            val message = when (outcome) {
                                BookmarkMergeOutcome.ADDED -> context.getString(R.string.bookmarked_short)
                                BookmarkMergeOutcome.REPLACED_EXISTING -> context.getString(R.string.already_bookmarked_short)
                            }
                            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                            onBookmarkSaved()
                        }
                    },
                    modifier = Modifier.size(MIN_TOUCH_TARGET)
                ) {
                    Icon(
                        Icons.Filled.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_place),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        val shareText = buildString {
                            appendLine(placeInfo.displayName)
                            appendLine(placeInfo.address)
                            appendLine("Decimal: $decimalCoordinates")
                            appendLine("DMS: $dmsCoordinates")
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_place)))
                    },
                    modifier = Modifier.size(MIN_TOUCH_TARGET)
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = stringResource(R.string.share_place),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = {
                        val gmmIntentUri = Uri.parse("geo:${placeInfo.coordinates.latitude},${placeInfo.coordinates.longitude}?q=${placeInfo.coordinates.latitude},${placeInfo.coordinates.longitude}(${placeInfo.displayName})")
                        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri).apply {
                            setPackage("com.google.android.apps.maps")
                        }
                        val canLaunchMap = mapIntent.resolveActivity(context.packageManager) != null
                        if (canLaunchMap) {
                            try {
                                context.startActivity(mapIntent)
                            } catch (e: Exception) {
                                openInBrowser(context, placeInfo.coordinates.latitude, placeInfo.coordinates.longitude)
                            }
                        } else {
                            openInBrowser(context, placeInfo.coordinates.latitude, placeInfo.coordinates.longitude)
                        }
                    },
                    modifier = Modifier.size(MIN_TOUCH_TARGET)
                ) {
                    Icon(
                        Icons.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.open_in_external_maps),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRowWithCopy(
                    label = stringResource(R.string.source_label),
                    value = sourceSummary,
                    onCopy = {
                        val clip = ClipData.newPlainText("Source", sourceSummary)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_source), Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = stringResource(R.string.description),
                    value = placeInfo.displayName,
                    onCopy = {
                        val clip = ClipData.newPlainText("Description", placeInfo.displayName)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_description), Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = stringResource(R.string.address),
                    value = placeInfo.address,
                    onCopy = {
                        val clip = ClipData.newPlainText("Address", placeInfo.address)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_address), Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = stringResource(R.string.decimal_coordinates),
                    value = decimalCoordinates,
                    onCopy = {
                        val clip = ClipData.newPlainText("Decimal coordinates", decimalCoordinates)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_decimal_coordinates), Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = stringResource(R.string.dms_coordinates),
                    value = dmsCoordinates,
                    onCopy = {
                        val clip = ClipData.newPlainText("DMS coordinates", dmsCoordinates)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, context.getString(R.string.copied_dms_coordinates), Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

private fun openInBrowser(context: Context, lat: Double, lon: Double) {
    val uri = Uri.parse("https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon")
    val browserIntent = Intent(Intent.ACTION_VIEW, uri)
    context.startActivity(browserIntent)
}

@Composable
fun InfoRowWithCopy(label: String, value: String, onCopy: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                value,
                style = MaterialTheme.typography.bodySmall
            )
        }
        IconButton(
            onClick = onCopy,
            modifier = Modifier.size(MIN_TOUCH_TARGET)
        ) {
            Icon(
                Icons.Filled.ContentCopy,
                contentDescription = stringResource(R.string.copy_label, label),
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
