package com.pouya.povia.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pouya.povia.R
import com.pouya.povia.data.AppSettings
import com.pouya.povia.data.AssistantState
import com.pouya.povia.data.PendingAction
import com.pouya.povia.data.ReplyMode
import com.pouya.povia.data.UiState
import com.pouya.povia.ui.theme.PoviaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeScreen(
    ui: UiState,
    settings: AppSettings,
    standbyOn: Boolean,
    onMic: () -> Unit,
    onSubmit: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleStandby: () -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onClearHistory: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    var input by rememberSaveable { mutableStateOf("") }
    var showTyping by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    fun send() {
        if (input.isNotBlank()) {
            onSubmit(input)
            input = ""
            focus.clearFocus()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF04201A), PoviaColors.Bg, Color(0xFF020906))))
            .systemBarsPadding()
            .imePadding()
    ) {
        Hills(Modifier.align(Alignment.BottomCenter))

        Column(Modifier.fillMaxSize()) {
            // top bar
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(48.dp))
                Text(
                    "POVIA", color = PoviaColors.Mint, fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Default.Settings, contentDescription = "تنظیمات", tint = PoviaColors.Mint)
                }
            }

            // hero + texts
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                HeroOrb(ui.state)
                Spacer(Modifier.height(10.dp))
                val title = when (ui.state) {
                    AssistantState.LISTENING -> "دارم گوش می‌دم…"
                    AssistantState.PROCESSING -> "در حال فکر کردن…"
                    AssistantState.EXECUTING -> "در حال اجرا…"
                    AssistantState.READY -> "سلام!"
                }
                Text(title, color = PoviaColors.Text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                val shown = if (ui.state == AssistantState.LISTENING && ui.partial.isNotBlank()) ui.partial else ui.recognized
                if (shown.isBlank() && ui.reply.isBlank()) {
                    Text(
                        "من اینجام، بگو چطور کمکت کنم…", color = PoviaColors.TextDim,
                        style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                if (shown.isNotBlank()) {
                    Text(
                        "«$shown»", color = PoviaColors.TextDim, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp)
                    )
                }
                if (ui.reply.isNotBlank() && settings.replyMode != ReplyMode.VOICE_ONLY) {
                    Text(
                        ui.reply, color = PoviaColors.Mint, textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)
                    )
                }

                val pending = ui.pending
                if (pending != null) {
                    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = onConfirm,
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = RoundedCornerShape(25.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PoviaColors.Mint, contentColor = PoviaColors.Bg)
                        ) {
                            Text(
                                when (pending) {
                                    is PendingAction.Call -> "تأیید تماس با ${pending.name}"
                                    is PendingAction.SendMessage -> "تأیید ارسال به ${pending.name}"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(onClick = onCancel, modifier = Modifier.height(50.dp), shape = RoundedCornerShape(25.dp)) {
                            Text("لغو", color = PoviaColors.Text)
                        }
                    }
                }
                if (ui.needsAccessibility) {
                    TextButton(onClick = onOpenAccessibility) {
                        Text("برای این کار «دسترسی‌پذیری» را فعال کن ←", color = PoviaColors.Warn)
                    }
                }
                ui.error?.let { err ->
                    Text(err, color = PoviaColors.Warn, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                    TextButton(onClick = onMic) { Text("تلاش مجدد", color = PoviaColors.Mint) }
                }
            }

            // typing row
            AnimatedVisibility(showTyping) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("فرمان را تایپ کن…", color = PoviaColors.TextDim) },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PoviaColors.Mint,
                            unfocusedBorderColor = PoviaColors.Mint.copy(alpha = 0.25f),
                            cursorColor = PoviaColors.Mint,
                            focusedTextColor = PoviaColors.Text,
                            unfocusedTextColor = PoviaColors.Text
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() })
                    )
                    IconButton(onClick = { send() }) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "ارسال", tint = PoviaColors.Mint)
                    }
                }
            }

            // history
            AnimatedVisibility(showHistory) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xE60C241A),
                    border = BorderStroke(1.dp, PoviaColors.Mint.copy(alpha = 0.18f))
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("فرمان‌های اخیر", color = PoviaColors.Mint, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (ui.history.isNotEmpty()) {
                                TextButton(onClick = onClearHistory) { Text("پاک کردن", color = PoviaColors.TextDim) }
                            }
                        }
                        if (ui.history.isEmpty()) {
                            Text("هنوز فرمانی ثبت نشده.", color = PoviaColors.TextDim)
                        } else {
                            LazyColumn(Modifier.heightIn(max = 230.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(ui.history) { h ->
                                    Column {
                                        Row {
                                            Text(h.command, color = PoviaColors.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                            Text(timeFmt.format(Date(h.time)), color = PoviaColors.TextDim, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Text(h.reply, color = PoviaColors.TextDim, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // bottom navigation
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                shape = RoundedCornerShape(36.dp),
                color = Color(0xCC081C14),
                border = BorderStroke(1.dp, PoviaColors.Mint.copy(alpha = 0.22f))
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NavButton(Icons.Default.Keyboard, "تایپ", showTyping) { showTyping = !showTyping }
                    NavButton(Icons.Default.History, "تاریخچه", showHistory) { showHistory = !showHistory }
                    MicNav(ui.state, onMic)
                    NavButton(Icons.Default.Explore, "آماده‌باش", standbyOn, onToggleStandby)
                    NavButton(Icons.Default.Settings, "تنظیمات", false, onOpenSettings)
                }
            }
        }
    }
}

@Composable
private fun NavButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(if (active) PoviaColors.Mint.copy(alpha = 0.18f) else Color(0x33123528))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (active) PoviaColors.Mint else PoviaColors.TextDim, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun MicNav(state: AssistantState, onClick: () -> Unit) {
    val listening = state == AssistantState.LISTENING
    val t = rememberInfiniteTransition(label = "mic")
    val pulse by t.animateFloat(
        1f, if (listening) 1.25f else 1f,
        infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "pulse"
    )
    Box(Modifier.size(78.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(70.dp).scale(pulse).background(PoviaColors.Mint.copy(alpha = 0.14f), CircleShape))
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color(0xFF12452F), Color(0xFF06241A))))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(64.dp).background(Color.Transparent, CircleShape))
            Icon(
                if (listening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = "میکروفون",
                tint = if (listening) PoviaColors.Warn else PoviaColors.Mint,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

/** Soft mountain silhouettes behind the bottom area (decoration only). */
@Composable
private fun Hills(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(260.dp)) {
        val w = size.width
        val h = size.height
        fun hill(base: Float, amp: Float, shift: Float, color: Color) {
            val p = Path()
            p.moveTo(0f, h)
            var x = 0f
            while (x <= w) {
                p.lineTo(x, base + amp * sin(x / w * 5.2f + shift))
                x += 8f
            }
            p.lineTo(w, h)
            p.close()
            drawPath(p, color)
        }
        hill(h * 0.45f, 26f, 0.4f, Color(0x2214A36B))
        hill(h * 0.62f, 22f, 2.1f, Color(0x3310734C))
        hill(h * 0.78f, 18f, 4.0f, Color(0x4408281C))
    }
}

/** The logo orb. Each state has its own effect: orbit (ready), sound bars (listening), ring (thinking), waves (speaking). */
@Composable
private fun HeroOrb(state: AssistantState) {
    val t = rememberInfiniteTransition(label = "orb")
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "phase")
    val pulse by t.animateFloat(
        0.97f, 1.04f,
        infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    Box(Modifier.fillMaxWidth().height(270.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = 105.dp.toPx()
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(PoviaColors.Mint.copy(alpha = if (state == AssistantState.LISTENING) 0.32f else 0.20f), Color.Transparent),
                    center = c, radius = r * 1.9f
                ),
                radius = r * 1.9f, center = c
            )
            when (state) {
                AssistantState.READY -> {
                    val a = phase * 2f * PI.toFloat()
                    drawCircle(PoviaColors.Mint, radius = 4.dp.toPx(), center = Offset(c.x + cos(a) * r * 1.25f, c.y + sin(a) * r * 0.42f))
                }
                AssistantState.LISTENING -> {
                    val bw = 5.dp.toPx()
                    for (i in 0 until 7) {
                        val hgt = (22f + 70f * abs(sin(phase * 2f * PI.toFloat() * 1.0f + i * 0.8f))) * density / 2.6f
                        val dx = r * 1.15f + i * 14.dp.toPx()
                        for (side in listOf(-1f, 1f)) {
                            drawLine(
                                PoviaColors.Mint.copy(alpha = 1f - i * 0.1f),
                                Offset(c.x + side * dx, c.y - hgt / 2), Offset(c.x + side * dx, c.y + hgt / 2),
                                strokeWidth = bw, cap = StrokeCap.Round
                            )
                        }
                    }
                }
                AssistantState.PROCESSING -> {
                    rotate(phase * 360f, pivot = c) {
                        drawArc(
                            color = PoviaColors.Mint, startAngle = 0f, sweepAngle = 110f, useCenter = false,
                            topLeft = Offset(c.x - r * 1.15f, c.y - r * 1.15f),
                            size = androidx.compose.ui.geometry.Size(r * 2.3f, r * 2.3f),
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    for (i in 0 until 4) {
                        val a = (phase + i * 0.25f) * 2f * PI.toFloat()
                        drawCircle(PoviaColors.Mint.copy(alpha = 0.6f), 2.5.dp.toPx(), Offset(c.x + cos(a) * r * 1.45f, c.y + sin(a) * r * 1.45f))
                    }
                }
                AssistantState.EXECUTING -> {
                    for (k in 0 until 3) {
                        val p = Path()
                        val base = c.y + r * 1.05f + k * 9.dp.toPx()
                        var x = 0f
                        p.moveTo(0f, base)
                        while (x <= size.width) {
                            p.lineTo(x, base + (14f - k * 3f) * sin(x / size.width * 12.5f + phase * 6.2832f + k))
                            x += 6f
                        }
                        drawPath(p, PoviaColors.Mint.copy(alpha = 0.55f - k * 0.15f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                    }
                }
            }
        }
        Image(
            painter = painterResource(R.drawable.povia_logo),
            contentDescription = "POVIA",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(230.dp).scale(pulse)
        )
    }
}
