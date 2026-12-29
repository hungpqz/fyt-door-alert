package com.fytcan.dooralert.launcher

import android.content.Context
import android.util.Log
import com.fytcan.core.FmTune
import com.fytcan.core.FytMedia
import com.fytcan.dooralert.bridge.FytRadioControl
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Radio FM/AM của xe cho trợ lý ("mở radio 95.6"). Bật radio nếu chưa bật, đặt tần số bằng C_FREQ (thử hai cách mã hóa,
 * đọc lại U_FREQ để biết cách nào đúng rồi nhớ), không được thì bấm qua các kênh đã lưu tới khi đúng tần số.
 * Lệnh chỉ qua FytRadioControl (FytMedia.mediaCmdValid, duyệt 2026-12-29).
 */
object FmTuner {
    private const val TAG = "DoorAlert"

    data class Result(val ok: Boolean, val message: String)

    private fun text(f: Int) = FytMedia.freqText(f).let { "${it.first} ${it.second}" }

    /** Bật radio của xe (nếu nguồn chưa là radio) và chờ tới khi màn báo đã chuyển. */
    suspend fun ensureOn(ctx: Context): Boolean {
        FytSources.start(ctx)
        if (FytSources.source.value == FytMedia.SRC_RADIO) return true
        if (!FytRadioControl.onNow(ctx)) return false
        val on = withTimeoutOrNull(3_000) { FytSources.source.first { it == FytMedia.SRC_RADIO } } != null
        delay(600)
        return on
    }

    suspend fun tune(ctx: Context, target: Int): Result {
        if (!ensureOn(ctx)) return Result(false, "Không bật được radio của xe (chưa kết nối được màn FYT).")
        if (FytSources.freq.value == target) return Result(true, "Đang nghe ${text(target)}.")
        val sp = ctx.getSharedPreferences("fyt_radio", Context.MODE_PRIVATE)
        val learned = sp.getInt("scale", 0).takeIf { it > 0 }
        for (v in FmTune.encodings(target, learned)) {
            if (!FytRadioControl.tuneNow(ctx, v)) break
            if (withTimeoutOrNull(2_000) { FytSources.freq.first { it == target } } != null) {
                if (target in 8750..10800) sp.edit().putInt("scale", FmTune.scaleOf(v)).apply()
                Log.i(TAG, "FM: đặt tần số bằng giá trị $v")
                return Result(true, "Đã chuyển radio sang ${text(target)}.")
            }
        }
        // Dự phòng: bấm qua các kênh đã lưu.
        val start = FytSources.freq.value
        repeat(24) { i ->
            val before = FytSources.freq.value
            if (!FytRadioControl.nextNow(ctx)) return@repeat
            withTimeoutOrNull(1_500) { FytSources.freq.first { it != before } }
            val now = FytSources.freq.value
            if (now == target) return Result(true, "Đã chuyển radio sang ${text(target)} (kênh đã lưu).")
            if (i > 0 && now == start) return@repeat
        }
        val cur = FytSources.freq.value?.let { " Đang ở ${text(it)}." } ?: ""
        return Result(false, "Chưa chuyển được tới ${text(target)}.$cur")
    }
}
