package com.fallenstedt.mp3_player.ui.viewmodel

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Opens the app while the playback service already has a playlist, on its second song. */
@RunWith(AndroidJUnit4::class)
class MediaControllerViewModelTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val context = instrumentation.targetContext
  private val viewModel = MediaControllerViewModel()

  private lateinit var player: ExoPlayer
  private lateinit var session: MediaSession
  private lateinit var controller: MediaController

  @Before
  fun openAppDuringPlayback() {
    instrumentation.runOnMainSync {
      player = ExoPlayer.Builder(context).build()
      player.setMediaItems(listOf(song("Ebonics"), song("Deadly Combination"), song("8 Iz Enuff")), 1, 0)
      session = MediaSession.Builder(context, player).setId("MediaControllerViewModelTest").build()
    }
    controller = MediaController.Builder(context, session.token).buildAsync().get(10, TimeUnit.SECONDS)
    instrumentation.runOnMainSync { viewModel.setMediaController(controller) }
  }

  @After
  fun release() {
    instrumentation.runOnMainSync {
      controller.release()
      session.release()
      player.release()
    }
  }

  @Test
  fun showsThePlaylistThatIsAlreadyPlaying() {
    val state = viewModel.uiState.value

    assertEquals(listOf("Ebonics", "Deadly Combination", "8 Iz Enuff"), state.playlist.map { it.text })
    assertEquals("Deadly Combination", state.currentTitle)
    assertEquals("Big L", state.currentArtist)
    assertEquals("Big L Classics", state.currentAlbum)
    assertEquals(listOf(false, true, false), state.playlist.map { it.emphasize })
  }

  @Test
  fun keepsFollowingPlayback() {
    instrumentation.runOnMainSync {
      player.play()
      player.pause()
      player.seekToNextMediaItem()
    }

    val state = runBlocking {
      withTimeout(5_000) { viewModel.uiState.first { it.currentTitle == "8 Iz Enuff" } }
    }
    assertEquals(listOf(false, false, true), state.playlist.map { it.emphasize })
  }

  /** The player is never prepared, so these files do not have to exist and nothing is heard. */
  private fun song(title: String) = MediaItem.Builder()
    .setUri("file:///$title.mp3")
    .setMediaMetadata(
      MediaMetadata.Builder().setTitle(title).setArtist("Big L").setAlbumTitle("Big L Classics").build()
    )
    .build()
}
