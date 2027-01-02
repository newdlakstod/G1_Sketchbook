package com.g1.sketchbook.diary

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import com.g1.sketchbook.R
import com.g1.sketchbook.data.LayerFiles
import com.g1.sketchbook.data.PageLayers
import com.g1.sketchbook.data.readTurn
import com.g1.sketchbook.data.turnMark
import com.g1.sketchbook.data.upright
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max

/** 지난 날 일기도 그릴 수 있게 잠시 풀어 둔다(2027-01-01, 사용자 요청). false로 바꾸면 다시 오늘만 그릴 수 있다. */
private const val PAST_DAYS_OPEN = true

/** 날짜는 "yyyy-MM-dd". 앞날은 그릴 수 없다. */
internal fun canDrawDiary(date: String, today: String): Boolean = date == today || (PAST_DAYS_OPEN && date < today)

/** 연력에 놓는 작은 그림의 긴 변(px). */
private const val CUTOUT_SIDE = 128

internal fun diaryContentFileName(date: String) = "${date}_content.png"

internal fun diaryDateFromCompositeFile(name: String): String? =
    name.takeIf { it.endsWith(".png") && !it.endsWith("_content.png") }
        ?.removeSuffix(".png")

/**
 * 화면에만 쓸 비파괴 복구본을 만든다. 저장된 합성본은 절대 수정하지 않으며, 큰 가장자리 연결 검정
 * 영역만 종이 픽셀로 바꾼 뒤 별도 필기 레이어를 다시 얹는다. 안전하게 판정할 수 없으면 null이다.
 */
internal fun buildLegacyDiaryPreviewPixels(
    storedComposite: IntArray,
    paperPixels: IntArray,
    contentPixels: IntArray?,
    width: Int,
    height: Int,
): IntArray? {
    if (
        width <= 0 || height <= 0 ||
        storedComposite.size != width * height ||
        paperPixels.size != storedComposite.size ||
        (contentPixels != null && contentPixels.size != storedComposite.size)
    ) return null

    fun isNearBlack(pixel: Int): Boolean {
        val red = pixel ushr 16 and 0xFF
        val green = pixel ushr 8 and 0xFF
        val blue = pixel and 0xFF
        return red <= 56 && green <= 56 && blue <= 56
    }

    val connected = BooleanArray(storedComposite.size)
    val queue = IntArray(storedComposite.size)
    var head = 0
    var tail = 0
    fun enqueue(index: Int) {
        if (!connected[index] && isNearBlack(storedComposite[index])) {
            connected[index] = true
            queue[tail++] = index
        }
    }
    for (x in 0 until width) {
        enqueue(x)
        enqueue((height - 1) * width + x)
    }
    for (y in 1 until height - 1) {
        enqueue(y * width)
        enqueue(y * width + width - 1)
    }

    val rowCounts = IntArray(height)
    while (head < tail) {
        val index = queue[head++]
        val x = index % width
        val y = index / width
        rowCounts[y]++
        if (x > 0) enqueue(index - 1)
        if (x + 1 < width) enqueue(index + 1)
        if (y > 0) enqueue(index - width)
        if (y + 1 < height) enqueue(index + width)
    }
    if (tail < storedComposite.size * 0.15f || rowCounts.none { it >= width * 0.70f }) return null

    val preview = storedComposite.copyOf()
    for (index in preview.indices) {
        if (connected[index]) preview[index] = paperPixels[index]
    }
    // 종이 위 필기는 Multiply로 합성한다 — BrushView.exportBitmap()이 저장 시점에 쓰는 것과 같은
    // 블렌드(2026-09-10). 이 복구 경로는 예전 SRC_OVER로 다시 합성했었는데, 여기서 배경(paper든
    // storedComposite든 항상 불투명)과 다시 섞인 결과라 exportBitmap()의 결과와 달라 보였다 —
    // "달력/일반 다운로드에서만 종이 질감 Multiply가 안 보인다" 리포트로 확인.
    contentPixels?.forEachIndexed { index, source ->
        val alpha = source ushr 24 and 0xFF
        if (alpha == 0) return@forEachIndexed
        val destination = preview[index]
        val inverse = 0xFF - alpha
        val destRed = destination ushr 16 and 0xFF; val srcRed = source ushr 16 and 0xFF
        val destGreen = destination ushr 8 and 0xFF; val srcGreen = source ushr 8 and 0xFF
        val destBlue = destination and 0xFF; val srcBlue = source and 0xFF
        val red = (destRed * inverse + alpha * ((destRed * srcRed + 127) / 255) + 127) / 255
        val green = (destGreen * inverse + alpha * ((destGreen * srcGreen + 127) / 255) + 127) / 255
        val blue = (destBlue * inverse + alpha * ((destBlue * srcBlue + 127) / 255) + 127) / 255
        preview[index] = 0xFF000000.toInt() or (red shl 16) or (green shl 8) or blue
    }
    return preview
}

/**
 * Personal picture-diary: one page per calendar day, stored locally as PNG
 * (filesDir/diary/yyyy-MM-dd.png). Which days can be drawn on: [canDrawDiary].
 */
class DiaryRepository(context: Context, uid: String? = null) {
    private val appContext = context.applicationContext
    private val dir = File(com.g1.sketchbook.data.AccountStorage.of(context, uid).filesDir, "diary").apply { mkdirs() }
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val unsafeRecoveryRollbackMarker = File(dir, ".unsafe-black-recovery-rollback-v1")
    private val paperTexture by lazy {
        BitmapFactory.decodeResource(appContext.resources, R.drawable.paper_watercolor)
    }

    fun today(): String = fmt.format(java.util.Date())

    private fun file(date: String) = File(dir, "$date.png")
    private fun contentFile(date: String) = File(dir, diaryContentFileName(date))
    fun hasEntry(date: String) = file(date).exists()
    fun hasContent(date: String) = contentFile(date).exists()

    /** 그린 방향([readTurn]). 일기가 없으면 null. */
    fun turn(date: String): Int? = file(date).takeIf { it.exists() }?.let { readTurn(it) }

    /** 그린 그대로의(돌리지 않은) 그림. 그리기 화면과 백업이 쓴다. */
    fun load(date: String): Bitmap? =
        file(date).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    fun loadContent(date: String): Bitmap? =
        contentFile(date).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    /** 종이 없이 그림만 있는 투명한 이미지를 긴 변 [maxSide] 이하로 줄여 읽는다. */
    fun loadContentSampled(date: String, maxSide: Int): Bitmap? = decodeSampled(contentFile(date), maxSide)?.upright(readTurn(contentFile(date)))

    /** 상세/달력 표시와 저장용. 그린 방향대로 바로 세운다. 원본 파일과 mtime은 건드리지 않는다. */
    fun loadDisplay(date: String, maxSide: Int = 1800): Bitmap? = loadStored(date, maxSide)?.upright(turn(date))

    private fun loadStored(date: String, maxSide: Int): Bitmap? {
        val stored = decodeSampled(file(date), maxSide) ?: return null
        val width = stored.width
        val height = stored.height
        val paper = renderPaper(width, height)
        val loadedContent = decodeSampled(contentFile(date), maxOf(width, height))
        val content = loadedContent?.let {
            if (it.width == width && it.height == height) it
            else Bitmap.createScaledBitmap(it, width, height, true)
        }
        if (content !== loadedContent) loadedContent?.recycle()

        val storedPixels = IntArray(width * height)
        val paperPixels = IntArray(width * height)
        val contentPixels = content?.let { IntArray(width * height) }
        stored.getPixels(storedPixels, 0, width, 0, 0, width, height)
        paper.getPixels(paperPixels, 0, width, 0, 0, width, height)
        contentPixels?.let { content?.getPixels(it, 0, width, 0, 0, width, height) }
        val previewPixels = buildLegacyDiaryPreviewPixels(
            storedPixels, paperPixels, contentPixels, width, height,
        )
        paper.recycle()
        content?.recycle()
        if (previewPixels == null) return stored

        val preview = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        preview.setPixels(previewPixels, 0, width, 0, 0, width, height)
        stored.recycle()
        return preview
    }

    fun loadThumb(date: String, reqPx: Int = 160): Bitmap? {
        val full = loadDisplay(date, reqPx * 2) ?: return null
        var sample = 1
        while (full.width / (sample * 2) >= reqPx) sample *= 2
        if (sample == 1) return full
        val thumb = Bitmap.createScaledBitmap(full, full.width / sample, full.height / sample, true)
        full.recycle()
        return thumb
    }

    private val cutouts by lazy { File(appContext.cacheDir, "cutouts/${dir.path.hashCode()}").apply { mkdirs() } }

    /** 종이 없이 그림만 남기고 둘레를 잘라 긴 변 [side] 이하로 줄인 것. 연력이 쓴다. 기본 크기는 한 번 만들면 캐시에 둔다. 그린 것이 없으면 null. */
    fun loadCutout(date: String, side: Int = CUTOUT_SIDE): Bitmap? {
        val source = contentFile(date).takeIf { it.exists() } ?: file(date).takeIf { it.exists() } ?: return null
        val kept = File(cutouts, "${date}_${source.lastModified()}_${source.length()}.png").takeIf { side == CUTOUT_SIDE }
        if (kept?.exists() == true) BitmapFactory.decodeFile(kept.path)?.let { return it }
        val whole = (if (hasContent(date)) loadContentSampled(date, side * 4) else loadWithoutPaper(date, side * 4)) ?: return null
        val px = IntArray(whole.width * whole.height).also { whole.getPixels(it, 0, whole.width, 0, 0, whole.width, whole.height) }
        val (l, t, r, b) = cutoutBounds(px, whole.width, whole.height) ?: return null
        val scale = minOf(1f, side.toFloat() / maxOf(r - l, b - t))
        val cut = Bitmap.createBitmap(whole, l, t, r - l, b - t)
        // 절반씩 줄여야 가는 선이 끊기지 않는다.
        var small = cut
        while (small.width * 0.5f > cut.width * scale) small = Bitmap.createScaledBitmap(small, maxOf(1, small.width / 2), maxOf(1, small.height / 2), true)
        small = Bitmap.createScaledBitmap(small, maxOf(1, (cut.width * scale).toInt()), maxOf(1, (cut.height * scale).toInt()), true)
        if (kept != null) runCatching {
            cutouts.listFiles { f -> f.name.startsWith("${date}_") }?.forEach { it.delete() }
            val tmp = File(cutouts, "${kept.name}.tmp")
            if (FileOutputStream(tmp).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }) tmp.renameTo(kept) else tmp.delete()
        }
        return small
    }

    private fun loadWithoutPaper(date: String, maxSide: Int): Bitmap? {
        val stored = loadStored(date, maxSide) ?: return null
        val w = stored.width
        val h = stored.height
        val picture = IntArray(w * h).also { stored.getPixels(it, 0, w, 0, 0, w, h) }
        val paper = IntArray(w * h).also { renderPaper(w, h).getPixels(it, 0, w, 0, 0, w, h) }
        clearPaper(picture, paper)
        return Bitmap.createBitmap(picture, w, h, Bitmap.Config.ARGB_8888).upright(turn(date))
    }

    /** 저장했으면 true. */
    fun save(date: String, bmp: Bitmap, turn: Int?): Boolean = writePng(file(date), bmp, turn)

    /** [bmp]는 레이어를 합친 그림이라 레이어를 모르는 화면은 이것만 읽는다. [layers]가 null이면 레이어가 없는 일기가 되어, 전에
     *  저장한 레이어별 그림은 지운다. 모두 저장했으면 true. */
    fun saveContent(date: String, bmp: Bitmap, turn: Int?, layers: PageLayers?): Boolean {
        val split = layers == null || runCatching { layerFiles(date).save(layers) }
            .onFailure { android.util.Log.e("DiaryRepository", "layers not saved: $date", it) }.isSuccess
        val whole = writePng(contentFile(date), bmp, turn)
        if (layers == null && whole) layerFiles(date).delete()
        return split && whole
    }

    private fun layerFiles(date: String) = LayerFiles(File(dir, "${date}_layers"))

    /** 이 날의 레이어들. 그림은 [PageLayers.picture]를 부를 때 한 장씩 읽는다. 레이어가 없으면 null. */
    fun loadLayers(date: String): PageLayers? = if (hasContent(date)) layerFiles(date).load() else null

    /** 다 쓴 뒤 이름을 바꿔 끼운다 — 쓰는 도중에 다시 열거나 앱이 꺼져도 반쯤 쓰인 그림을 읽지 않는다. */
    private fun writePng(target: File, bmp: Bitmap, turn: Int?): Boolean {
        val tmp = File(dir, "${target.name}.${System.nanoTime()}.tmp")
        val saved = runCatching {
            FileOutputStream(tmp).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out).also { out.write(turnMark(turn)) } } && tmp.renameTo(target)
        }.getOrDefault(false)
        if (!saved) {   // 저장 공간 부족 등 — 이전 파일은 그대로 남는다.
            tmp.delete()
            android.util.Log.e("DiaryRepository", "save failed: ${target.name}")
        }
        return saved
    }

    fun removeContent(date: String) { contentFile(date).delete(); layerFiles(date).delete() }

    /** 로컬에 그림이 있는 모든 날짜("yyyy-MM-dd") — 백업 동기화가 "이 기기에만 있고 아직 클라우드에
     *  안 올라간 일기"를 찾을 때 쓴다(달력 UI는 안 씀, 그건 월 단위로 하루씩 hasEntry로 확인). */
    fun listDates(): List<String> = dir.listFiles()
        ?.mapNotNull { diaryDateFromCompositeFile(it.name) } ?: emptyList()

    /** 그림이 바뀌면 달라지는 이름. 읽어 둔 그림을 다시 쓸지 정하는 데 쓴다. */
    fun stamp(date: String): String = file(date).let { "${it.path}@${it.lastModified()}@${it.length()}" }

    /** 해당 날짜 파일이 마지막으로 저장된 시각 — 파일시스템 mtime. 항목이 없으면 0. */
    fun updatedAt(date: String): Long = file(date).lastModified()

    /** PULL로 받아 저장한 일기에 **원격 타임스탬프**를 다시 찍는다 — 안 그러면 방금 저장한 mtime이
     *  "지금"이라 항상 원격보다 최신으로 보여서, 다음 동기화가 곧바로 그걸 되밀어 올린다(핑퐁). */
    fun setUpdatedAt(date: String, timestamp: Long) { file(date).setLastModified(timestamp) }

    fun needsUnsafeRecoveryRollback(): Boolean = !unsafeRecoveryRollbackMarker.exists()

    fun markUnsafeRecoveryRollbackComplete() {
        unsafeRecoveryRollbackMarker.createNewFile()
    }

    private fun decodeSampled(file: File, maxSide: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }

    private fun renderPaper(width: Int, height: Int): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(0xFFFBF6EA.toInt())
        val paper = paperTexture
        val rotate = (paper.width > paper.height) != (width > height)
        val paperWidth = if (rotate) paper.height else paper.width
        val paperHeight = if (rotate) paper.width else paper.height
        val scale = max(width.toFloat() / paperWidth, height.toFloat() / paperHeight)
        val matrix = Matrix().apply {
            postTranslate(-paper.width / 2f, -paper.height / 2f)
            if (rotate) postRotate(90f)
            postScale(scale, scale)
            postTranslate(width / 2f, height / 2f)
        }
        canvas.drawBitmap(paper, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
