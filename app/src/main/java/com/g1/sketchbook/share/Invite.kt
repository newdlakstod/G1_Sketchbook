package com.g1.sketchbook.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.ui.bounceClick

/** 초대 메시지 본문 — 받는 사람이 앱에서 무엇을 눌러야 하는지까지 한 번에 알 수 있게 한다. */
internal fun inviteMessage(bookName: String, code: String): String =
    "Daymory에서 '$bookName'에 같이 그려요!\n초대 코드: $code\n앱의 share 탭에서 열쇠 버튼을 누르고 코드를 입력하세요."

internal fun copyInviteCode(context: Context, code: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("초대 코드", code))
    // Android 13부터는 시스템이 복사됐다고 직접 알려준다.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, "초대 코드를 복사했어요", Toast.LENGTH_SHORT).show()
    }
}

internal fun sendInvite(context: Context, bookName: String, code: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, inviteMessage(bookName, code))
    context.startActivity(Intent.createChooser(send, "초대 보내기"))
}

/** 캔버스의 화면 설정 메뉴에서 여는 초대 창 — 상대가 이미 들어와 있어도 언제든 코드를 다시 볼 수 있다. */
@Composable
internal fun InviteDialog(bookName: String, code: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("초대하기") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    code, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp,
                    modifier = Modifier.bounceClick { copyInviteCode(context, code) }.padding(8.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text("코드를 누르면 복사돼요", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = { sendInvite(context, bookName, code); onDismiss() }) { Text("초대 보내기", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}
