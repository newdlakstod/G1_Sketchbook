package com.g1.sketchbook.diary.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.DrawableRes
import androidx.core.content.res.ResourcesCompat
import com.g1.sketchbook.R
import com.g1.sketchbook.diary.WeekHeaders
import com.g1.sketchbook.diary.YearPainter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** 저장 이미지를 만드는 함수들. 미리보기도 같은 함수를 써서 보이는 그대로 저장된다. 색은 다크 모드와 무관하게 고정. */
internal fun handwriting(ctx: Context): Typeface =
    ResourcesCompat.getFont(ctx, R.font.cavorting) ?: Typeface.DEFAULT

/** "2026-12-24" → "2026.12.24" */
internal fun dateText(date: String): String = date.replace('-', '.')

internal fun ExportRect.toRectF() = RectF(left, top, right, bottom)

internal fun textPaint(typeface: Typeface, size: Float, argb: Long, align: Paint.Align = Paint.Align.LEFT) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface; textSize = size; color = argb.toInt(); textAlign = align
    }

/** 글자의 세로 중심을 [centerY]에 맞춰 쓴다. */
internal fun Canvas.drawTextCentered(text: String, x: Float, centerY: Float, paint: Paint) {
    val m = paint.fontMetrics
    drawText(text, x, centerY - (m.ascent + m.descent) / 2, paint)
}

/** 그림을 [dst]에 빈틈없이 채우는 셰이더(가운데 기준). */
private fun coverShader(bmp: Bitmap, dst: ExportRect): BitmapShader {
    val scale = max(dst.width / bmp.width, dst.height / bmp.height)
    return BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(Matrix().apply {
            postScale(scale, scale)
            postTranslate(dst.left + (dst.width - bmp.width * scale) / 2, dst.top + (dst.height - bmp.height * scale) / 2)
        })
    }
}

internal fun coverPaint(bmp: Bitmap, dst: ExportRect) =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { shader = coverShader(bmp, dst) }

/** 노트 한 쪽을 폴라로이드·액자 자리에 맞춘 그림. 종이 비율이 자리와 비슷하면 그대로 두고(가장자리만 조금 잘린다),
 *  가로로 길거나 아주 길쭉한 종이는 그림이 잘려 나가지 않게 흰 바탕 가운데에 통째로 놓는다. */
internal fun wholePage(page: Bitmap): Bitmap {
    val (width, height) = photoCanvas(page.width, page.height) ?: return page
    val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(android.graphics.Color.WHITE)
    c.drawBitmap(page, (width - page.width) / 2f, (height - page.height) / 2f, null)
    return out
}

// ---------------- 액자 ----------------

internal enum class FrameStyle(val label: String, @DrawableRes val image: Int, val oval: Boolean = false) {
    ANTIQUE("앤티크", R.drawable.frame_antique),
    OVAL("타원", R.drawable.frame_oval, oval = true),
    ROCOCO("로코코", R.drawable.frame_rococo),
    DEEP("깊은 액자", R.drawable.frame_deep),
    CANVAS("캔버스", R.drawable.frame_canvas),
    WOOD("우드", R.drawable.frame_wood),
}

/** 빈 액자 이미지. [sample]이 2면 가로세로 절반 크기로 읽는다. */
internal fun loadFrameImage(ctx: Context, style: FrameStyle, sample: Int): Bitmap =
    checkNotNull(BitmapFactory.decodeResource(ctx.resources, style.image, BitmapFactory.Options().apply {
        inSampleSize = sample
        inScaled = false
    })) { "frame image: ${style.name}" }

/** 액자에 일기를 넣은 3:4 이미지. 결과 크기는 [frame] 크기를 따른다. [date]가 null이면 날짜를 쓰지 않는다. */
internal fun renderFrame(frame: Bitmap, style: FrameStyle, diary: Bitmap, date: String?, typeface: Typeface): Bitmap {
    val scale = frame.width / FrameSpec.WIDTH
    val out = Bitmap.createBitmap(frame.width, (FrameSpec.OUT_HEIGHT * scale).roundToInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.scale(scale, scale)
    c.translate(0f, -FrameSpec.cropTop(date != null))
    c.drawBitmap(frame, null, RectF(0f, 0f, FrameSpec.WIDTH, FrameSpec.HEIGHT), Paint(Paint.FILTER_BITMAP_FLAG))
    // 곱하기로 겹쳐서 액자가 그림에 드리우는 그림자와 캔버스 결이 그림 위에 남는다.
    val paint = coverPaint(diary, FrameSpec.picture).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
    val rect = FrameSpec.picture.toRectF()
    if (style.oval) c.drawOval(rect, paint) else c.drawRect(rect, paint)
    if (date != null) {
        c.drawTextCentered(dateText(date), FrameSpec.WIDTH / 2, FrameSpec.DATE_CENTER_Y,
            textPaint(typeface, FrameSpec.DATE_SIZE, 0xFF7C766B, Paint.Align.CENTER))
    }
    return out
}

// ---------------- 달력 포스터 ----------------

/** [days]는 일기를 넣은 날의 수. */
internal class MonthPoster(val bitmap: Bitmap, val days: Int)

/** 한 달을 연력과 같은 모습으로 그린다. 선과 칸 없이 그림만 놓고, 그림이 없는 날은 숫자를 옅게 쓴다. [month]는 0부터.
 *  [loadDay]는 배경을 뺀 그날의 그림, [now]는 오늘이다. [checkActive]는 달을 바꿔 이 작업이 필요 없어졌을 때 예외를 던져 멈추게 한다. */
internal fun renderMonthPoster(
    typeface: Typeface, year: Int, month: Int, now: String, loadDay: (String) -> Bitmap?, checkActive: () -> Unit = {},
): MonthPoster {
    val out = Bitmap.createBitmap(PosterSpec.WIDTH.toInt(), PosterSpec.HEIGHT.toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(YearPainter.GROUND)
    val layout = PosterSpec.layout(year, month)
    c.translate(0f, PosterSpec.shift(layout))
    val text = textPaint(typeface, PosterSpec.TITLE_SIZE, YearPainter.INK.toLong(), Paint.Align.CENTER)
    c.drawText("%d.%02d".format(Locale.US, year, month + 1), PosterSpec.WIDTH / 2, PosterSpec.TITLE_BASELINE, text)

    c.translate(PosterSpec.SIDE, PosterSpec.CALENDAR_TOP)
    text.textSize = layout.cellWidth * 0.36f
    text.alpha = 140
    WeekHeaders.forEachIndexed { i, name -> c.drawText(name, (i + 0.5f) * layout.cellWidth, layout.label(month).height * 0.62f, text) }
    var drawn = 0
    val picture = { date: String ->
        checkActive()
        // 읽을 수 없는 날은 그림이 없는 날처럼 두고 계속한다.
        runCatching { loadDay(date) }.getOrNull()?.also { drawn++ }
    }
    YearPainter(typeface).draw(c, layout, emptySet(), picture, now, null, zoom = 0f, focus = month, numberSize = 0.34f)
    return MonthPoster(out, drawn)
}

// ---------------- 폴라로이드 ----------------

/** 카드(흰 종이, 사진, 날짜)를 카드 왼쪽 위 기준 좌표로 그린다. 그림자와 필기는 넣지 않는다 — 화면에서는 그 위에
 *  필기 캔버스가 놓이고, 저장할 때는 [renderPolaroid]가 얹는다. */
internal fun drawPolaroidCard(c: Canvas, photo: Paint, date: String?, typeface: Typeface) {
    c.drawRect(0f, 0f, PolaroidSpec.card.width, PolaroidSpec.card.height, Paint().apply { color = POLAROID_CARD.toInt() })
    c.drawRect(PolaroidSpec.photo.toRectF(), photo)
    if (date != null) {
        c.drawTextCentered(dateText(date), PolaroidSpec.DATE_RIGHT, PolaroidSpec.DATE_CENTER_Y,
            textPaint(typeface, PolaroidSpec.DATE_SIZE, 0xFF858585, Paint.Align.RIGHT))
    }
}

/** 저장 이미지: 순백색 바탕에 은은한 그림자가 있는 폴라로이드. */
internal fun renderPolaroid(photo: Bitmap, ink: Bitmap?, date: String?, typeface: Typeface): Bitmap {
    val out = Bitmap.createBitmap(PolaroidSpec.WIDTH.toInt(), PolaroidSpec.HEIGHT.toInt(), Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(android.graphics.Color.WHITE)
    val card = PolaroidSpec.card
    c.drawRect(card.left, card.top + 20f, card.right, card.bottom + 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x2E000000
        maskFilter = BlurMaskFilter(44f, BlurMaskFilter.Blur.NORMAL)
    })
    c.translate(card.left, card.top)
    drawPolaroidCard(c, coverPaint(photo, PolaroidSpec.photo), date, typeface)
    ink?.let { c.drawBitmap(it, null, PolaroidSpec.ink.toRectF(), Paint(Paint.FILTER_BITMAP_FLAG)) }
    return out
}

internal const val POLAROID_CARD = 0xFFFFFDF8
