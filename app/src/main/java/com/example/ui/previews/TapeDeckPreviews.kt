package com.example.ui.previews

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.data.db.TrackEntity
import com.example.playback.PlaybackProgress
import com.example.playback.RepeatModeState
import com.example.playback.SleepTimerOption
import com.example.playback.SleepTimerState
import com.example.ui.components.CassetteDeckVisual
import com.example.ui.components.CenterAudioLevelWindow
import com.example.ui.components.EmptyCassetteIllustration
import com.example.ui.components.MixtapeSpineStack
import com.example.ui.components.TransportControls
import com.example.ui.components.frostedPanelSurface
import com.example.ui.screens.CassetteTrackRow
import com.example.ui.theme.CassetteFinishes
import com.example.ui.theme.DeckRadii
import com.example.ui.theme.TapeDeckTheme
import com.example.ui.theme.contrastSafeAccent
import com.example.ui.theme.deckPalette
import kotlinx.coroutines.flow.MutableStateFlow

private fun previewTrack(
    id: Long,
    title: String,
    artist: String,
    colorHex: Long,
    durationMs: Long = 228_000L
) = TrackEntity(
    id = id,
    uriString = "content://preview/$id",
    title = title,
    artist = artist,
    album = "Tape Archive",
    durationMs = durationMs,
    cassetteColorHex = colorHex
)

@Preview(name = "Cassette Finishes — Dark & Light Shells", showBackground = true, widthDp = 380)
@Composable
private fun PreviewCassetteFinishes() {
    val progressFlow = remember {
        MutableStateFlow(PlaybackProgress(positionMs = 94_000L, durationMs = 228_000L))
    }
    val finishes = listOf(
        Triple(1L, "Midnight Signal (Amber)", CassetteFinishes.Amber.colorHex),
        Triple(2L, "Ceramics 1964 (Ivory)", CassetteFinishes.Ivory.colorHex),
        Triple(3L, "Sunlit Studio (Mustard Gold)", CassetteFinishes.Ochre.colorHex),
        Triple(4L, "Cobalt Chrome Session", CassetteFinishes.Cobalt.colorHex)
    )
    TapeDeckTheme(songColor = Color(CassetteFinishes.Amber.colorHex)) {
        Column(
            modifier = Modifier
                .background(deckPalette.background)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            finishes.forEach { (id, label, hex) ->
                CassetteDeckVisual(
                    track = previewTrack(id, label, "Braun / TE Analog Unit", hex),
                    isPlaying = id == 1L,
                    progressFlow = progressFlow,
                    onChangeColorClick = {}
                )
            }
        }
    }
}

@Preview(name = "Level Meter — Dark", showBackground = true, widthDp = 240)
@Composable
private fun PreviewLevelMeter() {
    Box(modifier = Modifier.padding(12.dp)) {
        TapeDeckTheme(songColor = Color(CassetteFinishes.Amber.colorHex)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(deckPalette.surface, RoundedCornerShape(DeckRadii.Card))
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                CenterAudioLevelWindow(
                    isPlaying = true,
                    accentColor = Color(CassetteFinishes.Amber.colorHex),
                    modifier = Modifier
                        .width(120.dp)
                        .height(68.dp)
                )
            }
        }
    }
}

@Preview(name = "Controls & Rotary Knob — Dark", showBackground = true, widthDp = 380)
@Composable
private fun PreviewTransportAndKnobDark() {
    val progressFlow = remember {
        MutableStateFlow(PlaybackProgress(positionMs = 112_000L, durationMs = 240_000L))
    }
    TapeDeckTheme(songColor = Color(CassetteFinishes.Amber.colorHex)) {
        Box(
            modifier = Modifier
                .background(deckPalette.background)
                .padding(16.dp)
        ) {
            TransportControls(
                isPlaying = true,
                progressFlow = progressFlow,
                repeatMode = RepeatModeState.ALL,
                shuffleEnabled = true,
                sleepTimer = SleepTimerState(SleepTimerOption.MIN_30, 1_540_000L),
                playbackVolume = 0.72f,
                isMuted = false,
                accentColor = Color(CassetteFinishes.Amber.colorHex),
                onTogglePlayPause = {},
                onSkipPrevious = {},
                onSkipNext = {},
                onSeekTo = {},
                onCycleRepeat = {},
                onToggleShuffle = {},
                onSleepTimerClick = {},
                onVolumeChange = {},
                onToggleMute = {}
            )
        }
    }
}

@Preview(name = "Library Rows, Mixtape Card & Empty Illustration — Dark", showBackground = true, widthDp = 380)
@Composable
private fun PreviewLibraryAndMixtapesDark() {
    TapeDeckTheme(songColor = Color(CassetteFinishes.Amber.colorHex)) {
        PreviewLibraryAndMixtapesContent()
    }
}

@Composable
private fun PreviewLibraryAndMixtapesContent() {
    val palette = deckPalette
    val safePrimary = contrastSafeAccent(MaterialTheme.colorScheme.primary, palette.isLight)
    val trackA = previewTrack(1L, "Side A — Late Analog Jam", "K. Rams Quartet", CassetteFinishes.Amber.colorHex, 245_000L)
    val trackB = previewTrack(2L, "Warm Bias Calibration", "Stockholm Tape Lab", CassetteFinishes.Cobalt.colorHex, 198_000L)

    Column(
        modifier = Modifier
            .background(palette.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CassetteTrackRow(
            track = trackA,
            isActive = true,
            isPlaying = true,
            onPlay = {},
            onEnqueueNext = {},
            onAddToQueue = {},
            onAddToPlaylist = {},
            onChangeColor = {},
            onDelete = {}
        )
        CassetteTrackRow(
            track = trackB,
            isActive = false,
            isPlaying = false,
            onPlay = {},
            onEnqueueNext = {},
            onAddToQueue = {},
            onAddToPlaylist = {},
            onChangeColor = {},
            onDelete = {}
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .frostedPanelSurface(
                    shape = RoundedCornerShape(DeckRadii.CardLarge),
                    topColor = palette.surfaceElevated,
                    bottomColor = palette.surface,
                    alpha = 0.82f,
                    borderColor = safePrimary.copy(alpha = 0.35f)
                )
                .padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MixtapeSpineStack(
                trackColors = listOf(
                    Color(CassetteFinishes.Amber.colorHex),
                    Color(CassetteFinishes.Cobalt.colorHex),
                    Color(CassetteFinishes.Olive.colorHex),
                    Color(CassetteFinishes.Crimson.colorHex)
                ),
                fallbackAccent = safePrimary
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Studio Test Reels",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary
                )
                Text(
                    text = "4 TAPES  •  14:22",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.inkSecondary
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyCassetteIllustration(accentColor = safePrimary)
        }
    }
}
