package com.sebxcode.vibely.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable fun AppDialog(title: String,onDismiss: ()->Unit,content: @Composable ColumnScope.()->Unit) {
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding(),contentAlignment=Alignment.Center) {
            val compact=maxWidth<600.dp
            Surface(Modifier.widthIn(max=540.dp).fillMaxWidth(if(compact) 1f else .94f)
                .heightIn(max=maxHeight*(if(compact) 1f else .94f)),
                shape=RoundedCornerShape(if(compact) 0.dp else 24.dp),color=MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(if(compact) 16.dp else 24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                        IconAction("close",t("Fermer","Close"),onDismiss)
                    }
                    Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(16.dp)) {content()}
                }
            }
        }
    }
}

