package app.absentmotion.engine

import android.hardware.HardwareBuffer
import android.graphics.Rect
import android.graphics.Bitmap
import android.view.Surface

class NativeEngine(backend: Backend) : AutoCloseable {
    enum class Backend { GRAPHITE, GANESH }

    private var handle = if (isNativeLoaded) nativeCreate(backend.ordinal) else 0L
    val failed: Boolean get() = if (isNativeLoaded) nativeFailed(handle) else false

    val info: String get() = if (isNativeLoaded) nativeInfo(handle) else "{}"

    fun attach(surface: Surface, forEncoder: Boolean): Long =
        if (!isNativeLoaded) 0L else nativeAttach(handle, surface, forEncoder).also { check(it != 0L) { "attach failed" } }

    fun detach(target: Long) {
        if (isNativeLoaded) nativeDetach(handle, target)
    }

    fun timing(target: Long): String = if (isNativeLoaded) nativeTiming(handle, target) else "{}"

    fun setScene(xml: String) {
        if (isNativeLoaded) nativeSetScene(handle, xml.toByteArray())?.let { throw IllegalArgumentException(it) }
    }

    fun loadEffect(xml: String): String = if (isNativeLoaded) nativeLoadEffect(handle, xml.toByteArray()) else ""

    val maxPictureSize: Int get() = if (isNativeLoaded) nativeMaxPictureSize(handle) else 4096

    fun setPicture(uri: String, bitmap: Bitmap?, layerId: Long = 0): Boolean =
        if (isNativeLoaded) nativeSetPicture(handle, uri.toByteArray(), layerId, bitmap, null, bitmap?.hasAlpha() == false, 0, 0, 0, 0, 0, 0) else false

    fun setPicture(uri: String, buffer: HardwareBuffer, layerId: Long = 0, opaque: Boolean = true, standard: Int = 0, range: Int = 0, crop: Rect? = null): Boolean =
        if (isNativeLoaded) nativeSetPicture(handle, uri.toByteArray(), layerId, null, buffer, opaque, standard, range, crop?.left ?: 0, crop?.top ?: 0, crop?.right ?: 0, crop?.bottom ?: 0) else false

    fun setVideoFrame(uri: String, layerId: Long, pts: Long, buffer: HardwareBuffer, standard: Int = 0, range: Int = 0, crop: Rect? = null): Boolean =
        if (isNativeLoaded) nativeSetVideoFrame(handle, uri.toByteArray(), layerId, pts, buffer, standard, range, crop?.left ?: 0, crop?.top ?: 0, crop?.right ?: 0, crop?.bottom ?: 0) else false

    fun interpolateVideo(uri: String, layerId: Long, a: Long, b: Long, t: Float, flow: Boolean, params: FloatArray): Boolean =
        if (isNativeLoaded) nativeInterpolateVideo(handle, uri.toByteArray(), layerId, a, b, t, flow, params) else false

    fun moshStart(uri: String, layerId: Long, pts: LongArray, mosh: FloatArray, flow: FloatArray): Int =
        if (isNativeLoaded) nativeMoshStart(handle, uri.toByteArray(), layerId, pts, mosh, flow) else -1

    fun moshFrame(uri: String, layerId: Long, step: Int, buffer: HardwareBuffer, standard: Int = 0, range: Int = 0, crop: Rect? = null): Boolean =
        if (isNativeLoaded) nativeMoshFrame(handle, uri.toByteArray(), layerId, step, buffer, standard, range, crop?.left ?: 0, crop?.top ?: 0, crop?.right ?: 0, crop?.bottom ?: 0) else false

    fun renderScene(
        target: Long, timeMs: Double, scale: Float, dx: Float, dy: Float, background: Int, selectedId: Long, handles: Int,
        view: PreviewView,
    ): Int = if (isNativeLoaded) nativeRenderScene(
        handle, target, timeMs, scale, dx, dy, background, selectedId, handles,
        view.pixels, view.divisor, view.gridSpacing, view.solo, view.soloIds.takeIf { it.isNotEmpty() }?.toLongArray(),
        view.guides.flatMap { listOf(if (it.vertical) 1f else 0f, it.at, if (it.wide) 1f else 0f) }.toFloatArray(), view.refPx,
    ) else 0

    fun setCameraView(on: Boolean) {
        if (isNativeLoaded) nativeSetCameraView(handle, on)
    }

    fun setAccurateBlur(on: Boolean) {
        if (isNativeLoaded) nativeSetAccurateBlur(handle, on)
    }

    fun renderFrame(target: Long, timeMs: Double, background: Int, presentTimeNs: Long): Int =
        if (isNativeLoaded) nativeRenderFrame(handle, target, timeMs, background, presentTimeNs) else 0

    fun renderBuffer(buffer: HardwareBuffer, timeMs: Double, background: Int): Int =
        if (isNativeLoaded) nativeRenderBuffer(handle, buffer, timeMs, background) else 0

    fun releaseBuffers() {
        if (isNativeLoaded) nativeReleaseBuffers(handle)
    }

    val displayTiming: Boolean get() = org.json.JSONObject(info).optBoolean("displayTiming")

    fun layerQuad(layerId: Long, timeMs: Double): FloatArray? =
        if (isNativeLoaded) nativeLayerQuad(handle, layerId, timeMs) else null

    fun layerBounds(layerId: Long, timeMs: Double): FloatArray? =
        if (isNativeLoaded) nativeLayerBounds(handle, layerId, timeMs) else null

    fun layerOutline(layerId: Long, timeMs: Double): String? =
        if (isNativeLoaded) nativeLayerOutline(handle, layerId, timeMs) else null

    fun hitTest(x: Float, y: Float, timeMs: Double): Long =
        if (isNativeLoaded) nativeHitTest(handle, x, y, timeMs) else 0L

    fun still(timeMs: Double, width: Int, height: Int): ByteArray? =
        if (isNativeLoaded) nativeStill(handle, timeMs, width, height) else null

    fun shapeIcon(xml: String, size: Int, color: Int): ByteArray? =
        if (isNativeLoaded) nativeShapeIcon(handle, xml.toByteArray(), size, color) else null

    fun setModel(uri: String, mesh: app.absentmotion.media.Mesh?): Boolean =
        if (isNativeLoaded) nativeSetModel(uri.toByteArray(), mesh?.positions, mesh?.normals, mesh?.uvs, mesh?.colors, mesh?.triangles, mesh?.slots, mesh?.twoSided == true) else false

    override fun close() {
        if (isNativeLoaded && handle != 0L) nativeDestroy(handle)
        handle = 0
    }

    companion object {
        val isNativeLoaded: Boolean = runCatching { System.loadLibrary("amengine") }.isSuccess

        fun ease(easing: String, us: FloatArray): FloatArray =
            if (isNativeLoaded) nativeEase(easing, us) else us.copyOf()

        fun ease(easing: String, u: Float): Float =
            if (easing.isEmpty() || !isNativeLoaded) u else nativeEase(easing, floatArrayOf(u))[0]

        fun fastCaptionCpu(): Boolean = if (isNativeLoaded) nativeFastCaptionCpu() else false

        @JvmStatic private external fun nativeCreate(backend: Int): Long
        @JvmStatic private external fun nativeDestroy(engine: Long)
        @JvmStatic private external fun nativeInfo(engine: Long): String
        @JvmStatic private external fun nativeFailed(engine: Long): Boolean
        @JvmStatic private external fun nativeAttach(engine: Long, surface: Surface, forEncoder: Boolean): Long
        @JvmStatic private external fun nativeDetach(engine: Long, target: Long)
        @JvmStatic private external fun nativeTiming(engine: Long, target: Long): String
        @JvmStatic private external fun nativeSetScene(engine: Long, xml: ByteArray): String?
        @JvmStatic private external fun nativeLoadEffect(engine: Long, xml: ByteArray): String
        @JvmStatic private external fun nativeMaxPictureSize(engine: Long): Int
        @JvmStatic private external fun nativeSetPicture(engine: Long, uri: ByteArray, layerId: Long,
                                                        bitmap: Bitmap?, buffer: HardwareBuffer?, opaque: Boolean, standard: Int, range: Int, left: Int, top: Int, right: Int, bottom: Int): Boolean
        @JvmStatic private external fun nativeSetVideoFrame(engine: Long, uri: ByteArray, layerId: Long, pts: Long, buffer: HardwareBuffer, standard: Int, range: Int, left: Int, top: Int, right: Int, bottom: Int): Boolean
        @JvmStatic private external fun nativeInterpolateVideo(engine: Long, uri: ByteArray, layerId: Long, a: Long, b: Long, t: Float,
                                                               flow: Boolean, params: FloatArray): Boolean
        @JvmStatic private external fun nativeMoshStart(engine: Long, uri: ByteArray, layerId: Long, pts: LongArray, mosh: FloatArray, flow: FloatArray): Int
        @JvmStatic private external fun nativeMoshFrame(engine: Long, uri: ByteArray, layerId: Long, step: Int, buffer: HardwareBuffer, standard: Int, range: Int, left: Int, top: Int, right: Int, bottom: Int): Boolean
        @JvmStatic private external fun nativeRenderScene(
            engine: Long, target: Long, timeMs: Double, scale: Float, dx: Float, dy: Float, background: Int,
            selectedId: Long, handles: Int, pixels: Boolean, pixelDivisor: Int, gridSpacing: Float, solo: Int, soloIds: LongArray?,
            guides: FloatArray, refPx: Float,
        ): Int
        @JvmStatic private external fun nativeSetCameraView(engine: Long, on: Boolean)
        @JvmStatic private external fun nativeSetAccurateBlur(engine: Long, on: Boolean)
        @JvmStatic private external fun nativeRenderFrame(
            engine: Long, target: Long, timeMs: Double, background: Int, presentTimeNs: Long,
        ): Int
        @JvmStatic private external fun nativeRenderBuffer(engine: Long, buffer: HardwareBuffer, timeMs: Double, background: Int): Int
        @JvmStatic private external fun nativeReleaseBuffers(engine: Long)
        @JvmStatic private external fun nativeEase(easing: String, us: FloatArray): FloatArray
        @JvmStatic private external fun nativeFastCaptionCpu(): Boolean
        @JvmStatic private external fun nativeLayerBounds(engine: Long, layerId: Long, timeMs: Double): FloatArray?
        @JvmStatic private external fun nativeLayerQuad(engine: Long, layerId: Long, timeMs: Double): FloatArray?
        @JvmStatic private external fun nativeLayerOutline(engine: Long, layerId: Long, timeMs: Double): String?
        @JvmStatic private external fun nativeHitTest(engine: Long, x: Float, y: Float, timeMs: Double): Long
        @JvmStatic private external fun nativeStill(engine: Long, timeMs: Double, width: Int, height: Int): ByteArray?
        @JvmStatic private external fun nativeShapeIcon(engine: Long, xml: ByteArray, size: Int, color: Int): ByteArray?
        @JvmStatic private external fun nativeSetModel(uri: ByteArray, positions: FloatArray?, normals: FloatArray?, uvs: FloatArray?,
                                                      colors: IntArray?, triangles: IntArray?, slots: IntArray?, twoSided: Boolean): Boolean
    }
}
