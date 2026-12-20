package com.fytcan.dooralert.diag

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.LocationManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.wifi.WifiManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.telephony.TelephonyManager
import android.os.Build
import android.util.Log
import com.fytcan.core.PlatformKey
import com.fytcan.dooralert.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

private fun Context.granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

object MemoryStorageTest : DiagTest {
    override val id = "mem"
    override val title = "RAM và bộ nhớ trong"

    override suspend fun run(context: Context): DiagResult {
        val am = context.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val st = StatFs(Environment.getDataDirectory().path)
        val freePct = st.availableBytes * 100 / st.totalBytes
        val detail = "RAM trống ${mi.availMem / 1_048_576} / ${mi.totalMem / 1_048_576} MB, " +
            "bộ nhớ trống $freePct% (${st.availableBytes / 1_073_741_824} GB)"
        return DiagResult(if (freePct > 10) DiagStatus.PASS else DiagStatus.FAIL, detail)
    }
}

object CpuThermalTest : DiagTest {
    override val id = "thermal"
    override val title = "Nhiệt độ CPU"

    override suspend fun run(context: Context): DiagResult = withContext(Dispatchers.IO) {
        val temps = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
            ?.mapNotNull { runCatching { File(it, "temp").readText().trim().toInt() }.getOrNull() }
            ?.map { if (it > 1000) it / 1000 else it }
            ?.filter { it in 1..150 }
            .orEmpty()
        if (temps.isEmpty()) return@withContext DiagResult(DiagStatus.SKIP, "Không đọc được /sys/class/thermal (SELinux chặn)")
        val max = temps.max()
        DiagResult(if (max < 85) DiagStatus.PASS else DiagStatus.FAIL, "Cao nhất $max °C (${temps.size} cảm biến)")
    }
}

object RemovableStorageTest : DiagTest {
    override val id = "usb"
    override val title = "USB, thẻ nhớ"
    override val hint = "Cắm USB hoặc thẻ nhớ trước khi chạy."

    override suspend fun run(context: Context): DiagResult = withContext(Dispatchers.IO) {
        val dirs = context.getExternalFilesDirs(null).drop(1).filterNotNull()
        if (dirs.isEmpty()) return@withContext DiagResult(DiagStatus.FAIL, "Không thấy USB/thẻ nhớ nào")
        val out = dirs.map { d ->
            runCatching {
                val f = File(d, "diag_rw.bin")
                val data = ByteArray(1_048_576) { (it * 31).toByte() }
                f.writeBytes(data)
                val ok = f.readBytes().contentEquals(data)
                f.delete()
                "${d.path.substringBefore("/Android")}: " + if (ok) "ghi/đọc 1 MB khớp" else "dữ liệu KHÔNG khớp"
            }.getOrElse { "${d.path}: lỗi ${it.message}" }
        }
        val ok = out.all { it.contains("khớp") && !it.contains("KHÔNG") }
        DiagResult(if (ok) DiagStatus.PASS else DiagStatus.FAIL, out.joinToString("\n"))
    }
}

object WifiTest : DiagTest {
    override val id = "wifi"
    override val title = "WiFi"
    override val permissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION)

    @SuppressLint("MissingPermission")
    override suspend fun run(context: Context): DiagResult {
        val wm = context.applicationContext.getSystemService(WifiManager::class.java)
        if (!wm.isWifiEnabled) return DiagResult(DiagStatus.FAIL, "WiFi đang tắt")
        @Suppress("DEPRECATION") wm.startScan()
        delay(4_000)
        val n = runCatching { wm.scanResults.size }.getOrDefault(0)
        return DiagResult(if (n > 0) DiagStatus.PASS else DiagStatus.FAIL, "Quét thấy $n mạng")
    }
}

object GpsTest : DiagTest {
    override val id = "gps"
    override val title = "GPS"
    override val hint = "Đỗ xe ngoài trời. Bài này chờ tối đa 2 phút."
    override val permissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION)

    @SuppressLint("MissingPermission")
    override suspend fun run(context: Context): DiagResult {
        if (!context.granted(Manifest.permission.ACCESS_FINE_LOCATION)) return DiagResult(DiagStatus.SKIP, "Chưa cấp quyền vị trí")
        val lm = context.getSystemService(LocationManager::class.java)
        if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return DiagResult(DiagStatus.FAIL, "GPS đang tắt")
        var strong = 0; var total = 0; var fix = false
        val cb = object : GnssStatus.Callback() {
            override fun onSatelliteStatusChanged(status: GnssStatus) {
                total = status.satelliteCount
                strong = (0 until status.satelliteCount).count { status.getCn0DbHz(it) > 20f }
            }
            override fun onFirstFix(ttffMillis: Int) { fix = true }
        }
        val handler = Handler(Looper.getMainLooper())
        withContext(Dispatchers.Main) { lm.registerGnssStatusCallback(cb, handler) }
        withTimeoutOrNull(120_000) { while (!fix && strong < 4) delay(1_000) }
        withContext(Dispatchers.Main) { lm.unregisterGnssStatusCallback(cb) }
        val ok = fix || strong >= 4
        return DiagResult(if (ok) DiagStatus.PASS else DiagStatus.FAIL,
            "Thấy $total vệ tinh, $strong vệ tinh C/N0 > 20 dB-Hz" + if (fix) ", đã định vị" else "")
    }
}

object CellTest : DiagTest {
    override val id = "cell"
    override val title = "4G / SIM"

    override suspend fun run(context: Context): DiagResult {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
            return DiagResult(DiagStatus.SKIP, "Máy không có 4G")
        }
        val tm = context.getSystemService(TelephonyManager::class.java)
        return when (tm.simState) {
            TelephonyManager.SIM_STATE_READY -> {
                val op = tm.networkOperatorName.orEmpty()
                DiagResult(if (op.isNotBlank()) DiagStatus.PASS else DiagStatus.FAIL,
                    "SIM sẵn sàng, mạng: ${op.ifBlank { "chưa có sóng" }}")
            }
            TelephonyManager.SIM_STATE_ABSENT -> DiagResult(DiagStatus.SKIP, "Không có SIM")
            else -> DiagResult(DiagStatus.FAIL, "SIM chưa sẵn sàng (trạng thái ${tm.simState})")
        }
    }
}

object BluetoothTest : DiagTest {
    override val id = "bt"
    override val title = "Bluetooth"
    override val hint = "FYT dùng module Bluetooth riêng; nếu Android không thấy, mở màn Debug, " +
        "lọc module 2 rồi kết nối điện thoại để xem mã nào đổi."

    @SuppressLint("MissingPermission")
    override suspend fun run(context: Context): DiagResult {
        val ad = context.getSystemService(BluetoothManager::class.java)?.adapter
            ?: return DiagResult(DiagStatus.SKIP, "Android không thấy Bluetooth (FYT dùng module riêng)")
        val on = runCatching { ad.isEnabled }.getOrDefault(false)
        return DiagResult(if (on) DiagStatus.PASS else DiagStatus.CONFIRM,
            if (on) "Bluetooth Android đang bật" else "Bluetooth Android tắt. Kiểm bằng app Bluetooth của FYT")
    }
}

object MicTest : DiagTest {
    override val id = "mic"
    override val title = "Micro"
    override val kind = DiagKind.CONFIRM
    override val hint = "Im lặng 2 giây đầu, rồi nói to trong 3 giây sau. App sẽ phát lại để bạn nghe."
    override val permissions = listOf(Manifest.permission.RECORD_AUDIO)

    @SuppressLint("MissingPermission")
    override suspend fun run(context: Context): DiagResult = withContext(Dispatchers.IO) {
        if (!context.granted(Manifest.permission.RECORD_AUDIO)) return@withContext DiagResult(DiagStatus.SKIP, "Chưa cấp quyền micro")
        val rate = 16_000
        val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate))
        if (rec.state != AudioRecord.STATE_INITIALIZED) return@withContext DiagResult(DiagStatus.FAIL, "Không mở được micro (đang bị Bluetooth chiếm?)")
        val pcm = ShortArray(rate * 5)
        rec.startRecording()
        var off = 0
        while (off < pcm.size) {
            val n = rec.read(pcm, off, minOf(1024, pcm.size - off))
            if (n <= 0) break
            off += n
        }
        rec.stop(); rec.release()
        val quiet = dbfs(pcm, 0, rate * 2)
        val loud = dbfs(pcm, rate * 2, rate * 5)
        playback(pcm, rate)
        val diff = loud - quiet
        DiagResult(if (diff >= 10) DiagStatus.CONFIRM else DiagStatus.FAIL,
            "Im lặng %.0f dBFS, khi nói %.0f dBFS (chênh %.0f dB). Bạn có nghe lại rõ không?".format(quiet, loud, diff))
    }

    private fun dbfs(a: ShortArray, from: Int, to: Int): Double {
        var s = 0.0
        for (i in from until to) s += a[i].toDouble() * a[i]
        val rms = sqrt(s / maxOf(1, to - from))
        return 20 * log10(maxOf(rms, 1.0) / 32768.0)
    }

    private fun playback(pcm: ShortArray, rate: Int) {
        val t = AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT, pcm.size * 2, AudioTrack.MODE_STATIC)
        t.write(pcm, 0, pcm.size)
        t.play()
        Thread.sleep(pcm.size * 1000L / rate + 200)
        t.release()
    }
}

object SpeakerTest : DiagTest {
    override val id = "speaker"
    override val title = "Loa trái / phải"
    override val kind = DiagKind.CONFIRM
    override val hint = "App phát tiếng 1 kHz: 1,5 giây bên TRÁI rồi 1,5 giây bên PHẢI."

    override suspend fun run(context: Context): DiagResult = withContext(Dispatchers.IO) {
        val rate = 44_100
        val n = (rate * 1.5).toInt()
        val buf = ShortArray(n * 2 * 2) // stereo, trái rồi phải
        for (i in 0 until n) {
            val v = (sin(2 * PI * 1000 * i / rate) * 12_000).toInt().toShort()
            buf[2 * i] = v                     // nửa đầu: chỉ kênh trái
            buf[2 * (n + i) + 1] = v           // nửa sau: chỉ kênh phải
        }
        val t = AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT, buf.size * 2, AudioTrack.MODE_STATIC)
        t.write(buf, 0, buf.size)
        t.play()
        Thread.sleep(3_200)
        t.release()
        DiagResult(DiagStatus.CONFIRM, "Bạn có nghe trái trước, phải sau không? (Fader trước/sau nằm trong MCU, không kiểm được)")
    }
}

/**
 * Firmware ký bằng khóa nào: đọc chữ ký gói hệ thống "android" (chỉ đọc). Khớp khóa platform
 * thử nghiệm công khai của AOSP = có thể làm bản DoorAlert chạy như app hệ thống (android.uid.system).
 */
object FirmwareKeyTest : DiagTest {
    override val id = "firmware_key"
    override val title = "Khóa ký firmware (bản app hệ thống)"
    override val hint = "Chỉ đọc chữ ký của hệ thống, không thay đổi gì. KHỚP = DoorAlert có thể làm bản app hệ thống " +
        "(ô YouTube Music / Maps như launcher gốc, tự ẩn cửa sổ nổi)."

    override suspend fun run(context: Context): DiagResult {
        val pm = context.packageManager
        fun sha(pkg: String): String? = runCatching {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()?.let(PlatformKey::sha256)
        }.getOrNull()
        val sys = sha("android") ?: return DiagResult(DiagStatus.SKIP, "Không đọc được chữ ký của gói hệ thống android")
        val syu = sha("com.syu.ms")
        val syuText = when (syu) { null -> "không có"; sys -> "cùng khóa"; else -> "khóa khác" }
        val match = PlatformKey.isAospTestKey(sys)
        Log.i("DoorAlert", "Khóa firmware: $sys tags=${Build.TAGS} com.syu.ms=$syuText khớp AOSP=$match")
        return DiagResult(
            if (match) DiagStatus.PASS else DiagStatus.FAIL,
            "Khớp khóa AOSP công khai: ${if (match) "CÓ" else "KHÔNG"} · khóa ${PlatformKey.short(sys)} · " +
                "nhãn ${Build.TAGS} · com.syu.ms: $syuText",
        )
    }
}

object VoltageTest : DiagTest {
    override val id = "voltage"
    override val title = "Điện áp ắc quy"
    override val hint = "Cần khai báo mã điện áp ở màn Cửa (mục Tín hiệu khác) sau khi tìm bằng Debug."

    override suspend fun run(context: Context): DiagResult {
        val sig = Graph.profiles(context).profile.value.voltage
            ?: return DiagResult(DiagStatus.SKIP, "Chưa khai báo mã điện áp")
        val src = Graph.source(context)
        src.listen(listOf(sig.key)); src.start()
        val live = Graph.live(context)
        val v = withTimeoutOrNull(5_000) {
            var x: Double? = null
            while (x == null) { x = live[sig.key]?.let(sig::read); if (x == null) delay(200) }
            x
        }
        src.stopListening(listOf(sig.key))
        v ?: return DiagResult(DiagStatus.FAIL, "Không nhận được mã ${sig.key}")
        return DiagResult(if (v in 11.5..14.8) DiagStatus.PASS else DiagStatus.FAIL, "%.1f V".format(v))
    }
}

object ReverseCameraTest : DiagTest {
    override val id = "rearcam"
    override val title = "Camera lùi"
    override val kind = DiagKind.CONFIRM
    override val hint = "Đạp phanh, vào số R (xe đứng yên). Có hình camera không?"
    override suspend fun run(context: Context) =
        DiagResult(DiagStatus.CONFIRM, "Camera FYT đi qua cổng AV/MCU, Android không thấy được. Xác nhận bằng mắt.")
}

object IllTest : DiagTest {
    override val id = "ill"
    override val title = "Đèn nền (dây ILL)"
    override val kind = DiagKind.CONFIRM
    override val hint = "Bật đèn pha: màn hình có tối đi / phím có sáng không? Mã liên quan tìm ở Debug (module 0)."
    override suspend fun run(context: Context) = DiagResult(DiagStatus.CONFIRM, "Xác nhận bằng mắt.")
}

object RadioTest : DiagTest {
    override val id = "radio"
    override val title = "Radio"
    override val kind = DiagKind.CONFIRM
    override val hint = "Mở app Radio của máy, chuyển vài đài. Có tiếng rõ không? (Debug: module 1 sẽ đổi theo tần số)"
    override suspend fun run(context: Context) = DiagResult(DiagStatus.CONFIRM, "Radio nằm trong MCU; xác nhận bằng tai.")
}

object TouchTest : DiagTest {
    override val id = "touch"
    override val title = "Cảm ứng (lưới 8×5 + đa chạm)"
    override val kind = DiagKind.SCREEN
    override suspend fun run(context: Context) = DiagResult(DiagStatus.SKIP, "Chạy từ màn hình riêng")
}

object DisplayTest : DiagTest {
    override val id = "display"
    override val title = "Màn hình (điểm chết, sọc)"
    override val kind = DiagKind.SCREEN
    override suspend fun run(context: Context) = DiagResult(DiagStatus.SKIP, "Chạy từ màn hình riêng")
}

object KeysTest : DiagTest {
    override val id = "keys"
    override val title = "Phím vô lăng, phím cứng"
    override val kind = DiagKind.SCREEN
    override suspend fun run(context: Context) = DiagResult(DiagStatus.SKIP, "Chạy từ màn hình riêng")
}
