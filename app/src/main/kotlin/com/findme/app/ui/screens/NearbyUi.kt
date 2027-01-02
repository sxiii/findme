@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.findme.app.ui.screens

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Atm
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.findme.app.R
import com.findme.app.data.BookmarkedPlace
import com.findme.app.data.DistanceUnit
import com.findme.app.data.NearbyPoi
import com.findme.app.data.bearingDegrees
import com.findme.app.data.bookmarkDistanceAndBearing
import com.findme.app.data.compassDirection
import com.findme.app.data.formatDistance
import com.findme.app.data.formatPoiRating
import com.findme.app.data.poiDetailRows
import java.util.Locale

/** Minimum Material touch target for all icon buttons. */
internal val MIN_TOUCH_TARGET = 48.dp

/**
 * Nearby-radius presets offered by the radius chips, ascending. The empty
 * state's "try a wider radius" action steps to the next entry in this list
 * (falling back to a category reset once the maximum is reached).
 */
internal val NEARBY_RADIUS_PRESETS = listOf(250, 500, 1000, 2000, 4000, 10000)

/** Returns a category icon for common OSM POI amenity/shop/tourism values. */
internal fun poiIconFor(category: String): ImageVector = when (category.lowercase()) {
    "restaurant", "fast_food", "cafe", "bar", "pub" -> Icons.Filled.Restaurant
    "hospital", "clinic", "doctors", "pharmacy" -> Icons.Filled.LocalHospital
    "parking" -> Icons.Filled.LocalParking
    "fuel", "gas" -> Icons.Filled.LocalGasStation
    "atm", "bank" -> Icons.Filled.Atm
    "school", "university", "college" -> Icons.Filled.School
    "shop", "supermarket", "convenience" -> Icons.Filled.ShoppingBag
    else -> Icons.Filled.Place
}

@Composable
internal fun PoiRow(
    poi: NearbyPoi,
    context: Context,
    distanceUnit: DistanceUnit,
    originLatitude: Double,
    originLongitude: Double,
    onPoiClick: () -> Unit,
    onDetailsClick: () -> Unit,
    onOpenInMaps: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit,
    onBookmarkPoi: () -> Unit,
    onOpenOsmSource: (() -> Unit)? = null,
    /** Opens the POI's website; present only when the POI carries a website tag. */
    onOpenWebsite: (() -> Unit)? = null
) {
    val rowA11y = stringResource(R.string.open_details_for, poi.name)
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .clickable(onClickLabel = rowA11y, onClick = onDetailsClick)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = poiIconFor(poi.category),
                    contentDescription = stringResource(R.string.category_label, poi.category),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = poi.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.weight(1f))
                formatPoiRating(poi)?.let { ratingLabel -> Text(
                    text = ratingLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                ) }
                poi.openingHours?.let {
                    Text(
                        text = "• $it",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Text(
                text =
                    "${poi.category} • ${formatDistance(poi.distanceMeters, distanceUnit, Locale.US)} • ${compassDirection(bearingDegrees(originLatitude, originLongitude, poi.latitude, poi.longitude))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
            // Extended POI details pulled from OSM tags (phone, wheelchair, cuisine).
            // The website is shown as a tappable button below, not plain text.
            val extraDetails = buildString {
                poi.phone?.let { append("Phone: $it • ") }
                poi.wheelchair?.let { append("Wheelchair: $it • ") }
                poi.cuisine?.let { append("Cuisine: $it") }
            }.trimEnd(' ', '•')
            if (extraDetails.isNotEmpty()) {
                Text(
                    text = extraDetails,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Clickable source/website links (only when the POI carries them).
            if (onOpenOsmSource != null || onOpenWebsite != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    onOpenOsmSource?.let {
                        TextButton(
                            onClick = it,
                            contentPadding = PaddingValues(start = 4.dp, top = 0.dp, end = 8.dp, bottom = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text(
                                stringResource(R.string.osm_source),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    onOpenWebsite?.let {
                        TextButton(
                            onClick = it,
                            contentPadding = PaddingValues(start = 4.dp, top = 0.dp, end = 8.dp, bottom = 0.dp),
                            modifier = Modifier.height(24.dp)
                        ) {
                            Text(
                                stringResource(R.string.website),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
        Row(
            // NOTE: do NOT merge this row's descendants into an empty semantics node —
            // that erases each button's contentDescription from TalkBack traversal.
            // Each IconButton carries its own label (Focus on map / Open in external
            // maps / Bookmark <name> / Copy coordinates / Share <name>).
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPoiClick,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = stringResource(R.string.focus_on_map),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onOpenInMaps,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.open_in_external_maps),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onBookmarkPoi,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.BookmarkBorder,
                    contentDescription = stringResource(R.string.bookmark_desc, poi.name),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onCopyCoordinates,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.copy_coordinates),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            IconButton(
                onClick = onSharePoi,
                modifier = Modifier.size(MIN_TOUCH_TARGET)
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = stringResource(R.string.share_desc, poi.name),
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
internal fun PoiDetailBottomSheet(
    poi: NearbyPoi,
    distanceUnit: DistanceUnit,
    origin: Pair<Double, Double>?,
    onDismiss: () -> Unit,
    onFocusOnMap: () -> Unit,
    onOpenInMaps: () -> Unit,
    /** Opens turn-by-turn directions to this POI (Google Maps app, OSM fallback). */
    onDirections: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onSharePoi: () -> Unit,
    onBookmarkPoi: () -> Unit,
    onOpenWebsite: (() -> Unit)? = null,
    onOpenOsmSource: (() -> Unit)? = null
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = poiIconFor(poi.category),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = poi.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = poi.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                IconButton(onClick = onFocusOnMap, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
                    Icon(
                        imageVector = Icons.Filled.Place,
                        contentDescription = stringResource(R.string.focus_on_map_desc, poi.name),
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            origin?.let { (originLat, originLon) ->
                Text(
                    text = stringResource(
                        R.string.away_bearing,
                        formatDistance(poi.distanceMeters, distanceUnit, Locale.US),
                        compassDirection(
                            bearingDegrees(
                                originLat,
                                originLon,
                                poi.latitude,
                                poi.longitude
                            )
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            formatPoiRating(poi)?.let { ratingLabel ->
                Text(
                    text = stringResource(R.string.rating_label, ratingLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val details = poiDetailRows(poi)
            details.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(120.dp)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (onOpenWebsite != null || onOpenOsmSource != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    onOpenWebsite?.let {
                        OutlinedButton(onClick = it, modifier = Modifier.height(40.dp)) {
                            Text(stringResource(R.string.open_website))
                        }
                    }
                    onOpenOsmSource?.let {
                        OutlinedButton(onClick = it, modifier = Modifier.height(40.dp)) {
                            Text(stringResource(R.string.osm_source))
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onFocusOnMap, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.Place, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.focus_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onOpenInMaps, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.maps_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onDirections, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.directions_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onBookmarkPoi, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.BookmarkBorder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.bookmark_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onCopyCoordinates, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.copy_button), style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(onClick = onSharePoi, modifier = Modifier.height(40.dp)) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.share_button), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun DistanceUnitToggle(selected: DistanceUnit, onSelect: (DistanceUnit) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.distances_label), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(8.dp))
        Row(modifier = Modifier.width(150.dp)) {
            Button(
                onClick = { onSelect(DistanceUnit.METRIC) },
                modifier = Modifier.weight(1f),
                colors = if (selected == DistanceUnit.METRIC) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else ButtonDefaults.buttonColors()
            ) {
                Text(stringResource(R.string.metric))
            }
            Spacer(modifier = Modifier.width(4.dp))
            Button(
                onClick = { onSelect(DistanceUnit.IMPERIAL) },
                modifier = Modifier.weight(1f),
                colors = if (selected == DistanceUnit.IMPERIAL) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else ButtonDefaults.buttonColors()
            ) {
                Text(stringResource(R.string.imperial))
            }
        }
    }
}

/**
 * Visually-rich empty-state card: soft circular icon background, bold title,
 * supporting message, and an optional call-to-action button — used for Saved /
 * filter / nearby empty lists.
 */
@Composable
internal fun EmptyStateCard(
    title: String,
    message: String,
    icon: ImageVector,
    contentDescription: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Soft circular background behind the icon
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), CircleShape)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

/** A composable that shows an error card with a retry button. */
@Composable
internal fun ErrorCard(title: String, message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(
                onClick = onRetry,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text(stringResource(R.string.retry))
            }
        }
    }
}

@Composable
internal fun ProviderCard(provider: com.findme.app.data.GeoHackProviderLinks, context: Context) {
    val reliabilityColor = when (provider.reliability) {
        com.findme.app.data.GeoHackReliability.HIGH -> Color(0xFF4CAF50)  // green
        com.findme.app.data.GeoHackReliability.MEDIUM -> Color(0xFFFFC107) // amber
        com.findme.app.data.GeoHackReliability.LOW -> Color(0xFFF44336) // red
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = provider.provider,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                // Reliability chip
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(reliabilityColor)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = provider.reliability.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            if (provider.sourceName != provider.provider) {
                Text(
                    text = provider.sourceName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val allLinks = provider.map + provider.satellite + provider.other
            allLinks.forEach { link ->
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url))
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = link.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun BookmarkRow(
    bookmark: BookmarkedPlace,
    context: Context,
    distanceUnit: DistanceUnit,
    /** Current location used to show distance + compass bearing to the bookmark; null hides the line. */
    origin: Pair<Double, Double>?,
    onBookmarkClick: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onBookmarkClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (bookmark.category != null) poiIconFor(bookmark.category) else Icons.Filled.Place,
            contentDescription = stringResource(
                R.string.category_label,
                bookmark.category ?: stringResource(R.string.category_placeholder)
            ),
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        // Built in the composable context because a plain `semantics {}` block cannot call stringResource.
        val bookmarkA11y = stringResource(
            R.string.bookmark_a11y_prefix,
            bookmark.name ?: stringResource(R.string.unnamed_place)
        ) +
            (bookmark.category?.let { stringResource(R.string.category_a11y, it) } ?: "") +
            (origin?.let { (oLat, oLon) ->
                bookmarkDistanceAndBearing(oLat, oLon, bookmark)?.let { (d, b) ->
                    stringResource(
                        R.string.distance_bearing_a11y,
                        formatDistance(d, distanceUnit, Locale.US),
                        compassDirection(b)
                    )
                } ?: ""
            } ?: "")
        Column(
            modifier = Modifier.weight(1f).semantics {
                contentDescription = bookmarkA11y
            }
        ) {
            Text(
                text = bookmark.name ?: stringResource(R.string.unnamed_place),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val subtitle = buildString {
                append(String.format(Locale.US, "%.6f, %.6f", bookmark.latitude, bookmark.longitude))
                bookmark.category?.let { append(" • $it") }
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            origin?.let { (originLat, originLon) ->
                bookmarkDistanceAndBearing(originLat, originLon, bookmark)?.let { (distance, bearing) ->
                    Text(
                        text = stringResource(
                            R.string.away_bearing,
                            formatDistance(distance, distanceUnit, Locale.US),
                            compassDirection(bearing)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        IconButton(onClick = onCopyCoordinates, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy_coordinates), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onShare, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.share_bookmark), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(MIN_TOUCH_TARGET)) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete_bookmark), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
        }
    }
}
