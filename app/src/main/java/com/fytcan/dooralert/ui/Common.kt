package com.fytcan.dooralert.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fytcan.core.CanKey
import com.fytcan.core.ConnectionState
import com.fytcan.dooralert.alert.DoorAlertService

/** Bộ mã dùng khi Học nhanh / Wizard: đủ rộng để bắt mã cửa mà đăng ký chỉ mất vài giây. */
object ScanSets {
    val learn: List<CanKey> =
        (0..17).flatMap { m -> (0..255).map { CanKey(m, it) } } +
            (256..1199).map { CanKey(7, it) }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
fun Pill(text: String, color: Color) {
    Text(
        text,
        color = Color.White,
        modifier = Modifier
            .background(color, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
fun InfoCard(title: String, body: String, color: Color = Color(0xFFFFF3E0)) {
    Card(colors = CardDefaults.cardColors(containerColor = color), modifier = Modifier.padding(vertical = 6.dp)) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = Color(0xFF3E2723))
            if (body.isNotEmpty()) Text(body, color = Color(0xFF3E2723))
        }
    }
}

@Composable
fun IntField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { it.isDigit() || it == '-' }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
fun DecField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { it.isDigit() || it == '-' || it == '.' }) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

fun ConnectionState.vi(): String = DoorAlertService.describe(this)

val Green = Color(0xFF2E7D32)
val Red = Color(0xFFC62828)
val Grey = Color(0xFF757575)
val Amber = Color(0xFFEF6C00)
