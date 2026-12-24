package com.aide.claudecast.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.SubcomposeAsyncImage
import com.aide.claudecast.ServiceLocator
import com.aide.claudecast.data.HeardSong
import com.aide.claudecast.data.Playlist
import com.aide.claudecast.data.Song
import com.aide.claudecast.data.Station
import com.aide.claudecast.data.radioFreq
import com.aide.claudecast.playback.MediaKind
import com.aide.claudecast.playback.PlayerUiState
import com.aide.claudecast.ui.theme.LocalIsTv
import com.aide.claudecast.ui.theme.WarmText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* ======================= ViewModel ======================= */

class MusicViewModel : ViewModel() {
    private val radio = ServiceLocator.radio
    val store = ServiceLocator.music
    val library = ServiceLocator.library
    val player = ServiceLocator.player

    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _resultsLabel = MutableStateFlow("Popular stations")
    val resultsLabel: StateFlow<String> = _resultsLabel.asStateFlow()
    private var lastSearch: () -> Unit = {}   // must stay above init, which sets it
    private var searchNo = 0   // only the newest search may change the list

    init {
        searchStations(tag = "", name = "", label = "Popular stations")
        viewModelScope.launch { library.refresh() }
    }

    /** Switches between US stations and the whole world, and shows the same list again. */
    fun setWorldwide(on: Boolean) {
        store.setRadioWorldwide(on)
        lastSearch()
    }

    fun searchStations(name: String = "", tag: String = "", label: String) {
        lastSearch = { searchStations(name, tag, label) }
        val mine = ++searchNo
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            _resultsLabel.value = label
            try {
                val found = radio.search(name = name, tag = tag, worldwide = store.radioWorldwide.value)
                if (mine != searchNo) return@launch
                _stations.value = found
                if (_stations.value.isEmpty()) _error.value = "No stations found."
            } catch (e: Exception) {
                if (mine == searchNo) _error.value = "Couldn't reach the radio directory. Check your connection."
            } finally {
                if (mine == searchNo) _loading.value = false
            }
        }
    }

    fun searchLocal(code: String) {
        val name = usStates[code] ?: return
        lastSearch = {}   // a state's stations are the same either way
        val mine = ++searchNo
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            _resultsLabel.value = "Local: $name"
            try {
                val found = radio.searchLocal(name, code)
                if (mine != searchNo) return@launch
                _stations.value = found
                if (_stations.value.isEmpty()) _error.value = "No stations listed for $name yet."
            } catch (e: Exception) {
                if (mine == searchNo) _error.value = "Couldn't reach the radio directory. Check your connection."
            } finally {
                if (mine == searchNo) _loading.value = false
            }
        }
    }

    fun refreshLibrary() { viewModelScope.launch { library.refresh() } }

    fun deleteRecording(song: Song) { viewModelScope.launch { library.deleteRecording(song) } }
}

val usStates = linkedMapOf(
    "AL" to "Alabama", "AK" to "Alaska", "AZ" to "Arizona", "AR" to "Arkansas", "CA" to "California",
    "CO" to "Colorado", "CT" to "Connecticut", "DE" to "Delaware", "DC" to "District of Columbia",
    "FL" to "Florida", "GA" to "Georgia", "HI" to "Hawaii", "ID" to "Idaho", "IL" to "Illinois",
    "IN" to "Indiana", "IA" to "Iowa", "KS" to "Kansas", "KY" to "Kentucky", "LA" to "Louisiana",
    "ME" to "Maine", "MD" to "Maryland", "MA" to "Massachusetts", "MI" to "Michigan",
    "MN" to "Minnesota", "MS" to "Mississippi", "MO" to "Missouri", "MT" to "Montana",
    "NE" to "Nebraska", "NV" to "Nevada", "NH" to "New Hampshire", "NJ" to "New Jersey",
    "NM" to "New Mexico", "NY" to "New York", "NC" to "North Carolina", "ND" to "North Dakota",
    "OH" to "Ohio", "OK" to "Oklahoma", "OR" to "Oregon", "PA" to "Pennsylvania",
    "RI" to "Rhode Island", "SC" to "South Carolina", "SD" to "South Dakota", "TN" to "Tennessee",
    "TX" to "Texas", "UT" to "Utah", "VT" to "Vermont", "VA" to "Virginia", "WA" to "Washington",
    "WV" to "West Virginia", "WI" to "Wisconsin", "WY" to "Wyoming"
)

private const val LOCAL = "@local"

private val genres = listOf(
    "rock", "classic rock", "country", "pop", "hits", "80s", "90s", "oldies", "hip hop",
    "r&b", "jazz", "blues", "metal", "alternative", "dance", "electronic", "christian",
    "reggae", "latin", "classical", "chillout", "talk", "news", "sports"
)

/* ======================= Screen ======================= */

@Composable
fun MusicScreen(onOpenPlayer: () -> Unit, vm: MusicViewModel = viewModel()) {
    val tabs = listOf("Radio", "Songs", "Artists", "Albums", "Playlists", "Heard")
    var tab by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        PageHeader("Music")
        PageTabs(tabs, tab) { tab = it }
        when (tab) {
            0 -> RadioTab(vm, onOpenPlayer)
            1 -> LibraryGate(vm) { SongsTab(vm, onOpenPlayer) }
            2 -> LibraryGate(vm) { GroupTab(vm, byArtist = true, onOpenPlayer = onOpenPlayer) }
            3 -> LibraryGate(vm) { GroupTab(vm, byArtist = false, onOpenPlayer = onOpenPlayer) }
            4 -> LibraryGate(vm) { PlaylistsTab(vm, onOpenPlayer) }
            5 -> HeardTab(vm)
        }
    }
}

/* ======================= Radio ======================= */

@Composable
private fun RadioTab(vm: MusicViewModel, onOpenPlayer: () -> Unit) {
    val stations by vm.stations.collectAsStateWithLifecycle()
    val favorites by vm.store.favorites.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val label by vm.resultsLabel.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var genre by rememberSaveable { mutableStateOf("") }
    val localState by vm.store.localState.collectAsStateWithLifecycle()
    val worldwide by vm.store.radioWorldwide.collectAsStateWithLifecycle()
    var pickingState by remember { mutableStateOf(false) }

    val play: (Station) -> Unit = { vm.player.playStation(it); onOpenPlayer() }
    // The panel shows the station that's on, or else the first favorite, ready to go.
    // Without the play position, which would redo this page twice a second.
    val player = vm.player.state.collectAsStateWithLifecycle()
    val playing by remember { derivedStateOf { player.value.copy(positionMs = 0L, durationMs = 0L) } }
    val current by vm.player.currentStation.collectAsStateWithLifecycle()
    val onAir = current?.takeIf { playing.kind == MediaKind.Radio && playing.hasMedia }
    val tuned = onAir ?: favorites.firstOrNull()
    val showLocal: (String) -> Unit = { code -> genre = LOCAL; vm.searchLocal(code) }

    val listState = rememberLazyListState()
    val typing = rememberTvTyping()
    TvJumpToResults(typing) {
        vm.loading.first { !it }
        val found = vm.error.value == null && vm.stations.value.isNotEmpty()
        if (found) {
            // Favorites come first and can fill the screen, so bring the results up.
            repeat(2) { withFrameNanos { } }
            listState.scrollToItem(
                (if (tuned == null) 2 else 3) + if (favorites.isEmpty()) 0 else favorites.size + 1
            )
        }
        found
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            SearchBox(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search stations",
                typing = typing,
                modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 8.dp)
            ) {
                genre = ""
                vm.searchStations(name = query, label = "Results for \"$query\"")
                typing.finish()
            }
        }
        if (tuned != null) item(key = "tuned") {
            TunedStation(
                station = tuned,
                onAir = onAir != null,
                playing = playing,
                onToggle = { if (onAir != null) vm.player.togglePlayPause() else vm.player.playStation(tuned) },
                onOpenPlayer = onOpenPlayer
            )
        }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = pageMargin()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = genre == LOCAL,
                        onClick = { if (localState.isBlank()) pickingState = true else showLocal(localState) },
                        leadingIcon = { Icon(Icons.Rounded.LocationOn, null, Modifier.size(18.dp)) },
                        label = { Text(if (localState.isBlank()) "Local" else "Local ($localState)") }
                    )
                }
                item {
                    FilterChip(
                        selected = worldwide,
                        onClick = { vm.setWorldwide(!worldwide) },
                        leadingIcon = { Icon(Icons.Rounded.Public, null, Modifier.size(18.dp)) },
                        label = { Text("Worldwide") }
                    )
                }
                items(genres) { g ->
                    FilterChip(
                        selected = genre == g,
                        onClick = {
                            genre = g
                            vm.searchStations(tag = g, label = g.replaceFirstChar { it.uppercase() })
                        },
                        label = { Text(g) }
                    )
                }
            }
        }
        if (favorites.isNotEmpty()) {
            item { ListHeading("Favorites") }
            items(favorites, key = { "fav-" + it.uuid }) { st ->
                StationRow(st, isFavorite = true, onClick = { play(st) }, onStar = { vm.store.toggleFavorite(st) })
            }
        }
        if (genre == LOCAL) item {
            TextButton(onClick = { pickingState = true }, modifier = Modifier.padding(horizontal = pageMargin() - 12.dp)) {
                Text("Change state")
            }
        }
        item { ListHeading(label) }
        when {
            loading -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            error != null -> item {
                Text(error!!, Modifier.padding(horizontal = pageMargin(), vertical = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> itemsIndexed(stations, key = { _, it -> it.uuid }) { i, st ->
                StationRow(
                    st,
                    modifier = if (i == 0) Modifier.tvFirstResult(typing) else Modifier,
                    isFavorite = favorites.any { it.uuid == st.uuid },
                    onClick = { play(st) },
                    onStar = { vm.store.toggleFavorite(st) }
                )
            }
        }
    }
    if (pickingState) StatePickerDialog(
        current = localState,
        onDismiss = { pickingState = false },
        onPick = { code ->
            pickingState = false
            vm.store.setLocalState(code)
            showLocal(code)
        }
    )
}

@Composable
private fun StatePickerDialog(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your state") },
        text = {
            LazyColumn(Modifier.height(400.dp)) {
                items(usStates.entries.toList(), key = { it.key }) { (code, name) ->
                    Text(
                        name,
                        color = if (code == current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (code == current) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(code) }.padding(vertical = 12.dp)
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** The station that is on, or ready to go, above the others, with a button to start or pause it. */
@Composable
private fun TunedStation(
    station: Station,
    onAir: Boolean,
    playing: PlayerUiState,
    onToggle: () -> Unit,
    onOpenPlayer: () -> Unit
) {
    val song = if (onAir && playing.title != station.name) playing.title else ""
    StationPanel(
        station,
        detail = song.ifBlank { stationDetail(station) },
        modifier = Modifier.padding(top = 10.dp, bottom = 14.dp),
        // A TV remote gets one stop here, the button; the bar below opens the player.
        onClick = if (onAir && !LocalIsTv.current) onOpenPlayer else null
    ) {
        Spacer(Modifier.width(12.dp))
        RoundPlayButton(
            isPlaying = onAir && playing.isPlaying,
            isBuffering = onAir && playing.isBuffering,
            onClick = onToggle,
            size = 64.dp,
            ring = WarmText
        )
    }
}

/** Kind of music and country, for under a station's name. */
fun stationDetail(st: Station): String = listOf(
    st.tags.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(3).joinToString(", "),
    st.country
).filter { it.isNotBlank() }.joinToString(" • ")

@Composable
private fun StationRow(
    st: Station,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onStar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = pageMargin(), vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val freq = remember(st.name) { radioFreq(st.name) }
        Box(Modifier.width(76.dp), contentAlignment = Alignment.CenterStart) {
            if (freq != null) Text(
                freq.text, style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false
            ) else StationArt(st.favicon, Modifier.size(50.dp), corner = 8)
        }
        Column(Modifier.weight(1f)) {
            Text(st.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            val sub = listOfNotNull(
                if (st.plays > 0) "${compactCount(st.plays)} plays today" else null,
                st.tags.split(',').take(2).joinToString(", ").ifBlank { null },
                st.country.ifBlank { null },
                if (st.bitrate > 0) "${st.bitrate}k" else null
            ).joinToString(" • ")
            if (sub.isNotBlank()) Text(
                sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconTap(
            if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
            if (isFavorite) "Remove favorite" else "Add favorite",
            onStar,
            tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun compactCount(n: Int): String = when {
    n >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000.0)
    n >= 1_000 -> String.format(Locale.US, "%.1fk", n / 1_000.0)
    else -> n.toString()
}

@Composable
fun StationArt(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Int = 10,
    fill: Color = MaterialTheme.colorScheme.surfaceVariant,
    ink: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Box(
        modifier.clip(RoundedCornerShape(corner.dp)).background(fill),
        contentAlignment = Alignment.Center
    ) {
        val fallback: @Composable () -> Unit = {
            Icon(Icons.Rounded.Radio, null, tint = ink,
                modifier = Modifier.fillMaxSize().padding(10.dp))
        }
        if (url.isNullOrBlank()) fallback()
        else SubcomposeAsyncImage(
            model = url, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            loading = { fallback() }, error = { fallback() }
        )
    }
}

@Composable
fun SongArt(modifier: Modifier = Modifier, corner: Int = 10) {
    Box(
        modifier.clip(RoundedCornerShape(corner.dp)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxSize().padding(10.dp))
    }
}

/* ======================= Library ======================= */

/** Asks for permission to read music on the phone; recordings show either way. */
@Composable
private fun LibraryGate(vm: MusicViewModel, content: @Composable () -> Unit) {
    var granted by remember { mutableStateOf(vm.library.hasPermission()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        vm.refreshLibrary()
    }
    Column(Modifier.fillMaxSize()) {
        if (!granted) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Allow access to show all the music on your phone. Your radio recordings show either way.",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall
                )
                TextButton(onClick = { launcher.launch(vm.library.readPermission) }) { Text("Allow") }
            }
        }
        content()
    }
}

@Composable
private fun SongsTab(vm: MusicViewModel, onOpenPlayer: () -> Unit) {
    val songs by vm.library.songs.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = remember(songs, filter) {
        if (filter.isBlank()) songs
        else songs.filter { it.title.contains(filter, true) || it.artist.contains(filter, true) }
    }
    val typing = rememberTvTyping()
    TvJumpToResults(typing) { false }
    SongList(
        songs = shown, vm = vm, onOpenPlayer = onOpenPlayer,
        header = {
            SearchBox(
                value = filter,
                onValueChange = { filter = it },
                placeholder = "Filter songs",
                typing = typing,
                modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 8.dp),
                action = ImeAction.Done
            ) { typing.finish() }
        },
        emptyText = "No music yet. Record songs from the Radio tab, or copy music files onto your phone."
    )
}

@Composable
private fun GroupTab(vm: MusicViewModel, byArtist: Boolean, onOpenPlayer: () -> Unit) {
    val songs by vm.library.songs.collectAsStateWithLifecycle()
    var open by rememberSaveable(byArtist) { mutableStateOf<String?>(null) }
    val groups = remember(songs, byArtist) {
        songs.groupBy { if (byArtist) it.artist else it.album }.toSortedMap(String.CASE_INSENSITIVE_ORDER)
    }

    val current = open
    if (current != null) {
        val list = groups[current].orEmpty()
        SongList(
            songs = list, vm = vm, onOpenPlayer = onOpenPlayer,
            header = { BackHeader(current) { open = null } },
            emptyText = "Nothing here."
        )
        return
    }
    if (groups.isEmpty()) {
        EmptyText("No music yet.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(groups.keys.toList(), key = { it }) { name ->
            val count = groups[name]?.size ?: 0
            Row(
                Modifier.fillMaxWidth().clickable { open = name }.padding(horizontal = pageMargin(), vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SongArt(Modifier.size(44.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$count song" + if (count == 1) "" else "s",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTab(vm: MusicViewModel, onOpenPlayer: () -> Unit) {
    val playlists by vm.store.playlists.collectAsStateWithLifecycle()
    val songs by vm.library.songs.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    val open = playlists.firstOrNull { it.id == openId }
    if (open != null) {
        val byUri = songs.associateBy { it.uri }
        val list = open.songUris.mapNotNull { byUri[it] }
        SongList(
            songs = list, vm = vm, onOpenPlayer = onOpenPlayer,
            header = {
                BackHeader(open.name, onDelete = {
                    vm.store.deletePlaylist(open.id); openId = null
                }) { openId = null }
            },
            emptyText = "Empty playlist. Add songs with the ⋮ menu on any song.",
            playlist = open
        )
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            OutlinedButton(onClick = { creating = true }, modifier = Modifier.padding(horizontal = pageMargin(), vertical = 12.dp)) {
                Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("New playlist")
            }
        }
        if (playlists.isEmpty()) item { EmptyText("No playlists yet.") }
        items(playlists, key = { it.id }) { p ->
            Row(
                Modifier.fillMaxWidth().clickable { openId = p.id }.padding(horizontal = pageMargin(), vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(p.name)
                    Text("${p.songUris.size} songs", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (creating) NameDialog("New playlist", onDismiss = { creating = false }) { name ->
        vm.store.createPlaylist(name); creating = false
    }
}

@Composable
private fun SongList(
    songs: List<Song>,
    vm: MusicViewModel,
    onOpenPlayer: () -> Unit,
    header: @Composable () -> Unit,
    emptyText: String,
    playlist: Playlist? = null
) {
    var addTarget by remember { mutableStateOf<Song?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { header() }
        if (songs.isEmpty()) {
            item { EmptyText(emptyText) }
        } else {
            item {
                Row(Modifier.padding(horizontal = pageMargin()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.player.playSongs(songs, 0, shuffle = true); onOpenPlayer() }) {
                        Icon(Icons.Rounded.Shuffle, null); Spacer(Modifier.width(6.dp)); Text("Shuffle")
                    }
                    OutlinedButton(onClick = { vm.player.playSongs(songs, 0); onOpenPlayer() }) { Text("Play all") }
                }
            }
            items(songs.size) { i ->
                val s = songs[i]
                SongRow(
                    s,
                    onClick = { vm.player.playSongs(songs, i); onOpenPlayer() },
                    onAddToPlaylist = { addTarget = s },
                    onRemoveFromPlaylist = playlist?.let { p -> { vm.store.removeFromPlaylist(p.id, s.uri) } },
                    onDelete = if (s.isRecording) ({ vm.deleteRecording(s) }) else null
                )
            }
        }
    }
    addTarget?.let { song ->
        AddToPlaylistDialog(vm, song) { addTarget = null }
    }
}

@Composable
private fun SongRow(
    s: Song,
    onClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = pageMargin(), end = pageMargin() - 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SongArt(Modifier.size(44.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(
                s.artist,
                if (s.durationMs > 0) Format.clock(s.durationMs) else null,
                if (s.isRecording) "recorded" else null
            ).joinToString(" • ")
            Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            IconTap(Icons.Rounded.MoreVert, "More", { menu = true })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Add to playlist") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                    onClick = { menu = false; onAddToPlaylist() }
                )
                if (onRemoveFromPlaylist != null) DropdownMenuItem(
                    text = { Text("Remove from playlist") },
                    leadingIcon = { Icon(Icons.Rounded.Clear, null) },
                    onClick = { menu = false; onRemoveFromPlaylist() }
                )
                if (onDelete != null) DropdownMenuItem(
                    text = { Text("Delete recording") },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                    onClick = { menu = false; confirmDelete = true }
                )
            }
        }
    }
    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete recording?") },
            text = { Text("\"${s.title}\" will be removed from your phone. This can't be undone.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AddToPlaylistDialog(vm: MusicViewModel, song: Song, onDone: () -> Unit) {
    val playlists by vm.store.playlists.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        NameDialog("New playlist", onDismiss = onDone) { name ->
            val id = vm.store.createPlaylist(name)
            vm.store.addToPlaylist(id, song.uri)
            onDone()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Add to playlist") },
        text = {
            Column {
                playlists.forEach { p ->
                    Text(
                        p.name,
                        Modifier.fillMaxWidth().clickable { vm.store.addToPlaylist(p.id, song.uri); onDone() }
                            .padding(vertical = 12.dp)
                    )
                }
                TextButton(onClick = { naming = true }) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("New playlist")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}

@Composable
private fun NameDialog(title: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true,
                placeholder = { Text("Name") })
        },
        confirmButton = { TextButton(onClick = { onConfirm(name) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun BackHeader(title: String, onDelete: (() -> Unit)? = null, onBack: () -> Unit) {
    SubHeader(title, onBack) {
        if (onDelete != null) IconTap(Icons.Rounded.Delete, "Delete playlist", onDelete)
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(horizontal = pageMargin(), vertical = 24.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/* ======================= Heard on radio ======================= */

@Composable
private fun HeardTab(vm: MusicViewModel) {
    val heard by vm.store.heard.collectAsStateWithLifecycle()
    val fmt = remember { SimpleDateFormat("MMM d", Locale.US) }
    if (heard.isEmpty()) {
        EmptyText("Songs you heart while listening to the radio show up here.")
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(heard, key = { it.artist + "|" + it.title + "|" + it.heardAt }) { h: HeardSong ->
            Row(
                Modifier.fillMaxWidth().padding(start = pageMargin(), end = pageMargin() - 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(h.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(h.artist, h.station, fmt.format(Date(h.heardAt)))
                            .filter { it.isNotBlank() }.joinToString(" • "),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconTap(Icons.Rounded.Delete, "Remove", { vm.store.removeHeard(h) })
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
