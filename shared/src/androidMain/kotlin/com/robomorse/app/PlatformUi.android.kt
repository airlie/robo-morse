package com.robomorse.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
actual fun rememberPermission(permission: AppPermission, onResult: (Boolean) -> Unit): PermissionRequest {
    val context = LocalContext.current
    // Notifications need asking only from Android 13; before that they are allowed.
    val name = when (permission) {
        AppPermission.NOTIFICATIONS -> if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null
        AppPermission.MICROPHONE -> Manifest.permission.RECORD_AUDIO
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return PermissionRequest(
        granted = { name == null || ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED },
        request = { if (name == null) onResult(true) else launcher.launch(name) },
    )
}

@Composable
actual fun rememberTextFilePicker(onText: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull()
            }
            onText(text)
        }
    }
    return { launcher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
}

@Composable
actual fun rememberToast(): (String) -> Unit {
    val context = LocalContext.current
    return { message -> Toast.makeText(context, message, Toast.LENGTH_SHORT).show() }
}

@Composable
actual fun KeepScreenOn(on: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}
