package com.g1.sketchbook.sketchbook

import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext

internal const val SaveFailedText = "저장하지 못했어요. 기기의 저장 공간을 비워 주세요"

/** 그림을 파일로 쓰지 못했을 때의 안내. [asking]이면 나가려던 참이라 그림을 버리고 나갈지 묻는다. */
@Composable
internal fun SaveFailed(deck: PageDeck, asking: Boolean, onStay: () -> Unit, onLeave: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(deck.saveNotices) { if (deck.saveNotices > 0) Toast.makeText(context, SaveFailedText, Toast.LENGTH_LONG).show() }
    if (asking) AlertDialog(
        onDismissRequest = onStay,
        containerColor = MaterialTheme.colorScheme.background,
        title = { Text("그림을 저장하지 못했어요") },
        text = { Text("기기의 저장 공간이 꽉 찼을 수 있어요. 공간을 비우고 돌아오면 다시 저장해요. 지금 나가면 저장하지 못한 그림은 사라져요.") },
        confirmButton = { TextButton(onClick = onStay) { Text("계속 있기") } },
        dismissButton = { TextButton(onClick = onLeave) { Text("저장 안 하고 나가기", color = MaterialTheme.colorScheme.error) } },
    )
}
