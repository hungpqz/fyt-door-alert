package com.fytcan.dooralert.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.fytcan.core.AppStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Kho ứng dụng: tải danh sách app (apps.json, có danh sách dự phòng trong core), đọc bản mới nhất của từng app,
 * so với bản đang cài; bấm Cài / Cập nhật thì tải APK và mở trình cài của Android (người dùng xác nhận một lần).
 */
object AppStoreManager {
    private const val TAG = "DoorAlert"

    sealed interface Phase {
        data object Idle : Phase
        data class Downloading(val percent: Int) : Phase
        data object WaitingUser : Phase
        data class Error(val message: String) : Phase
    }

    data class Row(
        val entry: AppStore.Entry,
        val installedCode: Long? = null,
        val installedName: String? = null,
        val latest: AppStore.Version? = null,
        val phase: Phase = Phase.Idle,
    ) {
        val status: AppStore.Status get() = AppStore.status(installedCode, latest?.versionCode)
    }

    data class State(val loading: Boolean = false, val rows: List<Row> = emptyList(), val note: String? = null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(State(rows = AppStore.DEFAULT.map { Row(it) }))
    val state: StateFlow<State> = _state

    /** Tải lại danh sách và bản mới nhất của từng app. */
    fun refresh(c: Context) {
        val app = c.applicationContext
        if (_state.value.loading) return
        _state.value = _state.value.copy(loading = true, note = null)
        scope.launch {
            val remote = runCatching { AppStore.parseCatalog(text(AppStore.CATALOG_URL)) }
                .onFailure { Log.w(TAG, "Kho ứng dụng: không tải được apps.json", it) }.getOrNull()
            val entries = AppStore.merge(remote)
            val rows = entries.map { e ->
                async {
                    val v = runCatching { AppStore.parseVersion(text(e.version)) }.getOrNull()
                    val old = _state.value.rows.firstOrNull { it.entry.pkg == e.pkg }
                    installed(app, e.pkg).let { (code, name) ->
                        Row(e, code, name, v, old?.phase?.takeIf { it is Phase.Downloading || it is Phase.WaitingUser } ?: Phase.Idle)
                    }
                }
            }.awaitAll()
            _state.value = State(
                loading = false, rows = rows,
                note = if (remote == null) "Chưa tải được danh sách mới, đang dùng danh sách có sẵn." else null,
            )
        }
    }

    /** Đọc lại bản đang cài (vd. sau khi cài xong hoặc gỡ). */
    fun recheckInstalled(c: Context) {
        val app = c.applicationContext
        _state.value = _state.value.copy(rows = _state.value.rows.map { r ->
            installed(app, r.entry.pkg).let { (code, name) -> r.copy(installedCode = code, installedName = name) }
        })
    }

    private fun installed(c: Context, pkg: String): Pair<Long?, String?> = runCatching {
        val pi = c.packageManager.getPackageInfo(pkg, 0)
        pi.longVersionCode to pi.versionName
    }.getOrDefault(null to null)

    private fun update(pkg: String, f: (Row) -> Row) {
        _state.value = _state.value.copy(rows = _state.value.rows.map { if (it.entry.pkg == pkg) f(it) else it })
    }

    /**
     * Bản hệ thống có quyền INSTALL_PACKAGES: phiên cài chạy luôn, không hiện bảng xác nhận.
     * Bản thường: Android hỏi người dùng một lần mỗi lần cài.
     */
    fun silent(c: Context): Boolean =
        c.checkSelfPermission("android.permission.INSTALL_PACKAGES") == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Cài hoặc cập nhật app [pkg]. */
    fun install(c: Context, pkg: String) {
        val app = c.applicationContext
        val row = _state.value.rows.firstOrNull { it.entry.pkg == pkg } ?: return
        val v = row.latest ?: run { update(pkg) { it.copy(phase = Phase.Error("Chưa đọc được bản mới nhất, bấm Làm mới.")) }; return }
        if (!silent(app) && !app.packageManager.canRequestPackageInstalls()) {
            update(pkg) { it.copy(phase = Phase.Error("Cần cho phép DoorAlert cài ứng dụng: bật lên rồi bấm lại.")) }
            app.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        scope.launch {
            runCatching {
                val f = File(app.cacheDir, "store-$pkg.apk")
                download(AppStore.apkUrl(row.entry.version, v.apk), f) { pct -> update(pkg) { it.copy(phase = Phase.Downloading(pct)) } }
                val info = app.packageManager.getPackageArchiveInfo(f.path, 0) ?: error("File tải về không phải APK")
                check(info.packageName == pkg) { "APK là gói ${info.packageName}, không phải $pkg" }
                update(pkg) { it.copy(phase = Phase.WaitingUser) }
                startSession(app, f, pkg)
            }.onFailure {
                Log.e(TAG, "Kho ứng dụng: cài $pkg lỗi", it)
                update(pkg) { r -> r.copy(phase = Phase.Error("Cài lỗi: ${it.message}")) }
            }
        }
    }

    fun open(c: Context, pkg: String) {
        c.packageManager.getLaunchIntentForPackage(pkg)?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Gỡ app (Android hỏi xác nhận). */
    fun uninstall(c: Context, pkg: String) {
        c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    internal fun onInstallStatus(c: Context, pkg: String, status: Int, msg: String?) {
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> { update(pkg) { it.copy(phase = Phase.Idle) }; recheckInstalled(c) }
            PackageInstaller.STATUS_PENDING_USER_ACTION -> update(pkg) { it.copy(phase = Phase.WaitingUser) }
            PackageInstaller.STATUS_FAILURE_ABORTED -> update(pkg) { it.copy(phase = Phase.Error("Đã hủy cài đặt")) }
            else -> update(pkg) { it.copy(phase = Phase.Error("Cài không được (mã $status): ${msg ?: ""}")) }
        }
    }

    private suspend fun startSession(c: Context, f: File, pkg: String) = withContext(Dispatchers.IO) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            .apply { setAppPackageName(pkg) }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("app.apk", 0, f.length()).use { out ->
                f.inputStream().use { it.copyTo(out) }
                s.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val cb = PendingIntent.getBroadcast(c, id,
                Intent(c, InstallResultReceiver::class.java).putExtra(InstallResultReceiver.EXTRA_STORE_PKG, pkg), flags)
            s.commit(cb.intentSender)
        }
    }

    private fun text(url: String): String = open(url).inputStream.bufferedReader().use { it.readText() }

    private fun download(url: String, dst: File, progress: (Int) -> Unit) {
        val conn = open(url)
        val total = conn.contentLengthLong
        conn.inputStream.use { input ->
            dst.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var last = -1
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    val pct = if (total > 0) (done * 100 / total).toInt() else 0
                    if (pct != last) { last = pct; progress(pct) }
                }
            }
        }
    }

    /** GitHub chuyển hướng tải file sang máy chủ khác: tự theo tối đa 5 lần. */
    private fun open(url: String): HttpURLConnection {
        var u = url
        repeat(5) {
            val c = (URL(u).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000; readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DoorAlert-appstore")
            }
            val code = c.responseCode
            if (code in 300..399) {
                u = c.getHeaderField("Location")?.let { URL(URL(u), it).toString() } ?: error("Chuyển hướng không có địa chỉ")
                c.disconnect()
            } else {
                check(code == 200) { "HTTP $code" }
                return c
            }
        }
        error("Chuyển hướng quá nhiều")
    }
}
