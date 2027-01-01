package com.g1.sketchbook.data

import android.graphics.Bitmap

/** 한 쪽에 겹쳐 둘 수 있는 그림의 수. A3 한 장이 31MB라 더 늘리면 메모리가 모자란다. */
const val MAX_LAYERS = 3

/** 레이어 한 장의 설정. [blend]면 수채화처럼 아래 그림의 색과 섞여 진해진다. */
data class LayerInfo(val id: Int, val visible: Boolean = true, val opacity: Float = 1f, val blend: Boolean = false)

/** 한 쪽의 레이어들. [infos]는 아래에서 위 순서이고 [active]는 그리고 있는 레이어의 id.
 *  [picture]는 그 레이어의 그림을 준다. 저장할 때 null이면 지난번에 저장한 그대로라는 뜻이다. */
class PageLayers(val infos: List<LayerInfo>, val active: Int, val picture: (Int) -> Bitmap?) {
    /** 그림을 모두 읽어 둔 것. 하나라도 읽지 못하거나 메모리가 모자라면 null이고, 그때는 합친 그림을 쓴다. */
    fun loaded(): PageLayers? = try {
        val all = infos.associate { it.id to (picture(it.id) ?: return null) }
        PageLayers(infos, active, all::get)
    } catch (_: OutOfMemoryError) { null }
}

/** 설정을 한 줄 글자로 적는다: 그리는 레이어;id,보임,투명도(%),섞기;… */
internal fun layerText(infos: List<LayerInfo>, active: Int): String =
    (listOf("$active") + infos.map { "${it.id},${if (it.visible) 1 else 0},${Math.round(it.opacity * 100)},${if (it.blend) 1 else 0}" }).joinToString(";")

/** [layerText]를 되돌린다. 깨졌거나 이 앱이 모르는 모양이면 null. */
internal fun readLayerText(text: String): Pair<List<LayerInfo>, Int>? = runCatching {
    val parts = text.trim().split(";")
    val infos = parts.drop(1).map { p ->
        val (id, visible, opacity, blend) = p.split(",").map { it.toInt() }
        require(id in 1..MAX_LAYERS && opacity in 0..100)
        LayerInfo(id, visible == 1, opacity / 100f, blend == 1)
    }
    require(infos.size in 1..MAX_LAYERS && infos.map { it.id }.toSet().size == infos.size)
    val active = parts[0].toInt()
    infos to (if (infos.any { it.id == active }) active else infos.last().id)
}.getOrNull()
