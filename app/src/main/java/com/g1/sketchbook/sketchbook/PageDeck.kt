package com.g1.sketchbook.sketchbook

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.g1.sketchbook.brush.BrushView
import com.g1.sketchbook.data.LatestWriter
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 펼친 페이지와 그 그림의 저장·불러오기. 개인 스케치북과 공유 스케치북이 같이 쓴다.
 *
 * 그림이 바뀔 때마다 [keep]이 사본을 [unsaved]에 두고 뒤에서 파일로 쓴다. 페이지를 넘길 때는 파일 쓰기를 기다리지 않고,
 * 되돌아온 페이지가 아직 저장 중이면 파일 대신 그 사본을 펼친다. 새 그림이 펼쳐질 때까지는 그리기와 저장이 모두 멈추므로
 * ([BrushView.pageLoading]) 빠르게 여러 장을 넘겨도 다른 페이지의 그림이 섞이거나 빈 그림으로 덮이지 않는다.
 */
internal class PageDeck(
    private val repo: SketchbookRepository, private val bookId: String, start: Int, val count: Int, private val scope: CoroutineScope,
    private val view: () -> BrushView?,
    /** 파일로 쓴 다음 할 일(계정 백업). 뒤에서 불린다. */
    private val afterSave: (Int, Bitmap) -> Unit = { _, _ -> },
    /** 넘긴 페이지의 그림이 펼쳐졌다. */
    private val onShown: () -> Unit = {},
) {
    var page by mutableIntStateOf(start.coerceIn(0, count - 1)); private set
    /** 제스처로 넘기려 한 횟수. 쪽수 표시를 띄우는 데 쓴다. */
    var turns by mutableIntStateOf(0); private set
    private val unsaved = ConcurrentHashMap<Int, Bitmap>()
    private var loading: Job? = null

    private fun key(p: Int) = "$bookId/$p"

    fun turn(step: Int) { turns++; go(page + step) }

    fun go(p: Int) {
        if (p == page || p !in 0 until count) return
        val v = view() ?: return
        v.holdPage()   // 긋던 선은 여기서 지금 페이지에 저장된다
        val step = p - page
        page = p
        loading?.cancel()
        loading = scope.launch {
            val bmp = unsaved[p] ?: withContext(Dispatchers.IO) { repo.loadPage(bookId, p) }
            v.loadContent(bmp)
            v.slideIn(step)
            onShown()
        }
    }

    /** 지금 페이지의 그림이 바뀌었다. 화면을 나가도 끝까지 저장한다. */
    fun keep() {
        val v = view() ?: return
        if (v.pageLoading) return
        val p = page
        val bmp = v.exportContent() ?: return
        unsaved[p] = bmp
        val ticket = writer.ticket(key(p))
        val backup = backups.ticket(key(p))
        scope.launch(Dispatchers.IO + NonCancellable) {
            if (writer.write(key(p), ticket) { repo.savePage(bookId, p, bmp); unsaved.remove(p, bmp) }) backups.write(key(p), backup) { afterSave(p, bmp) }
        }
    }

    /** 아직 파일로 쓰지 못한 그림을 바로 쓴다. 나가거나 페이지 목록·읽기 모드처럼 파일을 읽는 화면을 열기 전에 부른다. */
    fun flush() = writer.exclusive { unsaved.forEach { (p, bmp) -> repo.savePage(bookId, p, bmp) } }

    /** [move]로 파일 순서를 바꾼다. 옛 번호로 저장을 기다리던 그림은 먼저 쓰고 무효로 해 엉뚱한 자리에 덮이지 않게 한다. */
    fun reorder(order: List<Int>, move: () -> Unit) {
        writer.exclusive {
            flush()
            unsaved.clear()
            order.indices.forEach { writer.ticket(key(it)); backups.ticket(key(it)) }
            move()
        }
        val p = order.indexOf(page)
        if (p == -1 || p == page) return
        page = p
        loading?.cancel()
        view()?.loadContent(repo.loadPage(bookId, p))
    }

    private companion object {
        val writer = LatestWriter()
        /** 백업은 느릴 수 있어 파일 저장([flush] 포함)이 기다리지 않게 따로 줄을 세운다. */
        val backups = LatestWriter()
    }
}
