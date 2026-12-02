package com.example.ui.components

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

const val NOMINATIM_USER_AGENT = "NammaNagaraAndroid/1.0"

data class NominatimPlace(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

@JsonClass(generateAdapter = true)
internal data class NominatimRawResult(
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "lat") val lat: String? = null,
    @Json(name = "lon") val lon: String? = null
)

private val nominatimHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
}

private val nominatimMoshi: Moshi by lazy {
    Moshi.Builder().build()
}

/**
 * Builds an unrestricted India-wide OpenStreetMap Nominatim search URL without any
 * city suffix, bounded=1, or Bengaluru viewbox restriction.
 */
fun buildNominatimSearchUrl(query: String): String {
    val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
    return "https://nominatim.openstreetmap.org/search?format=json&addressdetails=1&limit=8&countrycodes=in&q=$encoded"
}

/**
 * Parses direct "lat, lng" or "lat lng" coordinate pairs if the user types raw coordinates.
 */
fun parseDirectCoordinates(raw: String): Pair<Double, Double>? {
    val parts = raw.trim().split(",", " ").map { it.trim() }.filter { it.isNotBlank() }
    if (parts.size != 2) return null
    val lat = parts[0].toDoubleOrNull() ?: return null
    val lng = parts[1].toDoubleOrNull() ?: return null
    if (lat !in -85.0..85.0 || lng !in -180.0..180.0) return null
    return lat to lng
}

/**
 * Parses a Nominatim JSON array response into valid NominatimPlace entries.
 */
fun parseNominatimJson(jsonBody: String): List<NominatimPlace> {
    val trimmed = jsonBody.trim()
    if (trimmed.isBlank()) return emptyList()
    val listType = Types.newParameterizedType(List::class.java, NominatimRawResult::class.java)
    val adapter = nominatimMoshi.adapter<List<NominatimRawResult>>(listType)
    val rawList = runCatching { adapter.fromJson(trimmed) }.getOrNull().orEmpty()
    return rawList.mapNotNull { item ->
        val name = item.displayName?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val lat = item.lat?.toDoubleOrNull() ?: return@mapNotNull null
        val lon = item.lon?.toDoubleOrNull() ?: return@mapNotNull null
        if (lat !in -85.0..85.0 || lon !in -180.0..180.0) return@mapNotNull null
        NominatimPlace(displayName = name, latitude = lat, longitude = lon)
    }
}

/**
 * Queries OpenStreetMap Nominatim across India with a proper User-Agent header.
 * Never falls back to Bengaluru coordinates on empty results or network failures.
 */
suspend fun searchNominatimPlaces(query: String): Result<List<NominatimPlace>> =
    withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext Result.success(emptyList())
        runCatching {
            val request = Request.Builder()
                .url(buildNominatimSearchUrl(clean))
                .header("User-Agent", NOMINATIM_USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()
            nominatimHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Location search service returned HTTP ${response.code}")
                }
                val body = response.body?.string().orEmpty()
                parseNominatimJson(body)
            }
        }
    }

/**
 * Fallback lookup using Android's built-in Geocoder when Nominatim returns 0 results
 * (for example, small local Bengaluru/Karnataka neighborhoods or wards).
 */
suspend fun searchAndroidGeocoderFallback(
    context: Context,
    query: String,
    maxResults: Int = 5
): List<NominatimPlace> = withContext(Dispatchers.IO) {
    val clean = query.trim()
    if (clean.isBlank() || !Geocoder.isPresent()) return@withContext emptyList()
    val geocoder = Geocoder(context, Locale("en", "IN"))
    val addresses: List<Address> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                geocoder.getFromLocationName(
                    clean,
                    maxResults,
                    object : Geocoder.GeocodeListener {
                        override fun onGeocode(results: MutableList<Address>) {
                            if (cont.isActive) cont.resume(results)
                        }

                        override fun onError(errorMessage: String?) {
                            if (cont.isActive) cont.resume(emptyList())
                        }
                    }
                )
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocationName(clean, maxResults).orEmpty()
        }
    }.getOrDefault(emptyList())

    addresses.mapNotNull { addr ->
        if (!addr.hasLatitude() || !addr.hasLongitude()) return@mapNotNull null
        val lat = addr.latitude
        val lng = addr.longitude
        if (lat !in -85.0..85.0 || lng !in -180.0..180.0) return@mapNotNull null
        val line = addr.getAddressLine(0)?.trim()?.takeIf { it.isNotBlank() }
        val composed = listOfNotNull(
            addr.featureName,
            addr.subLocality,
            addr.locality,
            addr.subAdminArea,
            addr.adminArea,
            addr.countryName
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ")
        val displayName = line ?: composed.ifBlank { clean }
        NominatimPlace(displayName = displayName, latitude = lat, longitude = lng)
    }.distinctBy {
        "${String.format(Locale.US, "%.4f", it.latitude)},${String.format(Locale.US, "%.4f", it.longitude)}"
    }
}

/**
 * Reusable OpenStreetMap Nominatim location search bar with automatic Android Geocoder fallback
 * and selectable place list. Supports any city, town, or local neighborhood in India
 * as well as direct "lat, lng" coordinate entry.
 */
@Composable
fun NominatimLocationSearchBar(
    onPlaceSelected: (NominatimPlace) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Search City, Town, Area or Lat, Lng",
    placeholder: String = "e.g. Kolar, Mysuru, Whitefield or 13.1362, 78.1291",
    testTagPrefix: String = "osm_location_search"
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<NominatimPlace>>(emptyList()) }
    var notFoundOrErrorMessage by remember { mutableStateOf<String?>(null) }

    val executeSearch: () -> Unit = {
        val raw = searchQuery.trim()
        if (raw.isNotBlank()) {
            val directCoords = parseDirectCoordinates(raw)
            if (directCoords != null) {
                searchResults = emptyList()
                notFoundOrErrorMessage = null
                val (lat, lng) = directCoords
                onPlaceSelected(
                    NominatimPlace(
                        displayName = String.format(Locale.US, "Pinned Coordinates (%.4f, %.4f)", lat, lng),
                        latitude = lat,
                        longitude = lng
                    )
                )
            } else {
                isSearching = true
                notFoundOrErrorMessage = null
                searchResults = emptyList()
                coroutineScope.launch {
                    val nominatimOutcome = searchNominatimPlaces(raw)
                    val nominatimPlaces = nominatimOutcome.getOrDefault(emptyList())
                    val finalPlaces = if (nominatimPlaces.isNotEmpty()) {
                        nominatimPlaces
                    } else {
                        searchAndroidGeocoderFallback(context = context, query = raw, maxResults = 5)
                    }
                    isSearching = false
                    if (finalPlaces.isNotEmpty()) {
                        notFoundOrErrorMessage = null
                        searchResults = finalPlaces
                    } else if (nominatimOutcome.isFailure) {
                        searchResults = emptyList()
                        notFoundOrErrorMessage = "Location not found — unable to reach map search right now. Check internet or tap directly on the map."
                    } else {
                        searchResults = emptyList()
                        notFoundOrErrorMessage = "Location not found for \"$raw\". Try another neighborhood, town, or coordinates."
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    if (it.isBlank()) {
                        searchResults = emptyList()
                        notFoundOrErrorMessage = null
                    }
                },
                label = { Text(label) },
                placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch() }),
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = {
                                searchQuery = ""
                                searchResults = emptyList()
                                notFoundOrErrorMessage = null
                            }
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear location search")
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("${testTagPrefix}_input")
            )
            FilledTonalIconButton(
                onClick = executeSearch,
                enabled = !isSearching && searchQuery.isNotBlank(),
                modifier = Modifier
                    .size(52.dp)
                    .testTag("${testTagPrefix}_button")
            ) {
                if (isSearching) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Search, contentDescription = "Search location")
                }
            }
        }

        notFoundOrErrorMessage?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_not_found")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.LocationOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (searchResults.isNotEmpty()) {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_results_card")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Select a matching place (${searchResults.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                    HorizontalDivider()
                    searchResults.forEachIndexed { index, place ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable {
                                    onPlaceSelected(place)
                                    searchQuery = place.displayName.substringBefore(",").trim()
                                    searchResults = emptyList()
                                    notFoundOrErrorMessage = null
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("${testTagPrefix}_result_$index"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Default.Place,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = place.displayName,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = String.format(Locale.US, "%.4f, %.4f", place.latitude, place.longitude),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (index < searchResults.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}
