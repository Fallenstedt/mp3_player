package com.fallenstedt.mp3_player.services

import androidx.media3.common.MediaMetadata
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.nio.charset.Charset

/** Writes small MP3 files byte by byte, so each test controls exactly what is in the tag. */
@RunWith(AndroidJUnit4::class)
class MetadataServiceTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val metadataService = MetadataService(context)

  @get:Rule
  val folder = TemporaryFolder(context.cacheDir)

  @Test
  fun trackNumberWithATotalDoesNotHideTheOtherTags() {
    val metadata = read(
      id3v2("TIT2" to latin1("Back Again"), "TPE1" to latin1("Dilated Peoples"), "TALB" to latin1("20/20"), "TRCK" to latin1("2/13")) + SILENCE
    )

    assertTags(metadata, "Back Again", "Dilated Peoples", "20/20")
    assertEquals(2, metadata.trackNumber)
  }

  @Test
  fun unusableTrackNumberDoesNotHideTheOtherTags() {
    val metadata = read(
      id3v2("TIT2" to latin1("Back Again"), "TPE1" to latin1("Dilated Peoples"), "TALB" to latin1("20/20"), "TRCK" to latin1("A1")) + SILENCE
    )

    assertTags(metadata, "Back Again", "Dilated Peoples", "20/20")
    assertNull(metadata.trackNumber)
  }

  @Test
  fun readsEveryUnicodeEncodingThatId3Allows() {
    val encodings = mapOf(1 to Charsets.UTF_16, 2 to Charsets.UTF_16BE, 3 to Charsets.UTF_8)

    encodings.forEach { (id, charset) ->
      val metadata = read(
        id3v2(
          "TIT2" to text(id, "Don’t Hurt Yourself", charset),
          "TPE1" to text(id, "Beyoncé", charset),
          "TALB" to text(id, "レモネード", charset)
        ) + SILENCE
      )

      assertTags(metadata, "Don’t Hurt Yourself", "Beyoncé", "レモネード")
    }
  }

  @Test
  fun readsAccentsInLatin1() {
    val metadata = read(
      id3v2("TIT2" to latin1("Jóga"), "TPE1" to latin1("Björk"), "TALB" to latin1("Homogenic")) + SILENCE
    )

    assertTags(metadata, "Jóga", "Björk", "Homogenic")
  }

  @Test
  fun rescuesTextThatIsLabelledAsLatin1ButIsNot() {
    val cyrillic = Charset.forName("windows-1251")
    val metadata = read(
      id3v2(
        "TIT2" to text(0, "Группа крови", cyrillic),
        "TPE1" to text(0, "Кино", cyrillic),
        "TALB" to text(0, "Группа крови", cyrillic)
      ) + SILENCE
    )

    assertTags(metadata, "Группа крови", "Кино", "Группа крови")
  }

  @Test
  fun readsOldId3v1Tags() {
    val metadata = read(SILENCE + id3v1("Back Again", "Dilated Peoples", "20/20"))

    assertTags(metadata, "Back Again", "Dilated Peoples", "20/20")
  }

  @Test
  fun firstOfARepeatedTagWins() {
    val metadata = read(
      id3v2("TIT2" to latin1("Back Again"), "TIT2" to latin1("Old Title"), "TPE1" to latin1("Dilated Peoples"), "TALB" to latin1("20/20")) + SILENCE
    )

    assertTags(metadata, "Back Again", "Dilated Peoples", "20/20")
  }

  @Test
  fun fallsBackToTheFileNameWithoutTags() {
    assertTags(read(SILENCE), "02-Back Again", null, null)
  }

  @Test
  fun fallsBackToTheFileNameWhenTheFileIsNotAudio() {
    assertTags(read("this is not music".toByteArray()), "02-Back Again", null, null)
    assertTags(read(ByteArray(0)), "02-Back Again", null, null)
  }

  private fun read(contents: ByteArray): MediaMetadata {
    val file = folder.newFolder().resolve("02-Back Again.mp3")
    file.writeBytes(contents)
    return metadataService.getMetadata(file)
  }

  private fun assertTags(metadata: MediaMetadata, title: String, artist: String?, album: String?) {
    assertEquals(title, metadata.title)
    assertEquals(artist, metadata.artist)
    assertEquals(album, metadata.albumTitle)
  }

  private fun latin1(value: String) = text(0, value, Charsets.ISO_8859_1)

  private fun text(encodingId: Int, value: String, charset: Charset) =
    byteArrayOf(encodingId.toByte()) + value.toByteArray(charset)

  /** Sizes are one byte here, so keep each frame and the whole tag under 128 bytes. */
  private fun id3v2(vararg frames: Pair<String, ByteArray>): ByteArray {
    val body = frames.fold(ByteArray(0)) { bytes, (id, content) ->
      check(content.size < 128)
      bytes + id.toByteArray() + byteArrayOf(0, 0, 0, content.size.toByte(), 0, 0) + content
    }
    check(body.size < 128)
    return "ID3".toByteArray() + byteArrayOf(4, 0, 0, 0, 0, 0, body.size.toByte()) + body
  }

  private fun id3v1(title: String, artist: String, album: String): ByteArray {
    val fields = listOf(title, artist, album).fold("TAG".toByteArray()) { bytes, value ->
      bytes + value.toByteArray(Charsets.ISO_8859_1).copyOf(30)
    }
    return fields.copyOf(128)
  }

  private companion object {
    /** Twenty silent 128 kbps MP3 frames, enough to be recognised as audio. */
    val SILENCE = ByteArray(417 * 20).also { bytes ->
      for (frame in bytes.indices step 417) {
        byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0).copyInto(bytes, frame)
      }
    }
  }
}
