package app.videohook.ui

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.videohook.R
import app.videohook.Subtitles
import app.videohook.data.Choices
import app.videohook.data.KeptQueue
import app.videohook.data.Preset
import app.videohook.data.Sound
import app.videohook.engine.CaptionTrack
import app.videohook.player.Choosable
import app.videohook.player.Crossfade
import app.videohook.player.Film
import app.videohook.player.NowPlaying
import app.videohook.player.SleepPlan
import app.videohook.player.SleepTimer
import app.videohook.tv.TvView
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay

/** What the player's screen shows besides the song itself. */
data class PlayerExtras(
    val sleep: SleepPlan? = null,
    /** What is left of the timer, in milliseconds. */
    val sleepLeft: (SleepPlan) -> Long? = { null },
    val sound: Sound = Sound(),
    val choices: Choices = Choices(),
    /** What was played before the queue of now. */
    val queues: List<KeptQueue> = emptyList(),
    val subtitles: Subtitles.State = Subtitles.State(),
    /** What the file itself has to choose from. */
    val film: Film = Film(),
    /** How many times as loud as the file says. */
    val louder: Float = 1f,
    /** The TVs around, and the one that plays instead of this phone. */
    val tv: TvView = TvView(),
    /** Whether this phone can show the video in a small window. */
    val canFloat: Boolean = false,
)

private enum class Part(val title: Int) {
    ALL(R.string.more), SLEEP(R.string.sleep), SOUND(R.string.sound), AUDIO(R.string.audio_options), LANGUAGE(R.string.sound_language), CAPTIONS(R.string.captions), SPEED(R.string.speed_label)
}

/** The rarely used settings of the player, so that the screen itself stays quiet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSheet(now: NowPlaying, extras: PlayerExtras, actions: PlayerActions, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { More(now, extras, actions, onClose) }
}

@Composable
fun More(now: NowPlaying, extras: PlayerExtras, actions: PlayerActions, onClose: () -> Unit) {
    var part by rememberSaveable { mutableStateOf(Part.ALL) }
    val back = { part = Part.ALL }
    // What only this phone can do is of no use while a TV plays.
    val here = extras.tv.on == null
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (part != Part.ALL) {
            Row(Modifier.column().padding(horizontal = 20.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Action(R.drawable.ic_back, R.string.back, Modifier.offset(x = (-12).dp), onClick = back)
                Text(stringResource(part.title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            }
        }
        when (part) {
            Part.ALL -> {
                Choice(R.drawable.ic_timer, R.string.sleep, sleepText(extras)) { part = Part.SLEEP }
                if (here) {
                    Choice(R.drawable.ic_equalizer, R.string.sound, soundText(extras.sound)) { part = Part.SOUND }
                    Choice(R.drawable.ic_sliders, R.string.audio_options, audioText(extras)) { part = Part.AUDIO }
                }
                if (here && extras.film.sounds.size > 1) {
                    Choice(R.drawable.ic_voice, R.string.sound_language, extras.film.sounds.run { firstOrNull { it.chosen }?.let { trackText(it, indexOf(it)) } }) { part = Part.LANGUAGE }
                }
                if (here) Choice(R.drawable.ic_speed, R.string.speed_label, speedText(now.speed)) { part = Part.SPEED }
                if (now.shape != null || extras.subtitles.page != null) {
                    Choice(R.drawable.ic_captions, R.string.captions, captionsText(extras)) {
                        if (extras.subtitles.page != null) actions.onLookForCaptions()
                        part = Part.CAPTIONS
                    }
                }
                if (here) {
                    Choice(R.drawable.ic_loop, R.string.loop, if (extras.film.loop == null) null else stringResource(R.string.toggle_on)) {
                        onClose()
                        if (extras.film.loop == null) actions.film.onLoopFrom() else actions.film.onLoopOff()
                    }
                }
                if (extras.canFloat && now.shape != null) {
                    Choice(R.drawable.ic_floating, R.string.floating, null) {
                        onClose()
                        actions.onFloat()
                    }
                }
                if (now.page == null && now.shape != null) {
                    Choice(R.drawable.ic_editor, R.string.edit, null) {
                        onClose()
                        actions.onEdit(now.track)
                    }
                }
                if (now.page == null) {
                    Choice(R.drawable.ic_cut, R.string.cut, null) {
                        onClose()
                        actions.onCut(now.track)
                    }
                }
            }

            Part.SLEEP -> Sleep(extras.sleep, actions, onClose)
            Part.SOUND -> SoundPart(extras.sound, actions.onSound)
            Part.AUDIO -> {
                Louder(extras.louder, actions.film.onLouder)
                AudioOptions(extras.choices, actions.onChoices)
            }

            Part.LANGUAGE -> Column(Modifier.selectableGroup()) {
                extras.film.sounds.forEachIndexed { index, sound ->
                    Option(trackText(sound, index), sound.chosen) {
                        onClose()
                        actions.film.onSoundLanguage(sound.id)
                    }
                }
            }

            Part.CAPTIONS -> CaptionChoices(extras, actions, onClose)
            Part.SPEED -> Column(Modifier.selectableGroup()) {
                speeds.forEach { speed ->
                    Option(speedText(speed), speed == now.speed) {
                        onClose()
                        actions.onSpeed(speed)
                    }
                }
            }
        }
    }
}

private val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** The marks keep the letter behind the number in Arabic too. */
private fun speedText(value: Float) = "\u2066${if (value % 1f == 0f) value.toInt().toString() else value.toString()}x\u2069"

@Composable
private fun Choice(icon: Int, name: Int, value: String?, onClick: () -> Unit) {
    Row(
        Modifier.column().clickable(onClick = onClick).heightIn(min = 56.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(name), style = MaterialTheme.typography.bodyMedium)
        Text(
            value.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Option(name: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.column().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RadioMark(selected)
        Text(name, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun sleepText(extras: PlayerExtras): String {
    val left by produceState<Long?>(extras.sleep?.let(extras.sleepLeft), extras.sleep) {
        while (extras.sleep != null) {
            value = extras.sleepLeft(extras.sleep)
            delay(1_000)
        }
        value = null
    }
    val rest = left
    return when {
        extras.sleep == null -> stringResource(R.string.toggle_off)
        extras.sleep is SleepPlan.Songs -> songsLeftText(extras.sleep.left)
        rest == null -> ""
        else -> stringResource(R.string.sleep_left, "\u2068${timeText(((rest + 999) / 1000).toInt())}\u2069")
    }
}

@Composable
private fun songsLeftText(count: Int) =
    if (count == 1) stringResource(R.string.sleep_end) else LocalResources.current.getQuantityString(R.plurals.sleep_count, count, count.toString())

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Sleep(plan: SleepPlan?, actions: PlayerActions, onClose: () -> Unit) {
    val resources = LocalResources.current
    var clock by rememberSaveable { mutableStateOf(false) }
    fun pick(action: () -> Unit) {
        onClose()
        action()
    }

    @Composable
    fun part(name: Int, chips: @Composable () -> Unit) {
        Text(
            stringResource(name), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.column().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
        )
        FlowRow(Modifier.column().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
    part(R.string.sleep_time) {
        SleepTimer.MINUTES.forEach { minutes ->
            Choice(resources.getQuantityString(R.plurals.minutes_count, minutes, minutes.toString()), false) { pick { actions.onSleepAfter(minutes) } }
        }
        Choice(stringResource(R.string.sleep_clock), false) { clock = true }
    }
    part(R.string.sleep_songs) {
        SleepTimer.SONGS.forEach { count -> Choice(songsLeftText(count), plan == SleepPlan.Songs(count)) { pick { actions.onSleepAfterSongs(count) } } }
    }
    Text(
        stringResource(R.string.sleep_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.column().padding(horizontal = 20.dp, vertical = 12.dp),
    )
    if (plan != null) {
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Plain(stringResource(R.string.sleep_off), strong = true) { pick(actions.onSleepOff) }
    }
    if (clock) {
        ClockDialog(onClose = { clock = false }) { hour, minute ->
            clock = false
            pick { actions.onSleepAt(hour, minute) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClockDialog(onClose: () -> Unit, onPick: (hour: Int, minute: Int) -> Unit) {
    val now = remember { Calendar.getInstance() }
    val state = rememberTimePickerState(now[Calendar.HOUR_OF_DAY], now[Calendar.MINUTE], is24Hour = DateFormat.is24HourFormat(LocalContext.current))
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.sleep_clock), style = MaterialTheme.typography.titleMedium) },
        text = { TimePicker(state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour, state.minute) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Which of the options are on, for the line that leads to them. */
@Composable
private fun audioText(extras: PlayerExtras): String = listOfNotNull(
    R.string.crossfade.takeIf { extras.choices.crossfade > 0 }, R.string.even_loudness.takeIf { extras.choices.evenLoudness }, R.string.skip_silence.takeIf { extras.choices.skipSilence },
).map { stringResource(it) }.plus(listOfNotNull(percentText(extras.louder).takeIf { extras.louder > 1 })).joinToString("، ").ifEmpty { stringResource(R.string.toggle_off) }

/** The marks keep the sign on the right side of the number in Arabic too. */
private fun percentText(factor: Float) = "\u2066${Math.round(factor * 100)}%\u2069"

@Composable
private fun Louder(factor: Float, onLouder: (Float) -> Unit) {
    Column(Modifier.column().padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.louder), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.louder_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(
        Modifier.column().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { LOUDER.forEach { choice -> Choice(percentText(choice), Math.round(factor * 100) == Math.round(choice * 100)) { onLouder(choice) } } }
}

private val LOUDER = listOf(1f, 1.25f, 1.5f, 1.75f, 2f)

/** How one song follows another, and how loud. The same choices are on the settings page. */
@Composable
fun AudioOptions(choices: Choices, onChoices: (Choices) -> Unit) {
    Column(Modifier.column().padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.crossfade), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.crossfade_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(
        Modifier.column().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Crossfade.CHOICES.forEach { seconds -> Choice(crossfadeText(seconds), seconds == choices.crossfade) { onChoices(choices.copy(crossfade = seconds)) } }
    }
    SwitchRow(R.string.even_loudness, R.string.even_loudness_hint, choices.evenLoudness, { onChoices(choices.copy(evenLoudness = it)) }, Modifier.column(), sides = 20.dp)
    SwitchRow(R.string.skip_silence, R.string.skip_silence_hint, choices.skipSilence, { onChoices(choices.copy(skipSilence = it)) }, Modifier.column(), sides = 20.dp)
}

@Composable
fun crossfadeText(seconds: Int): String = if (seconds == 0) stringResource(R.string.toggle_off) else stringResource(R.string.seconds_short, seconds.toString())

@Composable
private fun Plain(text: String, strong: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.column().clickable(onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterStart) {
        Text(
            text, style = MaterialTheme.typography.bodyMedium,
            color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val presets = mapOf(
    Preset.FLAT to R.string.sound_flat, Preset.BASS to R.string.sound_bass, Preset.VOICE to R.string.sound_voice,
    Preset.CLEAR to R.string.sound_clear, Preset.DANCE to R.string.sound_dance, Preset.CALM to R.string.sound_calm,
)

@Composable
private fun soundText(sound: Sound) =
    stringResource(if (!sound.on) R.string.toggle_off else sound.preset?.let(presets::getValue) ?: R.string.sound_own)

@Composable
private fun SoundPart(sound: Sound, onSound: (Sound) -> Unit) {
    Row(
        Modifier.column().toggleable(sound.on, role = Role.Switch) { onSound(sound.copy(on = it)) }.heightIn(min = 52.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(if (sound.on) R.string.toggle_on else R.string.toggle_off), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(sound.on, onCheckedChange = null)
    }
    // Choosing something turns it on, so nothing needs to be locked.
    Column(Modifier.column().alpha(if (sound.on) 1f else 0.55f)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { (preset, name) ->
                Chip(stringResource(name), sound.on && sound.preset == preset) { onSound(sound.copy(on = true, levels = preset.levels)) }
            }
        }
        Sound.BANDS.forEachIndexed { band, hertz ->
            val name = if (hertz < 1000) stringResource(R.string.hertz, "$hertz") else stringResource(R.string.kilohertz, String.format(Locale.US, "%.1f", hertz / 1000f).removeSuffix(".0"))
            val level = sound.levels[band]
            Level(name, String.format(Locale.US, "%+d", level).replace("+0", "0"), level.toFloat(), -Sound.MOST.toFloat()..Sound.MOST.toFloat()) { new ->
                onSound(sound.copy(on = true, levels = sound.levels.toMutableList().also { it[band] = Math.round(new) }))
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Level(stringResource(R.string.sound_boost), "${sound.bass}%", sound.bass.toFloat(), 0f..100f) { onSound(sound.copy(on = true, bass = Math.round(it))) }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape, color = if (selected) colors.primary else colors.secondaryContainer,
        contentColor = if (selected) colors.onPrimary else colors.onSurface,
        modifier = Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick),
    ) { Text(text, Modifier.padding(horizontal = 16.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge) }
}

/** More is always to the right, as on real devices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Level(name: String, value: String, level: Float, range: ClosedFloatingPointRange<Float>, onLevel: (Float) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, modifier = Modifier.width(92.dp))
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Slider(
                level, onLevel, Modifier.weight(1f).height(40.dp).semantics {
                    contentDescription = name
                    stateDescription = value
                },
                valueRange = range,
                thumb = { Box(Modifier.size(16.dp).background(colors.primary, CircleShape)) },
                track = { state ->
                    fun share(value: Float) = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                    // Starts where nothing is changed, which can be in the middle.
                    val from = share(minOf(0f, state.value))
                    val to = share(maxOf(0f, state.value))
                    Canvas(Modifier.fillMaxWidth().height(3.dp)) {
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(colors.outlineVariant, cornerRadius = round)
                        drawRoundRect(colors.primary, Offset(size.width * from, 0f), Size(size.width * (to - from), size.height), round)
                    }
                },
            )
            Text(value, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.width(44.dp))
        }
    }
}

/** In the language of the app. */
@Composable
private fun captionText(track: CaptionTrack): String {
    val locale = LocalConfiguration.current.locales[0]
    val name = Locale.forLanguageTag(track.code).getDisplayName(locale).ifBlank { track.code }.replaceFirstChar { it.titlecase(locale) }
    return if (track.machine) stringResource(R.string.captions_machine, name) else name
}

/** What the file calls a language, or else its place among the others. */
@Composable
private fun trackText(track: Choosable, index: Int): String {
    val locale = LocalConfiguration.current.locales[0]
    val language = track.language?.let { code -> Locale.forLanguageTag(code).getDisplayName(locale).ifBlank { code }.replaceFirstChar { it.titlecase(locale) } }
    // The names in files are written by anybody.
    return facts(language, track.name?.takeIf { it != language }, if (track.channels >= 6) "\u20665.1\u2069" else null).ifEmpty { stringResource(R.string.track_unnamed, (index + 1).toString()) }
}

@Composable
private fun captionsText(extras: PlayerExtras): String {
    val subtitles = extras.subtitles
    return subtitles.file ?: subtitles.chosen?.let { captionText(it) } ?: extras.film.words.run { firstOrNull { it.chosen }?.let { trackText(it, indexOf(it)) } } ?: stringResource(R.string.captions_off)
}

/** Subtitles from the video itself, from a file, and from its site. */
@Composable
private fun CaptionChoices(extras: PlayerExtras, actions: PlayerActions, onClose: () -> Unit) {
    val state = extras.subtitles
    val words = extras.film.words
    val own = state.chosen == null && state.file == null
    // Stays open until they are there, since that can fail.
    var waiting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.looking) {
        if (waiting && !state.looking && state.chosen != null && !state.failed) onClose()
        waiting = state.looking
    }

    @Composable
    fun part(name: Int) = SectionTitle(stringResource(name), Modifier.column().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp))

    Column(Modifier.selectableGroup()) {
        Option(stringResource(R.string.captions_off), own && words.none { it.chosen }) {
            actions.film.onWords(null)
            actions.onCaptions(null)
            onClose()
        }
        state.file?.let { Option(it, true) { } }
        if (words.isNotEmpty()) part(R.string.captions_inside)
        words.forEachIndexed { index, track ->
            Option(trackText(track, index), own && track.chosen) {
                actions.onCaptions(null)
                actions.film.onWords(track.id)
                onClose()
            }
        }
        if (state.page != null) {
            val tracks = state.tracks
            part(R.string.captions_site)
            when {
                tracks == null && state.looking -> Box(Modifier.column().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp) }
                tracks == null -> {
                    Note(R.string.captions_failed, wrong = true)
                    Plain(stringResource(R.string.retry), strong = true, onClick = actions.onLookForCaptions)
                }

                tracks.isEmpty() -> Note(R.string.captions_none)
                else -> {
                    if (state.failed) Note(R.string.captions_failed, wrong = true)
                    tracks.forEach { track ->
                        Option(captionText(track), track == state.chosen) {
                            actions.film.onWords(null)
                            actions.onCaptions(track)
                        }
                    }
                }
            }
        }
    }
    Plain(stringResource(R.string.captions_file), strong = true) {
        onClose()
        actions.film.onCaptionFile()
    }
    // What is written into the video itself can't come at any other time.
    if (state.cues.isNotEmpty()) {
        Timing(R.string.captions_earlier, R.string.captions_later, state.delayMs, Modifier.column().padding(horizontal = 8.dp), actions.film.onCaptionDelay)
    }
    part(R.string.captions_size)
    Row(
        Modifier.column().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { CAPTION_SIZES.forEach { size -> Choice(percentText(size), size == extras.choices.captionSize) { actions.onChoices(extras.choices.copy(captionSize = size)) } } }
}

private val CAPTION_SIZES = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)

@Composable
private fun Note(text: Int, wrong: Boolean = false) = Text(
    stringResource(text), style = MaterialTheme.typography.bodySmall, color = if (wrong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.column().padding(horizontal = 20.dp, vertical = 8.dp),
)
