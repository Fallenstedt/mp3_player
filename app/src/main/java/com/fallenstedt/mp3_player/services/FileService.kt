package com.fallenstedt.mp3_player.services

import android.os.Environment
import android.util.Log
import java.io.File

class FileService {
    // What ExoPlayer can play. Album folders often hold other files too, such as cover.jpg.
    private val audioExtensions = setOf(
        "mp3", "m4a", "m4b", "mp4", "aac", "flac", "ogg", "oga", "opus",
        "wav", "mka", "webm", "amr", "3gp"
    )

    private fun isAudioFile(file: File): Boolean {
        return file.isFile && file.extension.lowercase() in audioExtensions
    }

    private fun getFilesInternal(directory: File, filter: (File) -> Boolean): List<File> {
        val musicFiles = mutableListOf<File>()
        if (directory.exists() && directory.isDirectory) {
            val files = directory.listFiles()
            files?.forEach { file ->
                if (filter(file)) {
                    Log.d(
                        "Mp3PlayerApp.FileService",
                        "loading file ${file.name}, isDirectory ${file.isDirectory}"
                    )
                    musicFiles.add(file)
                }
            }
        }
        return musicFiles.sortedBy { file -> file.name }
    }

    fun getFiles(directory: File): List<File> {
        return getFilesInternal(directory) { file ->
            !file.name.startsWith(".") && (file.isDirectory || isAudioFile(file))
        }
    }

    fun getMusicFilesInDirectory(directory: File): List<File> {
        return getFilesInternal(directory) { file -> !file.name.startsWith(".") && isAudioFile(file) }
    }

    fun getRootMusicDirectory(): File {
        return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    }
}