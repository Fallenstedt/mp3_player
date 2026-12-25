package com.fallenstedt.mp3_player.services

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FileServiceTest {
  private val fileService = FileService()

  @get:Rule
  val folder = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

  @Before
  fun createAlbum() {
    folder.newFolder("Bonus Disc")
    listOf("01 - Song.mp3", "02 - Song.FLAC", "cover.jpg", ".hidden.mp3").forEach { folder.newFile(it) }
  }

  @Test
  fun browsingShowsFoldersAndAudio() {
    assertEquals(
      listOf("01 - Song.mp3", "02 - Song.FLAC", "Bonus Disc"),
      fileService.getFiles(folder.root).map { it.name }
    )
  }

  @Test
  fun playlistsOnlyContainAudio() {
    assertEquals(
      listOf("01 - Song.mp3", "02 - Song.FLAC"),
      fileService.getMusicFilesInDirectory(folder.root).map { it.name }
    )
  }
}
