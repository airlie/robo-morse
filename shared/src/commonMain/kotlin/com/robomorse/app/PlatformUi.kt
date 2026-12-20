package com.robomorse.app

import androidx.compose.runtime.Composable

/** A permission: whether it's granted now, and a way to ask for it (the answer goes to the callback). */
class PermissionRequest(val granted: () -> Boolean, val request: () -> Unit)

@Composable
expect fun rememberPermission(permission: AppPermission, onResult: (Boolean) -> Unit): PermissionRequest

/** Lets the learner pick a text file; [onText] gets its contents, or null if it couldn't be read. */
@Composable
expect fun rememberTextFilePicker(onText: (String?) -> Unit): () -> Unit

/** A brief message that goes away by itself, where the platform has one. */
@Composable
expect fun rememberToast(): (String) -> Unit

/** Keeps the screen from turning off while [on] (hands-free practice). */
@Composable
expect fun KeepScreenOn(on: Boolean)
