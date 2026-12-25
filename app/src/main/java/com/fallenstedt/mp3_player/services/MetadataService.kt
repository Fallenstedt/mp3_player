package com.fallenstedt.mp3_player.services

import android.content.Context
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.MetadataRetriever
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.util.concurrent.TimeUnit

/**
 * Reads the title, artist and album of a song.
 *
 * This uses two readers, because each one fails on files that the other can handle:
 * - Media3 decodes text with the encoding that the tag declares (Latin-1, UTF-16 or UTF-8), so a
 *   correct tag always comes out right. It cannot read ID3v1 tags, and it believes a tag that
 *   declares the wrong encoding.
 * - Android's MediaMetadataRetriever guesses the encoding instead. That rescues mislabelled tags,
 *   but it garbles some correct ones ("Don’t" can become "Donâ€™t").
 *
 * So Media3 goes first, and Android fills in whatever is missing or mislabelled.
 */
class MetadataService(private val context: Context) {

  /** The title is always set, using the file name if needed. Other fields are null when unknown. */
  fun getMetadata(file: File): MediaMetadata {
    val declared = readWithMedia3(file)
    val tags = when {
      declared.isMislabelled -> readWithAndroid(file).orElse(declared)
      declared.isComplete -> declared
      else -> declared.orElse(readWithAndroid(file))
    }

    return MediaMetadata.Builder()
      .setTitle(tags.title ?: file.nameWithoutExtension)
      .setArtist(tags.artist)
      .setAlbumTitle(tags.album)
      .setTrackNumber(tags.trackNumber)
      .build()
  }

  @OptIn(UnstableApi::class)
  private fun readWithMedia3(file: File): SongTags {
    try {
      val trackGroups = MetadataRetriever
        .retrieveMetadata(context, MediaItem.fromUri(file.toUri()))
        .get(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)

      val builder = MediaMetadata.Builder()
      for (groupIndex in 0 until trackGroups.length) {
        val entries = trackGroups[groupIndex].getFormat(0).metadata ?: continue
        // Later entries overwrite earlier ones. Go backwards so the first of any repeated tag wins.
        for (entryIndex in entries.length() - 1 downTo 0) {
          entries[entryIndex].populateMediaMetadata(builder)
        }
      }

      val metadata = builder.build()
      return SongTags.of(
        title = metadata.title,
        artist = metadata.artist,
        albumArtist = metadata.albumArtist,
        album = metadata.albumTitle,
        trackNumber = metadata.trackNumber
      )
    } catch (e: Exception) {
      Log.w(TAG, "Media3 could not read ${file.name}: $e")
      return SongTags()
    }
  }

  private fun readWithAndroid(file: File): SongTags {
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(context, file.toUri())

      return SongTags.of(
        title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE),
        artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
        albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
        album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
        trackNumber = parseTrackNumber(
          retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
        )
      )
    } catch (e: Exception) {
      Log.w(TAG, "Android could not read ${file.name}: $e")
      return SongTags()
    } finally {
      retriever.release()
    }
  }

  private companion object {
    const val TAG = "Mp3PlayerApp.MetadataService"
    const val READ_TIMEOUT_SECONDS = 5L
  }
}

internal data class SongTags(
  val title: String? = null,
  val artist: String? = null,
  val album: String? = null,
  val trackNumber: Int? = null
) {
  val isComplete = title != null && artist != null && album != null
  val isMislabelled = listOfNotNull(title, artist, album).any { looksMislabelled(it) }

  fun orElse(other: SongTags) = SongTags(
    title = title ?: other.title,
    artist = artist ?: other.artist,
    album = album ?: other.album,
    trackNumber = trackNumber ?: other.trackNumber
  )

  companion object {
    fun of(
      title: CharSequence?,
      artist: CharSequence?,
      albumArtist: CharSequence?,
      album: CharSequence?,
      trackNumber: Int?
    ) = SongTags(
      title = clean(title),
      artist = clean(artist) ?: clean(albumArtist),
      album = clean(album),
      trackNumber = trackNumber
    )

    /** Treats blank text as missing, so that it never hides a usable value from another source. */
    private fun clean(text: CharSequence?): String? {
      // Trim last: a misread "à" ends in a non-breaking space, which trimming would remove.
      return text?.let { undoMisreadUtf8(it.toString()) }?.trim()?.ifEmpty { null }
    }
  }
}

/** Track numbers are free text. "3" and "3/12" are both common, and some files have "A1". */
internal fun parseTrackNumber(text: String?): Int? =
  text?.substringBefore('/')?.trim()?.toIntOrNull()

/**
 * Some taggers store UTF-8 but label it Latin-1, so "Beyoncé" is read as "BeyoncÃ©". Genuine Latin-1
 * accents almost never form valid UTF-8, so if the bytes do, that is what happened.
 */
internal fun undoMisreadUtf8(text: String): String {
  val isUnicode = text.any { it.code > 0xFF }
  if (isUnicode) return text

  return try {
    val bytes = text.toByteArray(Charsets.ISO_8859_1)
    Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
  } catch (e: CharacterCodingException) {
    text
  }
}

private val LONG_ACCENT_RUN = Regex("[\u00A1-\u00FF]{4,}")

/**
 * True if the text was probably stored in a regional encoding but labelled as Latin-1, which old
 * taggers often did ("Кино" is read as "Êèíî"). Genuine Latin-1 names such as "Beyoncé" do not have
 * control characters or four accented letters in a row.
 *
 * A very short name can slip through, so check all the text in a file, not just one tag.
 */
internal fun looksMislabelled(text: String): Boolean =
  text.any { it in '\u0080'..'\u009F' } || LONG_ACCENT_RUN.containsMatchIn(text)
