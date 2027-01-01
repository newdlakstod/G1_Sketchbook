package com.g1.sketchbook.sketchbook

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.g1.sketchbook.brush.BrushView
import com.g1.sketchbook.data.Coalescer
import com.g1.sketchbook.data.LatestWriter
import com.g1.sketchbook.data.PageLayers
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 펼친 페이지와 그 그림의 저장·불러오기. 개인 스케치북과 공유 스케치북이 같이 쓴다.
 *
 * 그림이 바뀌면([keep]) 손이 잠깐 쉴 때 한 번만 사본을 [unsaved]에 두고 뒤에서 파일로 쓴다. 앞의 저장이 끝나기 전에는 새 사본을 만들지
 * 않으므로 빠르게 그려도 사본이 쌓이지 않는다. 페이지를 넘길 때는 바로 사본을 떠 두고 파일 쓰기를 기다리지 않으며,
 * 되돌아온 페이지가 아직 저장 중이면 파일 대신 그 사본을 펼친다. 새 그림이 펼쳐질 때까지는 그리기와 저장이 모두 멈추므로
 * ([BrushView.pageLoading]) 다른 페이지의 그림이 섞이거나 빈 그림으로 덮이지 않는다.
 * 계정 백업은 더 느긋하게 모아, 사본을 들고 기다리지 않고 저장된 파일을 읽어 한 장씩 올린다.
 */
internal class PageDeck(
    private val repo: SketchbookRepository, private val bookId: String, start: Int, val count: Int, private val scope: CoroutineScope,
    private val view: () -> BrushView?,
    /** 저장된 페이지를 계정에 백업한다. 뒤에서 한 장씩 불린다. */
    private val upload: ((Int, Bitmap, turn: Int?) -> Unit)? = null,
    /** 지금 페이지를 떠나기 직전. 캔버스에는 아직 이 페이지의 그림이 있다. */
    private val onLeave: () -> Unit = {},
    /** 넘긴 페이지의 그림이 펼쳐졌다. */
    private val onShown: () -> Unit = {},
) {
    var page by mutableIntStateOf(start.coerceIn(0, count - 1)); private set
    /** 제스처로 넘기려 한 횟수. 쪽수 표시를 띄우는 데 쓴다. */
    var turns by mutableIntStateOf(0); private set
    /** 아직 파일에 못 쓴 그림과 그린 방향. 레이어는 바뀐 그림만 들어 있다. */
    private class Kept(val bmp: Bitmap?, val turn: Int?, val layers: PageLayers? = null)
    private val unsaved = ConcurrentHashMap<Int, Kept>()
    private val changed = ConcurrentHashMap.newKeySet<Int>()
    private val writing = AtomicInteger()
    private var loading: Job? = null

    private val saver = Coalescer(scope, 500, 4000, { writing.get() > 0 || view()?.drawing == true }, ::copyAndWrite)
    private val uploader = Coalescer(scope, 6000, 60_000, { writing.get() > 0 || view()?.drawing == true }, ::uploadChanged)

    private fun key(p: Int) = "$bookId/$p"

    fun turn(step: Int) { turns++; go(page + step) }

    fun go(p: Int) {
        if (p == page || p !in 0 until count) return
        val v = view() ?: return
        if (!v.pageLoading) {
            v.holdPage()   // 긋던 선은 여기서 지금 페이지에 마무리된다
            saver.now()
            onLeave()
        }
        val step = p - page
        page = p
        loading?.cancel()
        loading = scope.launch {
            val kept = unsaved[p]?.takeIf { it.layers == null } ?: withContext(Dispatchers.IO) { stored(p) }
            v.loadContent(kept.bmp, kept.turn, kept.layers)
            v.slideIn(step)
            onShown()
        }
    }

    /** 저장된 쪽. 레이어가 있는 그림을 아직 쓰는 중이면 마저 쓰고 읽는다. */
    private fun stored(p: Int): Kept {
        writer.exclusive { unsaved[p]?.let { write(p, it) } }
        return Kept(repo.loadPage(bookId, p), repo.pageTurn(bookId, p), repo.loadLayers(bookId, p)?.loaded())
    }

    /** 지금 페이지의 그림이 바뀌었다. */
    fun keep() { if (view()?.pageLoading == false) saver.request() }

    private fun copyAndWrite() {
        val p = page
        val v = view() ?: return
        val whole = v.exportContent() ?: return
        // 앞의 저장이 아직 안 끝났으면 그때 바뀐 레이어도 이어받아야 빠지지 않는다.
        val before = unsaved[p]?.layers
        val kept = Kept(whole, v.drawnTurn, v.takeLayers()?.let { now -> PageLayers(now.infos, now.active) { now.picture(it) ?: before?.picture?.invoke(it) } })
        unsaved[p] = kept
        val ticket = writer.ticket(key(p))
        writing.incrementAndGet()
        // 화면을 나가도 끝까지 저장한다.
        scope.launch(Dispatchers.IO + NonCancellable) {
            try { writer.write(key(p), ticket) { write(p, kept) } } finally { writing.decrementAndGet() }
        }
        if (upload != null) uploader.request()
    }

    private fun write(p: Int, kept: Kept) {
        kept.bmp?.let { repo.savePage(bookId, p, it, kept.turn, kept.layers) }
        changed.add(p)
        unsaved.remove(p, kept)
    }

    private fun uploadChanged() {
        val send = upload ?: return
        scope.launch(Dispatchers.IO + NonCancellable) {
            uploads.exclusive {
                for (p in changed.toList()) if (changed.remove(p)) repo.loadPage(bookId, p)?.let { send(p, it, repo.pageTurn(bookId, p)); it.recycle() }
            }
        }
    }

    /** 바뀐 그림이 모두 파일에 쓰일 때까지 기다린다(화면은 멈추지 않는다). 나가거나 파일을 읽는 화면을 열기 전에 부른다. */
    suspend fun settle() {
        saver.now()
        withContext(Dispatchers.IO) { writer.exclusive { unsaved.toList().forEach { (p, kept) -> write(p, kept) } } }
    }

    /** 나가기 전: 저장을 마치고 밀린 백업을 시작한다. */
    suspend fun finish() { settle(); uploader.cancel(); uploadChanged() }

    /** 앱이 뒤로 갔다. 언제 꺼질지 모르니 미루던 저장을 바로 시작한다. */
    fun onStop() { if (view()?.pageLoading == false) saver.now() }

    /** [move]로 파일 순서를 바꾼다. 옛 번호로 저장·백업을 기다리던 것은 먼저 쓰고 무효로 해 엉뚱한 자리에 덮이지 않게 한다. */
    fun reorder(order: List<Int>, move: () -> Unit) {
        saver.now()
        writer.exclusive {
            unsaved.toList().forEach { (p, kept) -> write(p, kept) }
            order.indices.forEach { writer.ticket(key(it)) }
            changed.clear()
            move()
        }
        val p = order.indexOf(page)
        if (p == -1 || p == page) return
        page = p
        loading?.cancel()
        view()?.loadContent(repo.loadPage(bookId, p), repo.pageTurn(bookId, p), repo.loadLayers(bookId, p)?.loaded())
    }

    private companion object {
        val writer = LatestWriter()
        /** 백업은 한 번에 한 장씩. 느려도 파일 저장이 기다리지 않게 따로 줄을 세운다. */
        val uploads = LatestWriter()
    }
}
