package com.fytcan.dooralert.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

/**
 * Bản đồ OpenStreetMap (osmdroid) cho vùng bản đồ trên màn chính, dùng khi máy không có widget
 * Google Maps. Chỉ hiển thị vị trí xe (từ GpsSpeed), tự đi theo xe; kéo tay thì ngừng theo 15 s.
 */
object OsmMap {
    private var configured = false

    private fun configure(ctx: Context) {
        if (configured) return
        val c = Configuration.getInstance()
        // Không dùng bộ nhớ ngoài (Android 10+): để bộ đệm ô bản đồ trong thư mục riêng của app.
        c.osmdroidBasePath = ctx.filesDir.resolve("osmdroid")
        c.osmdroidTileCache = ctx.cacheDir.resolve("osmdroid-tiles")
        c.userAgentValue = ctx.packageName
        c.load(ctx, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        configured = true
    }

    class Holder(val map: MapView, val car: Marker) {
        var lastTouch = 0L
        var centeredOnce = false
    }

    fun create(ctx: Context, dark: Boolean): Holder {
        configure(ctx.applicationContext)
        val map = MapView(ctx)
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        map.isTilesScaledToDpi = true
        map.controller.setZoom(16.0)
        // Mặc định Hà Nội tới khi có GPS.
        map.controller.setCenter(GeoPoint(21.0285, 105.8542))
        if (dark) map.overlayManager.tilesOverlay.setColorFilter(invert())
        val car = Marker(map).apply {
            icon = BitmapDrawable(ctx.resources, dot(ctx))
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            setInfoWindow(null)
            setOnMarkerClickListener { _, _ -> true }
        }
        val h = Holder(map, car)
        map.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE) h.lastTouch = System.currentTimeMillis()
            false
        }
        return h
    }

    /** Cập nhật chấm xe; tự đưa bản đồ theo xe nếu người dùng không kéo trong 15 s. */
    fun update(h: Holder, pos: Triple<Double, Double, Float>?, now: Long) {
        pos ?: return
        val p = GeoPoint(pos.first, pos.second)
        h.car.position = p
        if (!h.map.overlays.contains(h.car)) h.map.overlays.add(h.car)
        if (!h.centeredOnce || now - h.lastTouch > 15_000) {
            h.map.controller.animateTo(p)
            h.centeredOnce = true
        }
        h.map.invalidate()
    }

    fun recenter(h: Holder) {
        h.lastTouch = 0
        (h.car.position)?.let { h.map.controller.animateTo(it) }
    }

    fun zoom(h: Holder, delta: Int) {
        h.lastTouch = System.currentTimeMillis()
        if (delta > 0) h.map.controller.zoomIn() else h.map.controller.zoomOut()
    }

    /** Đảo màu ô bản đồ cho hợp nền tối của launcher. */
    private fun invert() = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    )))

    private fun dot(ctx: Context): Bitmap {
        val d = ctx.resources.displayMetrics.density
        val size = (28 * d).toInt()
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x5522D3EE
        c.drawCircle(size / 2f, size / 2f, size / 2f, p)
        p.color = 0xFFFFFFFF.toInt()
        c.drawCircle(size / 2f, size / 2f, size / 4.2f, p)
        p.color = 0xFF0EA5E9.toInt()
        c.drawCircle(size / 2f, size / 2f, size / 6f, p)
        return b
    }
}
