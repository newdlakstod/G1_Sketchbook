package com.g1.sketchbook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 저장 창의 한 칸(아이콘 + 이름). */
class SaveOption(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** 저장 버튼을 누르면 아래에서 올라오는 "이미지로 저장" 창 — 일기와 스케치북이 같이 쓴다.
 *  바깥을 누르거나 아래로 밀면 닫힌다. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveSheet(options: List<SaveOption>, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) { SaveOptions(options) }
}

/** 저장 창 내용 — 선택지를 한 줄에 놓는다. 이름까지 포함한 칸 전체가 눌린다. Preview에서도 그대로 쓴다. */
@Composable
internal fun SaveOptions(options: List<SaveOption>) {
    val color = MaterialTheme.colorScheme.onBackground
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 20.dp)) {
        Text("이미지로 저장", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color,
            modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
        Row(Modifier.fillMaxWidth()) {
            options.forEach { option ->
                Column(
                    Modifier.weight(1f).bounceClick(onClick = option.onClick).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(option.icon, null, tint = color, modifier = Modifier.size(36.dp))
                    Text(option.label, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, color = color)
                }
            }
        }
    }
}
