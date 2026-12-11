package com.findme.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.findme.app.data.BookmarkedPlace
import com.findme.app.data.BookmarkStore
import androidx.compose.ui.unit.dp
import com.findme.app.data.CoordinateFormat
import com.findme.app.data.PlaceInfo
import com.findme.app.data.formatCoordinate
import java.util.Locale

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
    val sourceSummary = "OpenStreetMap / Nominatim"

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
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Place Information",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        // Bookmark this place
                        val bookmark = BookmarkedPlace(
                            latitude = placeInfo.coordinates.latitude,
                            longitude = placeInfo.coordinates.longitude,
                            name = placeInfo.displayName,
                            category = null
                        )
                        // Save asynchronously
                        scope.launch {
                            BookmarkStore.saveBookmark(bookmark.latitude, bookmark.longitude, bookmark.name, bookmark.category)
                            // Optionally show a toast
                            Toast.makeText(context, "Bookmarked", Toast.LENGTH_SHORT).show()
                            onBookmarkSaved()
                        }
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.BookmarkBorder,
                        contentDescription = "Bookmark place",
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
                        context.startActivity(Intent.createChooser(intent, "Share place"))
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = "Share place",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InfoRowWithCopy(
                    label = "Source",
                    value = sourceSummary,
                    onCopy = {
                        val clip = ClipData.newPlainText("Source", sourceSummary)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied source", Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = "Description",
                    value = placeInfo.displayName,
                    onCopy = {
                        val clip = ClipData.newPlainText("Description", placeInfo.displayName)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied description", Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = "Address",
                    value = placeInfo.address,
                    onCopy = {
                        val clip = ClipData.newPlainText("Address", placeInfo.address)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied address", Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = "Decimal coordinates",
                    value = decimalCoordinates,
                    onCopy = {
                        val clip = ClipData.newPlainText("Decimal coordinates", decimalCoordinates)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied decimal coordinates", Toast.LENGTH_SHORT).show()
                    }
                )
                InfoRowWithCopy(
                    label = "DMS coordinates",
                    value = dmsCoordinates,
                    onCopy = {
                        val clip = ClipData.newPlainText("DMS coordinates", dmsCoordinates)
                        clipboardManager.setPrimaryClip(clip)
                        Toast.makeText(context, "Copied DMS coordinates", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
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
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                Icons.Filled.ContentCopy,
                contentDescription = "Copy $label",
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
