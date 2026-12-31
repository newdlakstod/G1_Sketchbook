package com.g1.sketchbook.diary.export

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.g1.sketchbook.diary.CalendarBackButton
import com.g1.sketchbook.ui.GallerySave
import com.g1.sketchbook.ui.LocalSavedPhotos
import com.g1.sketchbook.ui.SavedPhotos
import com.g1.sketchbook.ui.announceSave
import com.g1.sketchbook.ui.saveImage
import com.g1.sketchbook.ui.savedPhotoImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 내보내기 저장 처리: 백그라운드에서 만들어 저장하고, 성공했을 때만 화면을 닫는다. 실패하면 그대로 남아
 *  다시 시도할 수 있다. */
internal class Exporter(private val ctx: Context, private val scope: CoroutineScope, private val photos: SavedPhotos?, private val onSaved: () -> Unit) {
    var saving by mutableStateOf(false)
        private set

    fun save(name: String, date: String? = null, render: () -> Bitmap) {
        if (saving) return
        saving = true
        scope.launch {
            // runCatching은 메모리 부족(OutOfMemoryError)도 잡는다.
            val (result, photo) = withContext(Dispatchers.IO) {
                runCatching {
                    val image = render()
                    val saved = saveImage(ctx, image, name)
                    saved to (if (saved.ok) savedPhotoImage(image) else null)
                }.getOrElse { GallerySave(false, "저장 실패") to null }
            }
            saving = false
            announceSave(ctx, photos, result, photo, date)
            if (result.ok) onSaved()
        }
    }
}

@Composable
internal fun rememberExporter(onSaved: () -> Unit): Exporter {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onSaved)
    val photos = LocalSavedPhotos.current
    return remember(ctx, scope, photos) { Exporter(ctx, scope, photos) { done() } }
}

/** 내보내기 화면 공통 틀: 뒤로, 제목, 저장. 저장하는 동안에는 뒤로와 저장을 막는다. */
@Composable
internal fun ExportScaffold(
    title: String, saving: Boolean, canSave: Boolean, onBack: () -> Unit, onSave: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler { if (!saving) onBack() }
    // Surface가 터치를 막아 아래에 깔린 일기 화면은 눌리지 않는다.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                CalendarBackButton({ if (!saving) onBack() }, Modifier.align(Alignment.CenterStart))
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.Center))
                Button(onClick = onSave, enabled = canSave && !saving, modifier = Modifier.align(Alignment.CenterEnd).height(40.dp)) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("저장")
                }
            }
            content()
        }
    }
}

/** 세로 화면은 미리보기 아래에, 가로 화면은 오른쪽에 조작 버튼을 둔다. */
@Composable
internal fun ColumnScope.ExportBody(preview: @Composable () -> Unit, controls: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { preview() }
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally, content = controls,
                )
            }
        } else {
            Column(
                Modifier.fillMaxSize().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp), contentAlignment = Alignment.Center) { preview() }
                controls()
            }
        }
    }
}

/** "날짜 넣기" 같은 켜고 끄는 알약 모양 스위치. 글자를 눌러도 바뀐다. */
@Composable
internal fun SwitchPill(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surface) {
        Row(
            Modifier.clip(CircleShape).toggleable(checked, role = Role.Switch, onValueChange = onChange)
                .height(44.dp).padding(start = 18.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Switch(checked, onCheckedChange = null)
        }
    }
}
