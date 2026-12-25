package com.fallenstedt.mp3_player.services

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SongTagsTest {
  @Test
  fun parsesTrackNumbersWithAndWithoutATotal() {
    assertEquals(3, parseTrackNumber("3"))
    assertEquals(3, parseTrackNumber("03"))
    assertEquals(3, parseTrackNumber("3/13"))
    assertEquals(3, parseTrackNumber(" 3 / 13 "))
  }

  @Test
  fun unusableTrackNumbersAreNull() {
    listOf(null, "", "A1", "/13", "99999999999").forEach {
      assertNull("track number: $it", parseTrackNumber(it))
    }
  }

  @Test
  fun blankTagsCountAsMissing() {
    val tags = SongTags.of(title = "", artist = " ", albumArtist = "Dilated Peoples", album = "\n", trackNumber = null)

    assertEquals(SongTags(artist = "Dilated Peoples"), tags)
  }

  @Test
  fun genuineNamesAreLeftAlone() {
    listOf(
      "Dilated Peoples", "Beyoncé", "Sigur Rós", "Mötley Crüe", "Queensrÿche", "Émilie Simon", "Één",
      "¿Dónde están los ladrones?", "Humppakäräjät", "þýðing", "The Blueprint²", "»Spaß«",
      "Don’t Hurt Yourself", "Łąka", "Кино", "坂本九"
    ).forEach {
      assertFalse(it, looksMislabelled(it))
      assertEquals(it, undoMisreadUtf8(it))
    }
  }

  @Test
  fun repairsUtf8ThatIsLabelledAsLatin1() {
    val tags = misread(title = "Voilà", artist = "Die Ärzte", album = "レモネード", actualEncoding = "UTF-8")

    assertEquals(SongTags("Voilà", "Die Ärzte", "レモネード"), tags)
    assertFalse(tags.isMislabelled)
  }

  @Test
  fun detectsRegionalEncodingsThatAreLabelledAsLatin1() {
    listOf(
      misread("Don’t Hurt Yourself", "Beyoncé", "Lemonade", "windows-1252"),
      misread("Что такое осень", "ДДТ", "Актриса Весна", "windows-1251"),
      misread("上を向いて歩こう", "坂本九", "メモリアルベスト", "Shift_JIS"),
      misread("青花瓷", "周杰倫", "我很忙", "Big5"),
      misread("난 알아요", "서태지와 아이들", "서태지와 아이들", "EUC-KR")
    ).forEach {
      assertTrue("$it", it.isMislabelled)
    }
  }

  private fun misread(title: String, artist: String, album: String, actualEncoding: String): SongTags {
    fun String.misread() = String(toByteArray(Charset.forName(actualEncoding)), Charsets.ISO_8859_1)
    return SongTags.of(title.misread(), artist.misread(), albumArtist = null, album.misread(), trackNumber = null)
  }
}
