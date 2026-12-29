package com.fytcan.dooralert.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import com.fytcan.core.assistant.CustomCommand
import com.fytcan.core.assistant.SavedPlace
import com.fytcan.core.assistant.XiaozhiOta
import com.fytcan.dooralert.assistant.Assistant
import com.fytcan.dooralert.assistant.AssistantPrefs
import androidx.compose.foundation.layout.height
import com.fytcan.dooralert.assistant.MicStreamer
import androidx.compose.foundation.background
import com.fytcan.dooralert.assistant.AssistantService
import com.fytcan.dooralert.assistant.AsstState

@Composable
fun AssistantScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val prefs = AssistantPrefs.get(ctx)
    val session = Assistant.session(ctx)
    val state by session.state.collectAsState()
    val lines by session.lines.collectAsState()
    val places by prefs.places.collectAsState()
    val custom by prefs.custom.collectAsState()
    val floating by prefs.floatingButton.collectAsState()

    var micOk by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { micOk = it }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        InfoCard(
            "Trợ lý giọng nói Xiaozhi",
            "Nói chuyện với AI qua máy chủ xiaozhi.me (miễn phí cho cá nhân, không cần khóa API). " +
                "Thử: \"mở bài Lạc trôi\", \"chỉ đường về nhà\", \"chỉ đường đến Hồ Gươm\", \"to lên chút\", " +
                "\"mở YouTube xem tin tức\", \"xe có cửa nào mở không\", hoặc hỏi gì cũng được.",
            Color(0xFFE3F2FD),
        )

        SectionTitle("Trạng thái")
        val (txt, color) = when (val s = state) {
            AsstState.Idle -> "Sẵn sàng" to Color(0xFF607D8B)
            AsstState.Connecting -> "Đang kết nối…" to Color(0xFF546E7A)
            is AsstState.NeedActivation -> "Chờ kích hoạt" to Color(0xFFF57C00)
            AsstState.Listening -> "Đang nghe" to Color(0xFFD32F2F)
            AsstState.Thinking -> "Đang nghĩ" to Color(0xFF1976D2)
            AsstState.Speaking -> "Đang trả lời" to Color(0xFF388E3C)
            is AsstState.Error -> "Lỗi: ${s.message}" to Color(0xFF6D4C41)
        }
        Pill(txt, color)
        (state as? AsstState.NeedActivation)?.let { a ->
            InfoCard(
                "Mã kích hoạt: ${a.code}",
                "1. Vào xiaozhi.me trên điện thoại, đăng nhập.\n2. Bảng điều khiển → Thêm thiết bị → nhập ${a.code}.\n" +
                    "3. App tự nhận khi xong (chờ tối đa 5 phút). Ở đó cũng chỉnh được giọng đọc, ngôn ngữ (chọn tiếng Việt), vai trò của trợ lý.",
            )
        }
        Spacer(Modifier.padding(4.dp))
        Button(
            onClick = { if (!micOk) askMic.launch(Manifest.permission.RECORD_AUDIO) else AssistantService.talk(ctx) },
            Modifier.fillMaxWidth(),
        ) {
            Text(when {
                !micOk -> "Cấp quyền Micro"
                state == AsstState.Idle || state is AsstState.Error -> "🎤  Bấm để nói"
                state == AsstState.Speaking -> "Nói chen"
                else -> "Dừng"
            }, fontSize = 20.sp)
        }
        if (lines.isNotEmpty()) {
            Column(Modifier.padding(top = 8.dp)) {
                lines.takeLast(8).forEach { l ->
                    Text((if (l.fromUser) "Anh: " else "Xiaozhi: ") + l.text,
                        fontWeight = if (l.fromUser) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }

        SectionTitle("Độ nhạy micro")
        MicSensitivity()

        SectionTitle("Cách gọi trợ lý")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Nút micro nổi trên mọi màn", Modifier.weight(1f))
            Switch(checked = floating, onCheckedChange = {
                prefs.setFloating(it)
                if (it) {
                    if (!Settings.canDrawOverlays(ctx)) ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    AssistantService.ensure(ctx)
                }
            })
        }
        Text("• Biểu tượng \"Xiaozhi\" trong danh sách app: kéo ra màn chính, bấm là nói ngay.")
        Text("• Phím giọng nói trên vô lăng: vào Gán phím xe, chọn \"Trợ lý Xiaozhi\".")
        OutlinedButton(onClick = { go(Screen.KeyMap) }, Modifier.fillMaxWidth()) { Text("Gán phím vô lăng") }
        var cont by remember { mutableStateOf(prefs.continueConversation) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Trả lời xong thì nghe tiếp (hội thoại liên tục)", Modifier.weight(1f))
            Switch(checked = cont, onCheckedChange = { cont = it; prefs.continueConversation = it })
        }

        // Mặc định app khác TẠM DỪNG khi bấm Xiaozhi (phát lại khi xong); công tắc này chỉ để giảm nhỏ.
        var duckOnly by remember { mutableStateOf(!prefs.muteOthers) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Chỉ giảm nhỏ app khác thay vì tạm dừng (mặc định: tạm dừng, phát lại khi Xiaozhi xong)", Modifier.weight(1f))
            Switch(checked = duckOnly, onCheckedChange = { duckOnly = it; prefs.muteOthers = !it })
        }

        FytVolumeCard()

        SectionTitle("Địa chỉ đã lưu")
        SavedPlace.entries.forEach { p ->
            var v by remember(places) { mutableStateOf(places[p].orEmpty()) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(v, { v = it }, label = { Text(p.labelVi + if (p.mapsLabel != null) " (trống = theo Google Maps)" else "") }, singleLine = true, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = { prefs.setPlace(p, v) }, enabled = v.trim() != places[p].orEmpty()) { Text("Lưu") }
            }
        }
        Text("Để trống Nhà và Công ty thì dùng Nhà riêng / Cơ quan đã lưu trong Google Maps (đăng nhập cùng tài khoản trên màn). " +
            "Trường không có nhãn chuẩn trong Maps nên cần nhập. Nhập tay thì địa chỉ ở đây được ưu tiên.", color = Color.Gray)

        SectionTitle("Lệnh tùy chỉnh (mở app)")
        custom.forEachIndexed { i, c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("\"${c.phrase}\" → ${c.appLabel}", Modifier.weight(1f))
                TextButton(onClick = { prefs.setCustom(custom.filterIndexed { j, _ -> j != i }) }) { Text("Xóa") }
            }
        }
        var phrase by remember { mutableStateOf("") }
        var picking by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(phrase, { phrase = it }, label = { Text("Câu nói, vd: mở camera hành trình") },
                singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Button(onClick = { picking = true }, enabled = phrase.isNotBlank()) { Text("Chọn app") }
        }
        if (picking) AppPickerDialog(onDismiss = { picking = false }) { pkg, label ->
            prefs.setCustom(custom + CustomCommand(phrase.trim(), pkg, label))
            phrase = ""; picking = false
        }

        SectionTitle("Điều hòa")
        Text("Xiaozhi chỉnh được điều hòa (nhiệt độ, quạt, AC, gió trong/ngoài…) khi công tắc \"Cho phép gửi lệnh điều hòa\" " +
            "trong Cài đặt đang bật, và CHỈ với các lệnh anh đã thử và xác nhận \"có hoạt động\" ở đó.", color = Color.Gray)

        SectionTitle("Nâng cao")
        var ota by remember { mutableStateOf(prefs.otaUrl) }
        OutlinedTextField(ota, { ota = it }, label = { Text("Địa chỉ OTA máy chủ") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { prefs.otaUrl = ota }, enabled = ota != prefs.otaUrl) { Text("Lưu") }
            OutlinedButton(onClick = { ota = XiaozhiOta.DEFAULT_URL; prefs.otaUrl = ota }) { Text("Về xiaozhi.me") }
        }
        Text("Mã thiết bị: ${prefs.mac}", color = Color.Gray)
        var confirmReset by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { confirmReset = true }) { Text("Tạo thiết bị mới (gắn lại tài khoản)") }
        if (confirmReset) AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Tạo thiết bị mới?") },
            text = { Text("App sẽ có mã thiết bị mới và phải nhập lại mã kích hoạt trên xiaozhi.me.") },
            confirmButton = { Button(onClick = { session.stop(); prefs.resetIdentity(); confirmReset = false }) { Text("Tạo mới") } },
            dismissButton = { OutlinedButton(onClick = { confirmReset = false }) { Text("Hủy") } },
        )
        Spacer(Modifier.padding(24.dp))
    }
}

@Composable
private fun AppPickerDialog(onDismiss: () -> Unit, onPick: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val apps = remember {
        val pm = ctx.packageManager
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Mở app nào?") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(apps) { (pkg, label) ->
                    Text(label, Modifier.fillMaxWidth().clickable { onPick(pkg, label) }.padding(vertical = 10.dp), fontSize = 18.sp)
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {},
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Hủy") } },
    )
}

/** Thanh kéo độ nhạy micro + công tắc tự cân + nút thử (thanh mức sau khi tăng, 10 giây). */
@Composable
private fun MicSensitivity() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = AssistantPrefs.get(ctx)
    val gain by prefs.micGain.collectAsState()
    val agc by prefs.micAgc.collectAsState()
    var level by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var testing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Text("Nói nhỏ mà Xiaozhi nghe không rõ thì kéo lên. Cao quá sẽ thu cả tiếng ồn máy, gió.")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("×%.1f".format(gain), Modifier.width(64.dp))
        androidx.compose.material3.Slider(
            value = gain, onValueChange = { prefs.setMicGain(it) },
            valueRange = com.fytcan.core.assistant.MicGain.MIN..com.fytcan.core.assistant.MicGain.MAX,
            modifier = Modifier.weight(1f),
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Tự cân âm lượng + lọc ồn của máy (nếu có)", Modifier.weight(1f))
        Switch(checked = agc, onCheckedChange = { prefs.setMicAgc(it) })
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.OutlinedButton(enabled = !testing, onClick = { testing = true }) {
            Text(if (testing) "Đang nghe… nói thử" else "Thử micro (10 giây)")
        }
        androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        androidx.compose.foundation.layout.Box(
            Modifier.weight(1f).height(14.dp).background(androidx.compose.ui.graphics.Color(0xFFE0E0E0)),
        ) {
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxWidth(level.coerceIn(0f, 1f)).height(14.dp)
                    .background(if (level > 0.95f) androidx.compose.ui.graphics.Color(0xFFC62828) else androidx.compose.ui.graphics.Color(0xFF2E7D32)),
            )
        }
    }
    Text("Nói bình thường thanh nên lên khoảng nửa tới ba phần tư; đỏ là quá to.", fontSize = 12.sp)
    androidx.compose.runtime.LaunchedEffect(testing) {
        if (!testing) return@LaunchedEffect
        val m = MicStreamer(onPacket = {}, onLevel = { level = it }, gain = { prefs.micGain.value }, agc = { prefs.micAgc.value })
        if (m.start()) {
            try { kotlinx.coroutines.delay(10_000) } finally { m.stop() }
        }
        level = 0f
        testing = false
    }
}


/** Âm lượng thật của màn FYT (MCU qua com.syu.ms): trợ lý và phím xe dùng cái này, không dùng âm lượng Android. */
@Composable
private fun FytVolumeCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val vc = com.fytcan.dooralert.bridge.VolumeControl
    androidx.compose.runtime.LaunchedEffect(Unit) { vc.start(ctx) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var maxText by remember { mutableStateOf(vc.max(ctx).toString()) }
    var tick by remember { mutableStateOf(0) }
    SectionTitle("Âm lượng màn FYT")
    val mode = remember(tick) { vc.mode(ctx) }
    Text("Hiện tại: ${vc.level.value ?: "chưa đọc được"} / ${vc.max(ctx)}" +
        (if (vc.muted.value == true) " · đang tắt tiếng" else "") +
        " · cách gửi: " + when (mode) { com.fytcan.core.FytVolume.Mode.STEP -> "từng nấc"
            com.fytcan.core.FytVolume.Mode.ABSOLUTE -> "đặt mức"; null -> "chưa dò (tự dò ở lần chỉnh đầu)" })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { scope.launch { vc.change(ctx, -1); tick++ } }) { Text("− Giảm") }
        OutlinedButton(onClick = { scope.launch { vc.change(ctx, 1); tick++ } }) { Text("+ Tăng") }
        OutlinedButton(onClick = { vc.resetMode(ctx); tick++ }) { Text("Dò lại cách gửi") }
        OutlinedTextField(maxText, { maxText = it.filter(Char::isDigit).take(2) }, label = { Text("Mức tối đa") },
            singleLine = true, modifier = Modifier.width(120.dp))
        OutlinedButton(onClick = { maxText.toIntOrNull()?.let { vc.setMax(ctx, it) }; tick++ }) { Text("Lưu") }
    }
    val step = remember(tick) { vc.step(ctx) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Mỗi lần trợ lý tăng/giảm:")
        for (n in 1..5) androidx.compose.material3.FilterChip(selected = n == step, onClick = { vc.setStep(ctx, n); tick++ },
            label = { Text("$n nấc") })
    }
    vc.log.take(6).forEach { Text(it, fontSize = 12.sp) }
}
