package app.harmonica

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab as TabHead
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.Album
import org.sonorahq.sonora.core.ArtistCard
import org.sonorahq.sonora.core.CollectionKind
import org.sonorahq.sonora.core.Origin
import org.sonorahq.sonora.core.OriginKind
import org.sonorahq.sonora.core.Playlist
import org.sonorahq.sonora.core.PlaylistRow
import org.sonorahq.sonora.core.ServerHeader
import org.sonorahq.sonora.core.Track

/** Three covers in a row on a phone, and a little larger ones where there is room. */
private val gridCells = object : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int) =
        with(GridCells.Adaptive(if (availableSize < 600.dp.roundToPx()) 104.dp else 116.dp)) {
            calculateCrossAxisCellSizes(availableSize, spacing)
        }
}
/** The width of the cards that stand in one line, round or not. */
private val SHELVED = 124.dp
private val SHELVED_ROUND = 104.dp
/** The side of the icons that act on a whole page. */
private val ACTION = 28.dp
private val libraryTabs = listOf("Playlists", "Músicas", "Álbuns", "Artistas", "Baixadas")

fun Album.page() = Page(PageKind.ALBUM, provider, id, name)
fun Playlist.page() = Page(PageKind.PLAYLIST, provider, id, name)
fun ArtistCard.page() = Page(PageKind.ARTIST, provider, id, name)

/** The side of the icon of a service. The submarine is wide and low, so it takes more room to look as large. */
private fun markSide(slug: String?) = if (slug == SUBSONIC) 36.dp else 28.dp

/** The icon of the service `slug`, or the one of every service at once. */
private fun markOf(slug: String?) = slug?.serviceIcon ?: R.drawable.ic_all

/** Names what is on show, every account or one of them, and opens a menu to change it. */
@Composable
private fun AccountSwitch(core: Core, view: View) {
    val accounts by core.accounts.collectAsState()
    if (accounts.size < 2) return
    var menu by remember { mutableStateOf(false) }
    val chosen = accounts.firstOrNull { it.slug == view.filter }
    val colors = MaterialTheme.colorScheme
    Box {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(colors.secondaryContainer)
                .clickable(onClickLabel = "Trocar de serviço", role = Role.DropdownList) { menu = true },
            contentAlignment = Alignment.Center,
        ) {
            Glyph(
                markOf(chosen?.slug),
                chosen?.service ?: "Todos",
                Modifier.size(markSide(chosen?.slug)),
                colors.onSecondaryContainer,
            )
        }
        DropdownMenu(menu, { menu = false }) {
            AccountItem("Todos", null, chosen == null) {
                menu = false
                core.choose(null)
            }
            for (each in accounts) {
                AccountItem(each.service, each.slug, chosen == each) {
                    menu = false
                    core.choose(each.slug)
                }
            }
        }
    }
}

/** A choice of [AccountSwitch], with the icon of the service `slug`, or of all of them. */
@Composable
private fun AccountItem(name: String, slug: String?, chosen: Boolean, choose: () -> Unit) {
    val color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        text = { Text(name, color = color) },
        onClick = choose,
        modifier = Modifier.semantics { selected = chosen },
        leadingIcon = {
            Box(Modifier.size(36.dp), Alignment.Center) {
                Glyph(markOf(slug), null, Modifier.size(markSide(slug) * 0.75f), color)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(core: Core, view: View, playing: String?, open: (Page) -> Unit) {
    val library = view.library
    val refresh = { for (account in view.accounts) core.openLibrary(account.slug, refresh = true) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        TabTitle("Biblioteca") { AccountSwitch(core, view) }
        PrimaryScrollableTabRow(tab, edgePadding = 8.dp) {
            libraryTabs.forEachIndexed { index, name ->
                TabHead(
                    tab == index, { tab = index },
                    text = { Text(name) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (tab == 4) {
            key(view.filter) { DownloadsList(core, view, playing, open) }
            return@Column
        }
        val empty = when (tab) {
            0 -> library.playlists.isEmpty()
            1 -> library.songs.isEmpty()
            2 -> library.albums.isEmpty()
            else -> library.artists.isEmpty()
        }
        PullToRefreshBox(
            isRefreshing = library.refreshing,
            onRefresh = refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            // Another choice of accounts is another list, which starts at its top.
            key(view.filter) {
                when {
                    empty && library.refreshing -> Unit
                    empty -> Hint("Nada por aqui ainda.", "Atualizar", refresh)
                    tab == 0 -> PlaylistGrid(core, library.playlists, open, library.pinned, view::mark)
                    tab == 1 -> SongList(core, view, playing, open)
                    tab == 2 -> LazyVerticalGrid(gridCells, contentPadding = PaddingValues(8.dp)) {
                        items(library.albums, key = { "${it.provider} ${it.id}" }) { album ->
                            Card(
                                core, album.name, album.artists, album.cover,
                                mark = view.mark(album.provider),
                            ) { open(album.page()) }
                        }
                    }
                    else -> LazyVerticalGrid(gridCells, contentPadding = PaddingValues(8.dp)) {
                        items(library.artists, key = { "${it.provider} ${it.id}" }) { artist ->
                            Card(
                                core, artist.name, "", artist.cover, round = true,
                                mark = view.mark(artist.provider),
                            ) { open(artist.page()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistGrid(
    core: Core,
    rows: List<PlaylistRow>,
    open: (Page) -> Unit,
    pinned: Set<String> = emptySet(),
    mark: (String) -> String? = { null },
) =
    LazyVerticalGrid(gridCells, contentPadding = PaddingValues(8.dp)) {
        items(rows) { row ->
            when (row) {
                is PlaylistRow.Folder -> {
                    val folder = row.folder
                    Card(
                        core, folder.name, "Pasta", null,
                        mark = mark(folder.provider), standIn = R.drawable.ic_folder,
                    ) { open(Page(PageKind.FOLDER, folder.provider, folder.id, folder.name)) }
                }
                is PlaylistRow.Playlist -> {
                    val playlist = row.playlist
                    Card(
                        core, playlist.name, playlist.owner, playlist.cover,
                        pinned = playlist.id in pinned, mark = mark(playlist.provider),
                    ) { open(playlist.page()) }
                }
            }
        }
    }

@Composable
private fun SongList(
    core: Core,
    view: View,
    playing: String?,
    open: (Page) -> Unit,
) {
    val library = view.library
    val origin = remember { Origin(OriginKind.LIBRARY, "", "Biblioteca") }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            PlayButtons(songs(library.songs.size)) { shuffled ->
                core.playAll(library.songs, origin, shuffled)
            }
        }
        items(library.songs.size) { index ->
            TrackRow(
                core, library.songs, index, origin, playing, library.liked, open, marked = view.mixed,
            )
        }
    }
}

@Composable
fun PlayButtons(note: String, play: (shuffled: Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Button({ play(false) }) {
        Glyph(R.drawable.ic_play, null)
        Text("Tocar", Modifier.padding(start = 8.dp))
    }
    OutlinedButton({ play(true) }) {
        Glyph(R.drawable.ic_shuffle, null)
        Text("Aleatório", Modifier.padding(start = 8.dp))
    }
    Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun SearchScreen(core: Core, view: View, playing: String?, open: (Page) -> Unit) {
    val search by core.results.collectAsState()
    val slugs = view.accounts.map { it.slug }
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var asked by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query, slugs, search.round) {
        val wanted = "${slugs.joinToString(" ")} $query"
        // Coming back to the page finds its results as they were.
        if (wanted == asked && core.results.value.found != null) return@LaunchedEffect
        delay(300)
        asked = wanted
        core.search(view.accounts, query)
    }
    Column(Modifier.fillMaxSize()) {
        TabTitle("Busca") { AccountSwitch(core, view) }
        OutlinedTextField(
            query, { query = it },
            placeholder = { Text("O que você quer ouvir?") },
            leadingIcon = { Glyph(R.drawable.ic_search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) GlyphButton(R.drawable.ic_close, "Limpar") { query = "" }
            },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).size(4.dp)) {
            if (search.running) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        for (problem in search.problems) {
            Text(
                problem,
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        val found = search.found ?: return@Column
        val nothing = found.tracks.isEmpty() && found.albums.isEmpty() &&
            found.artists.isEmpty() && found.playlists.isEmpty()
        if (nothing) {
            if (!search.running) Hint("Nada encontrado para “$query”.")
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize()) {
            shelf("Artistas", found.artists) { artist ->
                Card(
                    core, artist.name, "", artist.cover, Modifier.width(SHELVED_ROUND), round = true,
                    mark = view.mark(artist.provider),
                ) { open(artist.page()) }
            }
            shelf("Álbuns", found.albums) { album ->
                Card(
                    core, album.name, album.artists, album.cover, Modifier.width(SHELVED),
                    mark = view.mark(album.provider),
                ) { open(album.page()) }
            }
            shelf("Playlists", found.playlists) { playlist ->
                Card(
                    core, playlist.name, playlist.owner, playlist.cover, Modifier.width(SHELVED),
                    mark = view.mark(playlist.provider),
                ) { open(playlist.page()) }
            }
            if (found.tracks.isNotEmpty()) item { Heading("Músicas") }
            tracks(
                core, found.tracks, Origin(OriginKind.SEARCH, "", query), playing, view.library.liked, open,
                marked = view.mixed,
            )
        }
    }
}

@Composable
fun Heading(text: String) = Text(
    text,
    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    style = MaterialTheme.typography.titleMedium,
)

private fun <T> androidx.compose.foundation.lazy.LazyListScope.shelf(
    title: String,
    all: List<T>,
    card: @Composable (T) -> Unit,
) {
    if (all.isEmpty()) return
    item { Heading(title) }
    item { LazyRow(contentPadding = PaddingValues(horizontal = 8.dp)) { items(all) { card(it) } } }
}

private fun androidx.compose.foundation.lazy.LazyListScope.tracks(
    core: Core,
    tracks: List<Track>,
    origin: Origin?,
    playing: String?,
    liked: Set<String>,
    open: (Page) -> Unit,
    numbered: Boolean = false,
    marked: Boolean = false,
) = items(tracks.size) { index ->
    TrackRow(core, tracks, index, origin, playing, liked, open, numbered, marked)
}

@Composable
fun PageScreen(
    core: Core,
    entry: Entry,
    playing: String?,
    open: (Page) -> Unit,
    retry: () -> Unit,
    back: () -> Unit,
) {
    val page = entry.page
    val detail = entry.detail
    val libraries by core.libraries.collectAsState()
    val liked = libraries[page.provider]?.liked.orEmpty()
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(R.drawable.ic_back, "Voltar", onClick = back)
            Text(
                detail?.title ?: page.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        val problem = entry.problem
        when {
            detail == null && problem != null -> Hint(problem, "Tentar de novo", retry)
            detail == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            page.kind == PageKind.FOLDER -> PlaylistGrid(core, detail.rows, open)
            else -> LazyColumn(Modifier.fillMaxSize()) {
                item { DetailHead(core, page, detail) }
                tracks(
                    core, detail.tracks, detail.origin, playing, liked, open,
                    numbered = page.kind == PageKind.ALBUM,
                )
                if (detail.growing) {
                    item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                } else if (problem != null) {
                    item { TextButton(retry, Modifier.padding(8.dp)) { Text("$problem Tentar de novo") } }
                }
                shelf("Álbuns", detail.albums) { album ->
                    val year = album.year.takeIf { it > 0 }?.toString().orEmpty()
                    Card(core, album.name, year, album.cover, Modifier.width(SHELVED)) {
                        open(album.page())
                    }
                }
            }
        }
    }
}

/** The cover, name and buttons of a page: one under the other on a phone, side by side on a tablet. */
@Composable
private fun DetailHead(core: Core, page: Page, detail: Detail) =
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (maxWidth >= 560.dp) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailCover(core, page, detail, Modifier.size(176.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DetailNames(detail)
                    DetailActions(core, page, detail)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DetailCover(
                    core, page, detail,
                    Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp)
                        .fillMaxWidth(0.5f).aspectRatio(1f),
                )
                DetailNames(detail)
                DetailActions(core, page, detail)
            }
        }
    }

@Composable
private fun DetailCover(core: Core, page: Page, detail: Detail, modifier: Modifier) {
    val round = page.kind == PageKind.ARTIST
    Cover(
        core,
        detail.cover?.let { core.largeCover(page.provider, it) },
        LARGE,
        modifier,
        shape = if (round) CircleShape else RoundedCornerShape(8.dp),
        standIn = if (round) R.drawable.ic_person else R.drawable.ic_harmonica,
    )
}

@Composable
private fun DetailNames(detail: Detail) {
    Text(
        detail.title,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineSmall,
    )
    Text(detail.subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** What can be done with the whole page, with the large play button at the end of the line. */
@Composable
private fun DetailActions(core: Core, page: Page, detail: Detail) {
    val origin = detail.origin
    if (origin == null || detail.tracks.isEmpty()) return
    val kind = when (page.kind) {
        PageKind.ALBUM -> CollectionKind.ALBUM
        PageKind.PLAYLIST -> CollectionKind.PLAYLIST
        else -> null
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The button has room around its icon, which would set it off from the text above.
        Box(Modifier.offset(x = (-10).dp)) {
            if (kind != null) {
                DownloadButton(core, page.provider, kind, page.id, detail.title, side = ACTION)
            }
        }
        Spacer(Modifier.weight(1f))
        if (page.kind == PageKind.PLAYLIST && core.mixesPlaylists(page.provider)) {
            GlyphButton(
                R.drawable.ic_shuffle_smart, "Tocar em ordem aleatória inteligente", side = ACTION,
            ) { core.playCollection(page.provider, origin, detail.tracks, true, smart = true) }
            Spacer(Modifier.width(8.dp))
        }
        GlyphButton(R.drawable.ic_shuffle, "Tocar em ordem aleatória", side = ACTION) {
            core.playCollection(page.provider, origin, detail.tracks, true)
        }
        Spacer(Modifier.width(8.dp))
        FilledIconButton(
            { core.playCollection(page.provider, origin, detail.tracks, false) },
            Modifier.size(56.dp),
        ) { Glyph(R.drawable.ic_play, "Tocar", Modifier.size(ACTION)) }
    }
}

/** Takes the server, the username, the password and the headers the server is sent. */
typealias SubsonicSignIn = (String, String, String, List<ServerHeader>) -> Unit

/** The services one can sign in to, by kind, with their names. */
val services = mapOf(
    SPOTIFY to "Spotify",
    DEEZER to "Deezer",
    YOUTUBE to "YouTube Music",
    SUBSONIC to "Subsonic",
)

/** A card for each service, to sign in to it and out of it. */
@Composable
fun ServicesScreen(
    core: Core,
    back: () -> Unit,
    signInToSpotify: () -> Unit,
    signInToSubsonic: SubsonicSignIn,
) {
    val accounts by core.accounts.collectAsState()
    val signingIn by core.signingIn.collectAsState()
    val free = signingIn == null
    var form by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphButton(R.drawable.ic_back, "Voltar", onClick = back)
            Text(servicesPage.name, style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!free) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                    Text("Entrando…")
                    TextButton(core::cancelSignIn) { Text("Cancelar") }
                }
            }
            for ((kind, name) in services) {
                val account = accounts.firstOrNull { it.kind == kind }
                ServiceCard(
                    kind, name, account,
                    button = {
                        when {
                            account != null -> OutlinedButton(
                                { core.signOut(account.slug) },
                                Modifier.semantics { contentDescription = "Sair do $name" },
                            ) { Text("Sair") }
                            kind == SUBSONIC -> Button(
                                { form = !form },
                                Modifier.semantics {
                                    contentDescription = if (form) "Fechar o formulário" else "Adicionar servidor"
                                },
                            ) { Text(if (form) "Fechar" else "Adicionar") }
                            else -> Button(
                                {
                                    when (kind) {
                                        SPOTIFY -> signInToSpotify()
                                        DEEZER -> core.signInToDeezer()
                                        YOUTUBE -> core.signInToYouTube(guest = false)
                                    }
                                },
                                Modifier.semantics { contentDescription = "Entrar no $name" },
                                enabled = free,
                            ) { Text("Entrar") }
                        }
                    },
                ) {
                    if (account == null && kind == YOUTUBE) {
                        TextButton({ core.signInToYouTube(guest = true) }, enabled = free) {
                            Text("Usar modo convidado")
                        }
                    }
                    if (account == null && kind == SUBSONIC && form) {
                        SubsonicForm(core, enabled = free, onSubmit = signInToSubsonic)
                    }
                }
            }
        }
    }
}

/** One service with the state of its account, its `button` at the end and `more` under both. */
@Composable
private fun ServiceCard(
    kind: String,
    name: String,
    account: Account?,
    button: @Composable () -> Unit,
    more: @Composable ColumnScope.() -> Unit,
) = Surface(
    Modifier.widthIn(max = 720.dp).fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(36.dp), Alignment.Center) {
                Glyph(kind.serviceIcon, null, Modifier.size(markSide(kind)))
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (account != null) {
                    val state = if (account.away && !account.opening) "Sem conexão" else "Conectado"
                    Text(
                        "$state · ${if (account.authenticated) account.name else "Modo convidado"}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            button()
        }
        more()
    }
}

@Composable
private fun SubsonicForm(core: Core, enabled: Boolean, onSubmit: SubsonicSignIn) {
    var server by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    // Not saveable, so the password never reaches the saved state of the activity.
    var password by remember { mutableStateOf("") }
    // Nor are the headers, which often carry a secret. A row left empty does not count.
    var headers by remember { mutableStateOf(emptyList<ServerHeader>()) }
    val filled = headers.filter { it.name.isNotBlank() || it.value.isNotBlank() }
    val wide = Modifier.widthIn(max = 560.dp).fillMaxWidth()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            server, { server = it }, wide,
            label = { Text("Servidor") },
            placeholder = { Text("http://192.168.0.10:4533") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        OutlinedTextField(username, { username = it }, wide, label = { Text("Usuário") }, singleLine = true)
        OutlinedTextField(
            password, { password = it }, wide,
            label = { Text("Senha") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        headers.forEachIndexed { index, header ->
            HeaderFields(
                core, header, index + 1, wide,
                change = { headers = headers.toMutableList().apply { set(index, it) } },
                remove = { headers = headers.filterIndexed { at, _ -> at != index } },
            )
        }
        TextButton({ headers = headers + ServerHeader("", "") }) { Text("Adicionar cabeçalho") }
        Button(
            onClick = { onSubmit(server, username, password, filled) },
            enabled = enabled && server.isNotBlank() && username.isNotBlank() &&
                filled.all { it.value.isNotBlank() && core.takesHeader(it) },
        ) { Text("Entrar no Subsonic") }
    }
}

/**
 * Takes apart a whole `Name: value` line in either field, which is how Cloudflare's dashboard copies a
 * header. A value that only happens to have a colon stays as it is.
 */
private fun pasted(header: ServerHeader): ServerHeader {
    fun split(line: String) =
        ServerHeader(line.substringBefore(':').trim(), line.substringAfter(':').trim())
    if (':' in header.name) {
        val line = split(header.name)
        return if (line.value.isEmpty()) header.copy(name = line.name) else line
    }
    if (':' !in header.value) return header
    val line = split(header.value)
    val whole = line.name.equals(header.name.trim(), ignoreCase = true) ||
        header.name.isBlank() && line.name.startsWith("CF-Access-", ignoreCase = true)
    return if (whole) line else header
}

/** One header a server or a proxy in front of it asks for, such as those of Cloudflare Access. */
@Composable
private fun HeaderFields(
    core: Core,
    header: ServerHeader,
    number: Int,
    modifier: Modifier,
    change: (ServerHeader) -> Unit,
    remove: () -> Unit,
) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    // The value goes unjudged until there is one.
    val wrong = header.value.isNotBlank() && !core.takesHeader(header)
    // Keeps the keyboard from learning and correcting what is typed.
    val exact = KeyboardOptions(keyboardType = KeyboardType.Password)
    Column(Modifier.weight(1f)) {
        OutlinedTextField(
            header.name, { change(pasted(header.copy(name = it))) }, Modifier.fillMaxWidth(),
            label = { Text("Cabeçalho $number") },
            placeholder = { Text("CF-Access-Client-Id") },
            singleLine = true,
            isError = wrong,
            keyboardOptions = exact,
        )
        OutlinedTextField(
            header.value, { change(pasted(header.copy(value = it))) }, Modifier.fillMaxWidth(),
            label = { Text("Valor") },
            singleLine = true,
            isError = wrong,
            supportingText = if (wrong) ({ Text("Este cabeçalho não é válido.") }) else null,
            keyboardOptions = exact,
        )
    }
    GlyphButton(R.drawable.ic_close, "Remover o cabeçalho $number", onClick = remove)
}
