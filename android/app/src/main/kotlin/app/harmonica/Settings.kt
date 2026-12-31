package app.harmonica

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import org.sonorahq.sonora.core.Account
import org.sonorahq.sonora.core.EqualizerPreset
import org.sonorahq.sonora.core.EqualizerSound
import org.sonorahq.sonora.core.StreamAsk
import org.sonorahq.sonora.core.StreamChoice
import org.sonorahq.sonora.core.StreamFormat
import org.sonorahq.sonora.core.StreamLevel
import org.sonorahq.sonora.core.StreamNetwork

/** The most decibels a band goes up or down. */
private const val REACH = 12f
private val bandNames = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
private val equalizerPage = Page(PageKind.EQUALIZER, "", "", "Equalizador")
val servicesPage = Page(PageKind.SERVICES, "", "", "Serviços de streaming")

/** What a server can be asked to convert songs to. */
private val conversions = listOf(
    StreamFormat.OPUS to listOf(96u, 128u, 160u, 256u),
    StreamFormat.MP3 to listOf(128u, 192u, 320u),
    StreamFormat.AAC to listOf(128u, 256u),
)

/** The tabs of the settings, those of Sonora that have something to set here, in its order. */
private enum class SettingsTab(val label: String, @param:DrawableRes val icon: Int) {
    GENERAL("Geral", R.drawable.ic_settings),
    LYRICS("Letras", R.drawable.ic_lyrics),
    PLAYBACK("Reprodução", R.drawable.ic_play),
}

@Composable
fun SettingsScreen(core: Core, open: (Page) -> Unit) {
    val accounts by core.accounts.collectAsState()
    val sound by core.sound.collectAsState()
    LaunchedEffect(accounts) { core.readSettings() }
    var tab by rememberSaveable { mutableStateOf(SettingsTab.GENERAL) }
    Column(Modifier.fillMaxSize().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth()) {
            TabTitle("Configurações")
            TabPill(tab) { tab = it }
        }
        key(tab) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(bottom = 24.dp)) {
                    when (tab) {
                        SettingsTab.GENERAL -> GeneralTab(accounts, open)
                        SettingsTab.LYRICS -> LyricsTab(core, sound)
                        SettingsTab.PLAYBACK -> PlaybackTab(core, sound, open)
                    }
                }
            }
        }
    }
}

/** The row of tabs over the settings, held in one pill. */
@Composable
private fun TabPill(chosen: SettingsTab, choose: (SettingsTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(CircleShape).background(colors.surfaceContainer).padding(4.dp).selectableGroup(),
    ) {
        for (tab in SettingsTab.entries) {
            val on = tab == chosen
            val color = if (on) colors.onSecondaryContainer else colors.onSurfaceVariant
            Row(
                Modifier.clip(CircleShape)
                    .background(if (on) colors.secondaryContainer else Color.Transparent)
                    .selectable(on, role = Role.Tab) { choose(tab) }
                    .heightIn(min = 48.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Glyph(tab.icon, null, Modifier.size(18.dp), color)
                Text(tab.label, color = color, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun GeneralTab(accounts: List<Account>, open: (Page) -> Unit) {
    Section("Serviços")
    val colors = MaterialTheme.colorScheme
    SettingRow(
        "Serviços de streaming",
        services.filterKeys { kind -> accounts.any { it.kind == kind } }.values.joinToString()
            .ifEmpty { "Nenhum conectado" },
        Modifier.clickable { open(servicesPage) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            for (kind in services.keys) {
                val signedIn = accounts.any { it.kind == kind }
                Glyph(
                    kind.serviceIcon, null, Modifier.size(20.dp),
                    if (signedIn) colors.onSurface else colors.onSurface.copy(alpha = 0.3f),
                )
            }
            Glyph(R.drawable.ic_chevron_down, null, Modifier.rotate(-90f), colors.onSurfaceVariant)
        }
    }
    Section("Sobre")
    Logo(Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    val links = LocalUriHandler.current
    SettingRow("Versão", BuildConfig.VERSION_NAME)
    SettingRow("Licença", "GNU General Public License versão 3 ou posterior")
    SettingRow(
        "Código-fonte", "Toque para ver o código e relatar problemas",
        Modifier.clickable {
            // A device without a browser has nothing to open it with.
            runCatching { links.openUri("https://github.com/Frerol/harmonica") }
        },
    )
}

@Composable
private fun LyricsTab(core: Core, sound: Sound) {
    Section("Letras")
    SwitchRow(
        "Mostrar letras",
        "Ao abrir as letras, o título e o artista vão para serviços como LRCLIB e YouTube Music. " +
            "Desative para ocultá-las e parar de buscá-las",
        sound.lyrics, core::setLyrics,
    )
}

@Composable
private fun PlaybackTab(core: Core, sound: Sound, open: (Page) -> Unit) {
    Section("Reprodução")
    SwitchRow(
        "Normalizar volume", "Mantém as faixas em um volume consistente",
        sound.normalisation, core::setNormalisation,
    )
    SwitchRow(
        "Reprodução contínua", "Toca uma faixa após a outra sem pausa, como um álbum foi sequenciado",
        sound.gapless, core::setGapless,
    )
    if (sound.streams.isNotEmpty()) Group("Qualidade de streaming")
    for (stream in sound.streams.sortedBy { services.keys.indexOf(it.kind) }) {
        Text(
            stream.service,
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        QualityRow(core, stream, StreamNetwork.WIFI, stream.wifi)
        QualityRow(core, stream, StreamNetwork.MOBILE, stream.mobile)
    }
    Section("Som")
    SettingRow(
        "Equalizador",
        sound.equalizer?.let { if (it.on) it.presetName else "Desligado" }.orEmpty(),
        Modifier.clickable { open(equalizerPage) },
    ) { Glyph(R.drawable.ic_chevron_down, null, Modifier.rotate(-90f), MaterialTheme.colorScheme.onSurfaceVariant) }
    Section("Armazenamento")
    StorageSection(core)
}

/** The title of a part of a tab. */
@Composable
private fun Section(title: String) = Text(
    title,
    Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    style = MaterialTheme.typography.titleLarge,
)

/** The title of a few settings of a [Section] that belong together. */
@Composable
fun Group(title: String) = Text(
    title,
    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.primary,
)

@Composable
fun SettingRow(
    title: String,
    detail: String,
    modifier: Modifier = Modifier,
    inset: Dp = 16.dp,
    trailing: @Composable () -> Unit = {},
) = Row(
    modifier.fillMaxWidth().padding(horizontal = inset, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        if (detail.isNotEmpty()) {
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    trailing()
}

@Composable
fun SwitchRow(
    title: String,
    detail: String,
    on: Boolean,
    change: (Boolean) -> Unit,
    inset: Dp = 16.dp,
) = SettingRow(
    title, detail,
    Modifier.toggleable(on, role = Role.Switch, onValueChange = change),
    inset,
) { Switch(on, onCheckedChange = null) }

@Composable
private fun QualityRow(core: Core, stream: StreamChoice, network: StreamNetwork, ask: StreamAsk) {
    var menu by remember { mutableStateOf(false) }
    val choices = choices(stream, ask)
    Box {
        SettingRow(
            if (network == StreamNetwork.WIFI) "No Wi-Fi" else "Em dados móveis",
            choices.firstOrNull { it.first == ask }?.second.orEmpty(),
            Modifier.clickable(enabled = choices.size > 1) { menu = true },
        ) { Glyph(R.drawable.ic_chevron_down, null) }
        DropdownMenu(menu, { menu = false }) {
            for ((choice, name) in choices) {
                DropdownMenuItem(
                    text = {
                        val color = if (choice == ask) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                        Text(name, color = color)
                    },
                    onClick = {
                        menu = false
                        if (choice != ask) core.setStream(stream.kind, network, choice)
                    },
                )
            }
        }
    }
}

/** Everything a service can be asked for, by name. What is asked for now is always among it. */
private fun choices(stream: StreamChoice, now: StreamAsk): List<Pair<StreamAsk, String>> {
    if (!stream.converts) {
        return stream.offers.map {
            val name = when (it.level) {
                StreamLevel.HI_RES -> "Hi-Res"
                StreamLevel.LOSSLESS -> "Sem perdas"
                StreamLevel.HIGH -> "Alta"
                StreamLevel.NORMAL -> "Normal"
                StreamLevel.LOW -> "Baixa"
            }
            now.copy(level = it.level) to "$name · ${it.encoding.replace("up to", "até")}"
        }
    }
    val asks = listOf(now.copy(format = null, bitrate = null)) +
        conversions.flatMap { (format, rates) -> rates.map { now.copy(format = format, bitrate = it) } }
    return (if (now in asks) asks else asks + now).map { ask ->
        val rate = ask.bitrate?.let { "até $it kbps" }
        val format = ask.format?.name?.let { if (it == "OPUS") "Opus" else it }
        ask to if (format == null && rate == null) "Original"
        else listOfNotNull(format ?: "Formato do servidor", rate).joinToString(" · ")
    }
}

private val EqualizerSound.presetName
    get() = preset?.label ?: "Personalizada"

private val EqualizerPreset.label
    get() = when (this) {
        EqualizerPreset.FLAT -> "Neutra"
        EqualizerPreset.BASS_BOOST -> "Reforço de graves"
        EqualizerPreset.BASS_REDUCER -> "Redução de graves"
        EqualizerPreset.TREBLE_BOOST -> "Reforço de agudos"
        EqualizerPreset.VOCAL -> "Vocal"
        EqualizerPreset.ROCK -> "Rock"
        EqualizerPreset.POP -> "Pop"
        EqualizerPreset.JAZZ -> "Jazz"
        EqualizerPreset.CLASSICAL -> "Clássica"
        EqualizerPreset.ELECTRONIC -> "Eletrônica"
        EqualizerPreset.ACOUSTIC -> "Acústica"
        EqualizerPreset.LOUDNESS -> "Loudness"
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(core: Core, back: () -> Unit) {
    LaunchedEffect(Unit) { core.readSettings() }
    val sound by core.sound.collectAsState()
    val equalizer = sound.equalizer ?: return
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphButton(R.drawable.ic_back, "Voltar", onClick = back)
            Text("Equalizador", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Switch(
                equalizer.on, core::setEqualizer,
                Modifier.semantics { contentDescription = "Equalizador" },
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (preset in EqualizerPreset.entries) {
                        FilterChip(
                            equalizer.preset == preset, { core.playPreset(preset) },
                            label = { Text(preset.label) },
                        )
                    }
                    if (equalizer.drawn || equalizer.preset == null) {
                        FilterChip(
                            equalizer.preset == null, core::playDrawnCurve,
                            label = { Text("Personalizada") },
                        )
                    }
                }
                Response(equalizer)
                Row(Modifier.fillMaxWidth()) {
                    equalizer.gains.forEachIndexed { band, gain ->
                        Band(
                            bandNames.getOrElse(band) { "" }, gain.toFloat(), equalizer.on,
                            Modifier.weight(1f),
                        ) { value, settled -> core.drawBand(band, value.toDouble(), settled) }
                    }
                }
                val reach = core.toneReach
                Tone("Graves", equalizer.bass.toFloat(), reach) { value, settled ->
                    core.setTone(bass = value.toDouble(), settled = settled)
                }
                Tone("Agudos", equalizer.treble.toFloat(), reach) { value, settled ->
                    core.setTone(treble = value.toDouble(), settled = settled)
                }
                SwitchRow(
                    "Evitar distorção", "Reduz os picos que passariam do limite",
                    equalizer.limiter, core::setLimiter, inset = 0.dp,
                )
                TextButton(core::flatten) { Text("Zerar tudo") }
            }
        }
    }
}

/** The curve that is heard, from 20 Hz on the left to 20 kHz on the right. */
@Composable
private fun Response(equalizer: EqualizerSound) {
    val colors = MaterialTheme.colorScheme
    val line = if (equalizer.on) colors.primary else colors.outline
    val grid = colors.outlineVariant
    // Bass and treble lie over the bands, so the curve can go further than one of them.
    val span = maxOf(REACH, equalizer.response.maxOfOrNull { abs(it).toFloat() } ?: 0f)
    Canvas(
        Modifier.fillMaxWidth().height(120.dp)
            .semantics { contentDescription = "Curva do equalizador" },
    ) {
        for (part in 0..4) {
            val y = size.height * part / 4
            drawLine(grid, Offset(0f, y), Offset(size.width, y))
        }
        val last = (equalizer.response.size - 1).coerceAtLeast(1)
        val path = Path()
        equalizer.response.forEachIndexed { point, db ->
            val x = size.width * point / last
            val y = size.height / 2 * (1 - db.toFloat() / span)
            if (point == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** One band as an upright slider. */
@Composable
private fun Band(
    name: String,
    gain: Float,
    on: Boolean,
    modifier: Modifier,
    change: (gain: Float, settled: Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val lit = if (on) colors.primary else colors.outline
    val act by rememberUpdatedState(change)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(decibels(gain), style = MaterialTheme.typography.labelSmall)
        Canvas(
            Modifier.fillMaxWidth().height(200.dp).padding(vertical = 8.dp)
                .semantics {
                    contentDescription = "$name hertz".replace("k hertz", " quilohertz")
                    stateDescription = "${decibels(gain)} decibéis"
                    progressBarRangeInfo = ProgressBarRangeInfo(gain, -REACH..REACH)
                    setProgress { wanted ->
                        act(wanted.coerceIn(-REACH, REACH), true)
                        true
                    }
                }
                .pointerInput(Unit) {
                    fun at(y: Float): Float {
                        val raw = REACH * (1 - 2 * (y / size.height).coerceIn(0f, 1f))
                        // Half steps, which also make zero easy to find.
                        return (raw * 2).roundToInt() / 2f
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        var value = at(down.position.y)
                        act(value, false)
                        verticalDrag(down.id) {
                            it.consume()
                            value = at(it.position.y)
                            act(value, false)
                        }
                        act(value, true)
                    }
                },
        ) {
            val x = center.x
            val wide = 4.dp.toPx()
            val y = size.height / 2 * (1 - (gain / REACH).coerceIn(-1f, 1f))
            drawLine(colors.surfaceContainerHighest, Offset(x, 0f), Offset(x, size.height), wide, StrokeCap.Round)
            drawLine(lit, center, Offset(x, y), wide, StrokeCap.Round)
            val thumb = Size(20.dp.toPx(), 8.dp.toPx())
            drawRoundRect(
                lit,
                Offset(x - thumb.width / 2, y - thumb.height / 2),
                thumb,
                CornerRadius(thumb.height / 2),
            )
        }
        Text(name, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun Tone(name: String, value: Float, reach: Float, change: (Float, settled: Boolean) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The slider tells no value when it is let go.
        var last by remember { mutableStateOf(value) }
        Text(name, Modifier.weight(0.2f))
        Slider(
            value,
            {
                last = (it * 2).roundToInt() / 2f
                change(last, false)
            },
            Modifier.weight(0.65f).semantics { contentDescription = name },
            valueRange = -reach..reach,
            onValueChangeFinished = { change(last, true) },
        )
        Text("${decibels(value)} dB", Modifier.weight(0.15f).padding(start = 8.dp))
    }

private fun decibels(value: Float): String {
    val sign = if (value > 0) "+" else ""
    return if (value % 1f == 0f) "$sign${value.toInt()}" else "$sign%.1f".format(value)
}
