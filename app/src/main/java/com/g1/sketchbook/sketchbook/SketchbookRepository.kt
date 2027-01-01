package com.g1.sketchbook.sketchbook

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import com.g1.sketchbook.data.MAX_LAYERS
import com.g1.sketchbook.data.PageLayers
import com.g1.sketchbook.data.layerText
import com.g1.sketchbook.data.readLayerText
import com.g1.sketchbook.data.readTurn
import com.g1.sketchbook.data.turnMark
import com.g1.sketchbook.data.upright
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/** A canvas size option. Paper sizes are millimetres; device sizes are pixels. */
data class CanvasSize(val key: String, val label: String, val w: Int, val h: Int) {
    val ratio: Float get() = w.toFloat() / h.toFloat()
    val isPaper: Boolean get() = key == "a5" || key == "a4" || key == "a3"
    /** Actual canvas resolution: paper mm -> px at [dpi]; devices are already px. */
    fun pxW(dpi: Int = 200): Int = if (isPaper) Math.round(w / 25.4 * dpi).toInt() else w
    fun pxH(dpi: Int = 200): Int = if (isPaper) Math.round(h / 25.4 * dpi).toInt() else h
}

/** A paper background option (maps to a drawable by [key] in the UI layer). */
data class Background(val key: String, val label: String)

object Catalog {
    val sizes = listOf(
        CanvasSize("a5", "A5", 148, 210),
        CanvasSize("a4", "A4", 210, 297),
        CanvasSize("a3", "A3", 297, 420),
        CanvasSize("desktop", "데스크톱", 1920, 1080),
        CanvasSize("mobile", "모바일", 390, 844),
        CanvasSize("tablet", "태블릿", 810, 1080),
    )
    val backgrounds = listOf(
        Background("watercolor", "수채화용지"),
        Background("drawing", "도화지"),
        Background("canvas", "캔버스면"),
        Background("recycled", "재생지"),
        Background("kraft", "크라프트지"),
    )
    fun size(key: String) = sizes.firstOrNull { it.key == key } ?: sizes[1]
}

data class Sketchbook(
    val id: String,
    val name: String,
    val sizeKey: String,
    val bgKey: String,
    val createdAt: Long,
    val pageCount: Int,
    val fav: Boolean = false,
    val shared: Boolean = false,   // a "draw together" book, grouped separately
    val code: String? = null,      // invite/session code for shared books
    val coverColor: Long? = null,  // custom solid cover colour (ARGB); null = default yellow
    /** 표지 이미지 파일이 바뀔 때마다 올라간다 — id는 그대로라 LaunchedEffect(book.id)만으론 새
     *  파일을 다시 읽어오지 않으므로, 이 값을 키에 함께 넣어 캐시를 무효화한다. */
    val coverVersion: Int = 0,
    /** 메타(이름/즐겨찾기/표지색/표지버전)가 마지막으로 바뀐 시각 — 구글 계정 백업 동기화의
     *  last-write-wins 비교에 쓰인다. 새로 만들 때(create)는 기본값(호출 시점)이 곧 맞는 값이라
     *  따로 안 넘겨도 된다. */
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val size get() = Catalog.size(sizeKey)
    /** "2026.08.16" — shown under cover thumbnails (home carousel, sketchbook list). */
    val dateLabel: String get() = java.text.SimpleDateFormat(
        "yyyy.MM.dd",
        java.util.Locale.getDefault(),
    ).format(java.util.Date(createdAt))
}

const val MAX_PAGES = 15

/**
 * Local-first persistence for personal sketchbooks: metadata in SharedPreferences (JSON), page
 * images as PNG files under filesDir/sketchbooks/{id}/page_{i}.png.
 */
class SketchbookRepository(context: Context, uid: String? = null) {
    private val storage = com.g1.sketchbook.data.AccountStorage.of(context, uid)

    init {
        // 은퇴한 벡터 모드의 데이터는 계정별 저장이 생기기 전 위치에만 있을 수 있다.
        if (storage.isLegacy) LegacyVectorCleanup(context).run()
    }

    private val prefs = storage.prefs("g1_sketchbooks")
    private val root = File(storage.filesDir, "sketchbooks").apply { mkdirs() }

    fun list(): List<Sketchbook> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Sketchbook(o.getString("id"), o.getString("name"), o.getString("size"),
                    o.getString("bg"), o.optLong("createdAt"), o.optInt("pages", 1), o.optBoolean("fav", false),
                    o.optBoolean("shared", false), o.optString("code", "").ifBlank { null },
                    o.optLong("coverColor", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE },
                    coverVersion = o.optInt("coverVer", 0),
                    updatedAt = o.optLong("updatedAt", o.optLong("createdAt")))
            }.sortedWith(compareByDescending<Sketchbook> { it.fav }.thenByDescending { it.createdAt })
        }.getOrDefault(emptyList())
    }

    fun get(id: String) = list().firstOrNull { it.id == id }

    fun create(
        name: String, sizeKey: String, bgKey: String, shared: Boolean = false, code: String? = null,
    ): Sketchbook {
        val fallback = if (shared) "공유 스케치북" else "우리 스케치북"
        // A sketchbook is a fixed MAX_PAGES-page notebook from the start (like a physical one) —
        // pages aren't added/removed later, just navigated. Blank pages are lazy (no file until drawn on).
        val sb = Sketchbook(newId(), name.ifBlank { fallback }, sizeKey, bgKey, System.currentTimeMillis(), MAX_PAGES,
            fav = false, shared = shared, code = code)
        save(list() + sb)
        File(root, sb.id).mkdirs()
        return sb
    }

    fun toggleFav(id: String) {
        save(list().map { if (it.id == id) it.copy(fav = !it.fav, updatedAt = System.currentTimeMillis()) else it })
    }

    /** 이 기기에서 마지막으로 본 페이지 — 다시 열 때 그 쪽부터 보여준다. 기기마다 다른 게 자연스러워
     *  클라우드 백업에는 올리지 않고, 책의 updatedAt도 건드리지 않는다(2026-12-31). */
    fun lastPage(id: String): Int = prefs.getInt(LAST_PAGE_PREFIX + id, 0)
    fun setLastPage(id: String, page: Int) { prefs.edit().putInt(LAST_PAGE_PREFIX + id, page).apply() }

    /** 표지 길게 눌러 수정하기 — 이름만 바꾼다(사이즈·종이 재질은 이미 그려둔 페이지에 쓰이므로 제외). */
    fun rename(id: String, name: String) {
        save(list().map { if (it.id == id) it.copy(name = name.ifBlank { it.name }, updatedAt = System.currentTimeMillis()) else it })
    }

    fun delete(id: String) {
        save(list().filter { it.id != id })
        prefs.edit().remove(LAST_PAGE_PREFIX + id).apply()
        File(root, id).deleteRecursively()
    }

    /** [book]을 그대로 넣는다(같은 id가 있으면 교체, 없으면 추가) — [create]와 달리 새 id를 만들지
     *  않는다. 구글 계정 백업에서 다른 기기가 만든 스케치북을 복원할 때 씀 — 클라우드의 id를
     *  그대로 로컬 id로 써야 다음 동기화 때도 같은 항목으로 계속 매칭된다. */
    fun upsert(book: Sketchbook) {
        val current = list()
        val next = if (current.any { it.id == book.id }) current.map { if (it.id == book.id) book else it } else current + book
        save(next)
        File(root, book.id).mkdirs()
    }

    fun pageFile(id: String, index: Int): File {
        val dir = File(root, id).apply { mkdirs() }
        return File(dir, "page_$index.png")
    }

    fun loadPage(id: String, index: Int): Bitmap? {
        val f = pageFile(id, index)
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    /** 이 쪽을 그린 방향([com.g1.sketchbook.data.readTurn]). 아직 안 그린 쪽은 null. [loadPage]는 돌리지 않은 그림을 준다. */
    fun pageTurn(id: String, index: Int): Int? = pageFile(id, index).takeIf { it.exists() }?.let { readTurn(it) }

    /** Downsampled page image for the page-list panel — cheap to decode 15 of at once. 그린 방향대로 바로 세운다([upright]). */
    fun loadPageThumb(id: String, index: Int, reqPx: Int = 160, upright: Boolean = true): Bitmap? {
        val f = pageFile(id, index); if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqPx) sample *= 2
        val page = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
        return if (upright) page?.upright(readTurn(f)) else page
    }

    /** [bmp]는 모든 레이어를 합친 그림이라 레이어를 모르는 화면(목록, 읽기모드, 표지)은 이것만 읽는다. [layers]가 null이면 레이어가 없는
     *  쪽이 되어, 전에 저장한 레이어별 그림은 지운다(다른 기기에서 고친 그림을 받아 온 때도 그렇다). */
    fun savePage(id: String, index: Int, bmp: Bitmap, turn: Int?, layers: PageLayers? = null) {
        if (layers != null) saveLayers(id, index, layers)
        writeWhole(pageFile(id, index)) { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out).also { out.write(turnMark(turn)) } }
        if (layers == null) layerDir(id, index).deleteRecursively()
    }

    /** 다 쓴 다음에 이름을 바꿔 끼운다. 저장하는 도중에 읽거나 앱이 꺼져도 반쯤 쓰인 그림이 남지 않는다. */
    private fun writeWhole(file: File, write: (FileOutputStream) -> Boolean) {
        val tmp = File.createTempFile("page_", ".tmp", file.parentFile)
        try {
            if (FileOutputStream(tmp).use(write) && !tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
        } finally { tmp.delete() }
    }

    /** 레이어가 있는 쪽만 갖는 폴더. 레이어마다 그림 한 장과, 순서와 설정을 적은 글 하나. */
    private fun layerDir(id: String, index: Int) = File(File(root, id), "page_${index}_layers")
    private fun layerFile(dir: File, layer: Int) = File(dir, "$layer.png")

    private fun saveLayers(id: String, index: Int, layers: PageLayers) {
        val dir = layerDir(id, index).apply { mkdirs() }
        for (l in layers.infos) layers.picture(l.id)?.let { bmp -> writeWhole(layerFile(dir, l.id)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        writeWhole(File(dir, LAYER_TEXT)) { it.write(layerText(layers.infos, layers.active).toByteArray()); true }
        // 설정이 가리키지 않게 된 다음에 지운다.
        for (n in 1..MAX_LAYERS) if (layers.infos.none { it.id == n }) layerFile(dir, n).delete()
    }

    /** 이 쪽의 레이어들. 그림은 [PageLayers.picture]를 부를 때 한 장씩 읽는다. 레이어가 없는 쪽은 null. */
    fun loadLayers(id: String, index: Int): PageLayers? {
        val dir = layerDir(id, index)
        val (infos, active) = runCatching { readLayerText(File(dir, LAYER_TEXT).readText()) }.getOrNull() ?: return null
        return PageLayers(infos, active) { n -> BitmapFactory.decodeFile(layerFile(dir, n).absolutePath) }
    }

    /** 페이지 파일이 마지막으로 저장된 시각 — 파일시스템 mtime을 그대로 씀(별도 타임스탐프 저장 불
     *  필요). 안 그려진 페이지는 0을 반환한다(파일이 없으면 File.lastModified()는 0). */
    fun pageUpdatedAt(id: String, index: Int): Long = pageFile(id, index).lastModified()

    /** PULL로 받아 저장한 페이지에 **원격 타임스탬프**를 다시 찍는다 — 안 그러면 방금 저장한 mtime이
     *  "지금"이라 항상 원격보다 최신으로 보여서, 다음 동기화가 곧바로 그걸 되밀어 올린다(핑퐁). */
    fun setPageUpdatedAt(id: String, index: Int, timestamp: Long) { pageFile(id, index).setLastModified(timestamp) }

    /** 페이지 순서 바꾸기(길게 눌러 드래그) — [order]\[새 위치\] = 그 자리에 와야 할 예전 인덱스.
     *  파일을 직접 맞바꿔서 반영하므로 다른 코드는 그대로 인덱스로 읽기만 하면 된다. 중간에 원본을
     *  덮어쓰지 않도록 전부 임시파일로 옮긴 뒤 최종 위치에 다시 쓴다. */
    fun applyPageOrder(id: String, order: List<Int>) {
        val dir = File(root, id).apply { mkdirs() }
        val temps = order.mapIndexed { newIndex, oldIndex ->
            val src = pageFile(id, oldIndex)
            if (!src.exists()) null else File(dir, "reorder_tmp_$newIndex.png").also { if (!src.renameTo(it)) src.copyTo(it, overwrite = true) }
        }
        // 레이어 폴더도 같은 순서로 옮긴다.
        val folders = order.mapIndexed { newIndex, oldIndex -> File(dir, "reorder_layers_$newIndex").takeIf { layerDir(id, oldIndex).renameTo(it) } }
        folders.forEachIndexed { newIndex, f -> f?.renameTo(layerDir(id, newIndex)) }
        for (i in order.indices) pageFile(id, i).delete()
        temps.forEachIndexed { newIndex, tmp -> tmp?.let {
            val file = pageFile(id, newIndex)
            if (!it.renameTo(file)) { it.copyTo(file, overwrite = true); it.delete() }
            // 자리를 옮긴 것도 바뀐 것이라, 다른 기기가 새 순서를 받아 가게 지금 시각을 찍는다.
            file.setLastModified(System.currentTimeMillis())
        } }
    }

    /** 표지 디자인용 갤러리 이미지 — 페이지 그림과 별개로 book 폴더에 한 장만 둔다(없으면 기본색 표지). */
    private fun coverFile(id: String): File {
        val dir = File(root, id).apply { mkdirs() }
        return File(dir, "cover.jpg")
    }

    fun loadCover(id: String): Bitmap? {
        val f = coverFile(id)
        return if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    /** 표지 그리드/캐러셀에 쓸 다운샘플 버전 — 원본 갤러리 사진 그대로 들고 있으면 목록에서 무겁다. */
    fun loadCoverThumb(id: String, reqPx: Int = 400): Bitmap? {
        val f = coverFile(id); if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= reqPx) sample *= 2
        return BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** [bmp]는 미리 표지 비율로 크롭된 상태로 들어온다(호출부의 `cropToCoverAspect` 참고). */
    fun saveCover(id: String, bmp: Bitmap) {
        FileOutputStream(coverFile(id)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        bumpCoverVersion(id)
    }

    fun removeCover(id: String) {
        coverFile(id).delete()
        bumpCoverVersion(id)
    }

    /** 표지 파일이 마지막으로 저장된 시각 — [pageUpdatedAt]과 같은 이유로 mtime을 그대로 씀. */
    fun coverUpdatedAt(id: String): Long = coverFile(id).lastModified()

    /** [setPageUpdatedAt]과 같은 이유 — PULL로 받은 표지에 원격 타임스탬프를 찍어 핑퐁을 막는다. */
    fun setCoverUpdatedAt(id: String, timestamp: Long) { coverFile(id).setLastModified(timestamp) }

    fun setCoverColor(id: String, color: Long?) {
        save(list().map { if (it.id == id) it.copy(coverColor = color, updatedAt = System.currentTimeMillis()) else it })
    }

    /** id는 그대로 유지되는 book 갱신이라 `LaunchedEffect(book.id)`만으론 목록 썸네일이 새 표지
     *  이미지를 다시 읽어오지 않는다 — 이 값을 실제로 바꿔서 캐시를 무효화시킨다. */
    private fun bumpCoverVersion(id: String) {
        save(list().map { if (it.id == id) it.copy(coverVersion = it.coverVersion + 1, updatedAt = System.currentTimeMillis()) else it })
    }

    private fun save(books: List<Sketchbook>) {
        val arr = JSONArray()
        books.forEach {
            arr.put(JSONObject()
                .put("id", it.id).put("name", it.name).put("size", it.sizeKey)
                .put("bg", it.bgKey).put("createdAt", it.createdAt).put("pages", it.pageCount).put("fav", it.fav)
                .put("shared", it.shared).put("code", it.code ?: "")
                .put("coverColor", it.coverColor ?: Long.MIN_VALUE).put("coverVer", it.coverVersion)
                .put("updatedAt", it.updatedAt))
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private fun newId(): String {
        val a = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { a[Random.nextInt(a.length)] }.joinToString("")
    }

    companion object {
        private const val KEY = "books"
        private const val LAYER_TEXT = "layers.txt"
        private const val LAST_PAGE_PREFIX = "last_page_"
    }
}
