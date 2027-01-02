package com.g1.sketchbook.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

private const val LAYER_TEXT = "layers.txt"

/** 다 쓴 다음에 이름을 바꿔 끼운다. 저장하는 도중에 읽거나 앱이 꺼져도 반쯤 쓰인 그림이 남지 않는다.
 *  저장 공간이 꽉 차는 등 끝까지 쓰지 못하면 [IOException]을 던지고 전의 파일은 그대로 둔다. */
internal fun writeWhole(file: File, write: (FileOutputStream) -> Boolean) {
    val tmp = File.createTempFile("page_", ".tmp", file.parentFile)
    try {
        if (!FileOutputStream(tmp).use(write)) throw IOException("not written: ${file.name}")
        if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
    } finally { tmp.delete() }
}

/** 레이어가 있는 그림만 갖는 폴더. 레이어마다 그림 한 장과, 순서와 설정을 적은 글 하나. 스케치북의 쪽과 일기가 같이 쓴다. */
internal class LayerFiles(private val dir: File) {
    private fun picture(layer: Int) = File(dir, "$layer.png")

    /** [PageLayers.picture]가 null인 레이어는 지난번에 저장한 그림을 그대로 둔다. */
    fun save(layers: PageLayers) {
        dir.mkdirs()
        for (l in layers.infos) layers.picture(l.id)?.let { bmp -> writeWhole(picture(l.id)) { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        writeWhole(File(dir, LAYER_TEXT)) { it.write(layerText(layers.infos, layers.active).toByteArray()); true }
        // 설정이 가리키지 않게 된 다음에 지운다.
        for (n in 1..MAX_LAYERS) if (layers.infos.none { it.id == n }) picture(n).delete()
    }

    /** 그림은 [PageLayers.picture]를 부를 때 한 장씩 읽는다. 레이어가 없으면 null. */
    fun load(): PageLayers? {
        val (infos, active) = runCatching { readLayerText(File(dir, LAYER_TEXT).readText()) }.getOrNull() ?: return null
        return PageLayers(infos, active) { n -> BitmapFactory.decodeFile(picture(n).absolutePath) }
    }

    fun delete() { dir.deleteRecursively() }
}
