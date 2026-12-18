package com.sebxcode.vibely.data

import androidx.compose.runtime.Composable

internal const val ACCOUNT_EXPORT_FILENAME = "Vibely-donnees.json"

internal enum class AccountExportResult { SAVED, CANCELLED, FAILED }

@Composable
internal expect fun rememberAccountExportSaver(
    onResult: (AccountExportResult) -> Unit,
): (ByteArray) -> Unit
