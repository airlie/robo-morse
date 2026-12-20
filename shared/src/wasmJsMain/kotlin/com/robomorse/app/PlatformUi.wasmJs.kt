package com.robomorse.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.browser.document
import org.w3c.dom.HTMLInputElement
import org.w3c.files.FileReader
import org.w3c.files.get

/** The browser asks for the microphone itself when listening starts; notifications aren't used. */
@Composable
actual fun rememberPermission(permission: AppPermission, onResult: (Boolean) -> Unit): PermissionRequest =
    remember(permission) { PermissionRequest(granted = { true }, request = { onResult(true) }) }

@Composable
actual fun rememberTextFilePicker(onText: (String?) -> Unit): () -> Unit = {
    val input = document.createElement("input") as HTMLInputElement
    input.type = "file"
    input.accept = ".json,application/json,text/plain"
    input.onchange = {
        val file = input.files?.get(0)
        if (file != null) {
            val reader = FileReader()
            reader.onload = { onText(reader.result?.toString()) }
            reader.onerror = { onText(null) }
            reader.readAsText(file)
        }
    }
    input.click()
}

/** The louder-tone button shows its state, so the web app needs no toast. */
@Composable
actual fun rememberToast(): (String) -> Unit = remember { { _: String -> } }

/** Browsers keep the screen on only through the Wake Lock API, which not all have; left to the device's own setting. */
@Composable
actual fun KeepScreenOn(on: Boolean) = Unit
