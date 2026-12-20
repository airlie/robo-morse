package com.robomorse.app.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Writes [json] (all practice data) to a file in the app's cache and returns a share sheet
 * for it. Nothing is sent anywhere unless the learner picks an app to send it with.
 */
suspend fun practiceDataShareIntent(context: Context, json: String, fileName: String): Intent = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // keep only the latest export
    val file = File(dir, fileName).apply { writeText(json) }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "application/json"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Robo Morse practice data")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    Intent.createChooser(send, "Share practice data").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
