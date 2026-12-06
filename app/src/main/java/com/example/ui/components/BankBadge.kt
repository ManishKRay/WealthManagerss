package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.IndianBanks

/**
 * Renders the original official logo for every Indian bank, digital payment app/wallet
 * (GPay, PhonePe, Paytm, Amazon Pay, BHIM UPI Lite, CRED, MobiKwik, FASTag), and custom bank
 * (via IFSC/name lookup), with bespoke vector Canvas emblems as offline fallback.
 */
@Composable
fun BankLogoBadge(
    bankCode: String,
    bankName: String? = null,
    size: Dp = 40.dp,
    showNameChip: Boolean = false,
    ifscCode: String? = null,
    modifier: Modifier = Modifier
) {
    val preset = IndianBanks.findByCode(bankCode)
    val primary = Color(preset.primaryHex)
    val secondary = Color(preset.secondaryHex)
    val logoUrls = remember(bankCode, bankName, ifscCode) {
        BrandLogoRegistry.bankAndAppLogoUrls(bankCode, bankName, ifscCode)
    }
    val corner = (size * 0.28f).coerceIn(6.dp, 14.dp)
    val innerPad = (size * 0.12f).coerceAtLeast(2.dp)

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(corner))
                .background(
                    if (logoUrls.isNotEmpty() || preset.code == "GPAY") {
                        Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC)))
                    } else {
                        Brush.linearGradient(listOf(primary, primary.copy(alpha = 0.84f)))
                    }
                )
                .border(
                    width = 1.dp,
                    color = if (logoUrls.isNotEmpty()) primary.copy(alpha = 0.35f) else secondary.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(corner)
                ),
            contentAlignment = Alignment.Center
        ) {
            CascadingBrandLogo(
                urls = logoUrls,
                contentDescription = "${bankName?.ifBlank { preset.name } ?: preset.name} logo",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPad)
                    .clip(RoundedCornerShape((corner - 2.dp).coerceAtLeast(3.dp))),
                contentScale = ContentScale.Fit,
                fallback = {
                    BankCanvasFallback(
                        code = preset.code,
                        primary = primary,
                        secondary = secondary,
                        size = size
                    )
                }
            )
        }

        if (showNameChip) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(primary.copy(alpha = 0.14f))
                    .border(1.dp, primary.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = bankName?.ifBlank { preset.shortLabel } ?: preset.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun BankCanvasFallback(
    code: String,
    primary: Color,
    secondary: Color,
    size: Dp
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (code == "GPAY") {
                    Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1F5F9)))
                } else {
                    Brush.linearGradient(listOf(primary, primary.copy(alpha = 0.84f)))
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.70f)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            when (code) {
                    "SBI" -> {
                        // Iconic SBI cyan keyhole circle
                        drawCircle(color = secondary, radius = w * 0.44f, center = Offset(cx, cy))
                        drawCircle(color = primary, radius = w * 0.14f, center = Offset(cx, cy * 0.94f))
                        drawRect(primary, Offset(cx - w * 0.06f, cy), Size(w * 0.12f, h * 0.48f))
                    }
                    "HDFC" -> {
                        // Iconic HDFC red outer frame + white cross + navy center square
                        drawRect(secondary, Offset(w * 0.08f, h * 0.08f), Size(w * 0.84f, h * 0.84f))
                        drawRect(Color.White, Offset(w * 0.27f, h * 0.27f), Size(w * 0.46f, h * 0.46f))
                        drawRect(primary, Offset(w * 0.36f, h * 0.36f), Size(w * 0.28f, h * 0.28f))
                        drawLine(Color.White, Offset(cx, 0f), Offset(cx, h), strokeWidth = w * 0.10f)
                        drawLine(Color.White, Offset(0f, cy), Offset(w, cy), strokeWidth = h * 0.10f)
                    }
                    "ICICI" -> {
                        // Iconic ICICI maroon-orange rising 'i' crest
                        drawCircle(secondary, radius = w * 0.40f, center = Offset(cx, cy), style = Stroke(width = w * 0.12f))
                        drawCircle(Color.White, radius = w * 0.11f, center = Offset(cx, h * 0.27f))
                        drawRoundRect(Color.White, Offset(cx - w * 0.09f, h * 0.44f), Size(w * 0.18f, h * 0.37f), CornerRadius(4f, 4f))
                    }
                    "AXIS" -> {
                        // Iconic Axis geometric burgundy 'A' ribbon
                        val p = Path().apply {
                            moveTo(cx, h * 0.10f)
                            lineTo(w * 0.88f, h * 0.88f)
                            lineTo(w * 0.65f, h * 0.88f)
                            lineTo(cx, h * 0.42f)
                            lineTo(w * 0.35f, h * 0.88f)
                            lineTo(w * 0.12f, h * 0.88f)
                            close()
                        }
                        drawPath(p, Color.White)
                    }
                    "KOTAK" -> {
                        // Iconic Kotak twin infinity rings
                        drawCircle(Color.White, radius = w * 0.22f, center = Offset(w * 0.33f, cy), style = Stroke(width = w * 0.11f))
                        drawCircle(Color.White, radius = w * 0.22f, center = Offset(w * 0.67f, cy), style = Stroke(width = w * 0.11f))
                    }
                    "BOB" -> {
                        // Bank of Baroda rising Baroda Sun B-arcs
                        drawArc(Color.White, startAngle = 190f, sweepAngle = 160f, useCenter = false, topLeft = Offset(w * 0.12f, h * 0.20f), size = Size(w * 0.76f, h * 0.64f), style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                        drawArc(Color.White, startAngle = 195f, sweepAngle = 150f, useCenter = false, topLeft = Offset(w * 0.26f, h * 0.36f), size = Size(w * 0.48f, h * 0.44f), style = Stroke(width = w * 0.10f, cap = StrokeCap.Round))
                        drawLine(secondary, Offset(w * 0.14f, h * 0.78f), Offset(w * 0.86f, h * 0.78f), strokeWidth = h * 0.10f, cap = StrokeCap.Round)
                    }
                    "PNB" -> {
                        // Punjab National Bank golden stylized petal emblem
                        drawArc(secondary, 200f, 140f, false, Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f), style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                        drawCircle(Color.White, radius = w * 0.15f, center = Offset(cx, cy))
                        drawArc(secondary, 20f, 140f, false, Offset(w * 0.14f, h * 0.14f), Size(w * 0.72f, h * 0.72f), style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                    }
                    "CANARA" -> {
                        // Canara Bank interlocking cyan & yellow wing triangles
                        val t1 = Path().apply {
                            moveTo(cx, h * 0.10f)
                            lineTo(w * 0.86f, h * 0.82f)
                            lineTo(w * 0.14f, h * 0.82f)
                            close()
                        }
                        val t2 = Path().apply {
                            moveTo(cx, h * 0.34f)
                            lineTo(w * 0.70f, h * 0.82f)
                            lineTo(w * 0.30f, h * 0.82f)
                            close()
                        }
                        drawPath(t1, secondary)
                        drawPath(t2, Color.White)
                    }
                    "UNION" -> {
                        // Union Bank interlocking U-rings
                        drawArc(Color.White, 0f, 180f, false, Offset(w * 0.14f, h * 0.20f), Size(w * 0.48f, h * 0.62f), style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                        drawArc(secondary, 180f, 180f, false, Offset(w * 0.38f, h * 0.20f), Size(w * 0.48f, h * 0.62f), style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                    }
                    "IDFC" -> {
                        // IDFC FIRST layered bars
                        drawRoundRect(Color.White, Offset(w * 0.16f, h * 0.20f), Size(w * 0.68f, h * 0.15f), CornerRadius(4f, 4f))
                        drawRoundRect(secondary, Offset(w * 0.16f, h * 0.44f), Size(w * 0.52f, h * 0.15f), CornerRadius(4f, 4f))
                        drawRoundRect(Color.White, Offset(w * 0.16f, h * 0.68f), Size(w * 0.36f, h * 0.15f), CornerRadius(4f, 4f))
                    }
                    "INDUSIND" -> {
                        // IndusInd heritage twin arches
                        drawCircle(secondary, radius = w * 0.36f, center = Offset(cx, cy), style = Stroke(width = w * 0.10f))
                        drawLine(Color.White, Offset(w * 0.26f, h * 0.66f), Offset(w * 0.74f, h * 0.66f), strokeWidth = h * 0.10f, cap = StrokeCap.Round)
                        drawCircle(Color.White, radius = w * 0.13f, center = Offset(cx, h * 0.42f))
                    }
                    "YES" -> {
                        // YES Bank crisp forward checkmark tick
                        val tick = Path().apply {
                            moveTo(w * 0.16f, h * 0.54f)
                            lineTo(w * 0.42f, h * 0.78f)
                            lineTo(w * 0.86f, h * 0.24f)
                        }
                        drawPath(tick, Color.White, style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawCircle(secondary, radius = w * 0.10f, center = Offset(w * 0.82f, h * 0.74f))
                    }
                    "FEDERAL" -> {
                        // Federal Bank bold golden stripe shield
                        drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.16f), Size(w * 0.72f, h * 0.68f), CornerRadius(8f, 8f), style = Stroke(width = w * 0.10f))
                        drawRect(secondary, Offset(w * 0.24f, h * 0.34f), Size(w * 0.52f, h * 0.14f))
                        drawRect(Color.White, Offset(w * 0.24f, h * 0.56f), Size(w * 0.34f, h * 0.12f))
                    }
                    "UNITY_SFB" -> {
                        // Unity Small Finance Bank interlocking U-arc + radiant dot
                        drawArc(Color.White, 0f, 180f, false, Offset(w * 0.16f, h * 0.18f), Size(w * 0.68f, h * 0.64f), style = Stroke(width = w * 0.14f, cap = StrokeCap.Round))
                        drawLine(Color.White, Offset(w * 0.16f, h * 0.24f), Offset(w * 0.16f, h * 0.50f), strokeWidth = w * 0.14f, cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.84f, h * 0.24f), Offset(w * 0.84f, h * 0.50f), strokeWidth = w * 0.14f, cap = StrokeCap.Round)
                        drawCircle(secondary, radius = w * 0.13f, center = Offset(cx, h * 0.34f))
                    }
                    "SLICE_SFB" -> {
                        // slice Small Finance Bank sleek geometric diagonal slice wedge
                        val wedge = Path().apply {
                            moveTo(w * 0.14f, h * 0.72f)
                            lineTo(w * 0.84f, h * 0.22f)
                            lineTo(w * 0.84f, h * 0.52f)
                            lineTo(w * 0.34f, h * 0.86f)
                            close()
                        }
                        drawPath(wedge, Color.White)
                        drawCircle(secondary, radius = w * 0.13f, center = Offset(w * 0.28f, h * 0.28f))
                    }
                    "SURYODAY" -> {
                        // Suryoday SFB rising sun over horizon
                        drawCircle(Color(0xFFFFD166), radius = w * 0.28f, center = Offset(cx, h * 0.62f))
                        drawRect(primary, Offset(0f, h * 0.68f), Size(w, h * 0.32f))
                        drawLine(Color.White, Offset(w * 0.12f, h * 0.72f), Offset(w * 0.88f, h * 0.72f), strokeWidth = h * 0.09f)
                    }
                    "SARVODAYA" -> {
                        // Sarvodaya Bank rising golden lotus crest over twin wave
                        val petal = Path().apply {
                            moveTo(cx, h * 0.12f)
                            lineTo(w * 0.74f, h * 0.58f)
                            lineTo(cx, h * 0.48f)
                            lineTo(w * 0.26f, h * 0.58f)
                            close()
                        }
                        drawPath(petal, secondary)
                        drawArc(Color.White, 15f, 150f, false, Offset(w * 0.14f, h * 0.34f), Size(w * 0.72f, h * 0.48f), style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                    }
                    "AU_SFB" -> {
                        // AU Small Finance Bank royal diamond crest
                        val d = Path().apply {
                            moveTo(cx, h * 0.10f)
                            lineTo(w * 0.86f, cy)
                            lineTo(cx, h * 0.90f)
                            lineTo(w * 0.14f, cy)
                            close()
                        }
                        drawPath(d, Color.White, style = Stroke(width = w * 0.11f, join = StrokeJoin.Round))
                        drawCircle(secondary, radius = w * 0.16f, center = Offset(cx, cy))
                    }
                    "EQUITAS_SFB" -> {
                        // Equitas SFB balanced twin arc + crossbar
                        drawArc(Color.White, 180f, 180f, false, Offset(w * 0.16f, h * 0.16f), Size(w * 0.68f, h * 0.44f), style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                        drawLine(secondary, Offset(w * 0.18f, cy), Offset(w * 0.82f, cy), strokeWidth = h * 0.12f, cap = StrokeCap.Round)
                        drawArc(Color.White, 0f, 180f, false, Offset(w * 0.16f, h * 0.40f), Size(w * 0.68f, h * 0.44f), style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                    }
                    "JANA_SFB" -> {
                        // Jana SFB golden compass star
                        val star = Path().apply {
                            moveTo(cx, h * 0.10f)
                            lineTo(w * 0.62f, h * 0.38f)
                            lineTo(w * 0.90f, cy)
                            lineTo(w * 0.62f, h * 0.62f)
                            lineTo(cx, h * 0.90f)
                            lineTo(w * 0.38f, h * 0.62f)
                            lineTo(w * 0.10f, cy)
                            lineTo(w * 0.38f, h * 0.38f)
                            close()
                        }
                        drawPath(star, secondary)
                        drawCircle(Color.White, radius = w * 0.12f, center = Offset(cx, cy))
                    }
                    "UJJIVAN_SFB" -> {
                        // Ujjivan SFB rising bright U-crest
                        drawArc(Color.White, 0f, 180f, false, Offset(w * 0.18f, h * 0.22f), Size(w * 0.64f, h * 0.60f), style = Stroke(width = w * 0.13f, cap = StrokeCap.Round))
                        drawArc(secondary, 200f, 140f, false, Offset(w * 0.22f, h * 0.14f), Size(w * 0.56f, h * 0.38f), style = Stroke(width = w * 0.10f, cap = StrokeCap.Round))
                    }
                    "IPPB" -> {
                        // India Post Payments Bank iconic red & gold postal envelope wing
                        val env = Path().apply {
                            moveTo(w * 0.12f, h * 0.28f)
                            lineTo(w * 0.88f, h * 0.28f)
                            lineTo(w * 0.88f, h * 0.74f)
                            lineTo(w * 0.12f, h * 0.74f)
                            close()
                        }
                        drawPath(env, Color.White, style = Stroke(width = w * 0.09f, join = StrokeJoin.Round))
                        val flap = Path().apply {
                            moveTo(w * 0.14f, h * 0.30f)
                            lineTo(cx, h * 0.56f)
                            lineTo(w * 0.86f, h * 0.30f)
                        }
                        drawPath(flap, secondary, style = Stroke(width = w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    "AIRTEL_PB" -> {
                        // Airtel Payments Bank dynamic red sweeping wave
                        val wave = Path().apply {
                            moveTo(w * 0.18f, h * 0.72f)
                            cubicTo(w * 0.18f, h * 0.18f, w * 0.82f, h * 0.18f, w * 0.82f, h * 0.52f)
                            cubicTo(w * 0.82f, h * 0.78f, w * 0.42f, h * 0.84f, w * 0.42f, h * 0.58f)
                        }
                        drawPath(wave, Color.White, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round))
                    }
                    "JIO_PB" -> {
                        // Jio Payments Bank bold geometric ring + dot
                        drawCircle(Color.White, radius = w * 0.34f, center = Offset(cx, cy), style = Stroke(width = w * 0.13f))
                        drawCircle(secondary, radius = w * 0.12f, center = Offset(cx, cy))
                    }
                    // --- BESPOKE DIGITAL APP WALLET LOGOS ---
                    "GPAY" -> {
                        // Google Pay 4-color iconic G-ring (Blue, Red, Yellow, Green)
                        val stroke = Stroke(width = w * 0.16f, cap = StrokeCap.Butt)
                        val rectSize = Size(w * 0.72f, h * 0.72f)
                        val tl = Offset(w * 0.14f, h * 0.14f)
                        drawArc(Color(0xFFEA4335), startAngle = 225f, sweepAngle = 90f, useCenter = false, topLeft = tl, size = rectSize, style = stroke)
                        drawArc(Color(0xFFFBBC05), startAngle = 135f, sweepAngle = 90f, useCenter = false, topLeft = tl, size = rectSize, style = stroke)
                        drawArc(Color(0xFF34A853), startAngle = 45f, sweepAngle = 90f, useCenter = false, topLeft = tl, size = rectSize, style = stroke)
                        drawArc(Color(0xFF4285F4), startAngle = -20f, sweepAngle = 65f, useCenter = false, topLeft = tl, size = rectSize, style = stroke)
                        drawLine(Color(0xFF4285F4), Offset(cx, cy), Offset(w * 0.86f, cy), strokeWidth = w * 0.16f, cap = StrokeCap.Round)
                    }
                    "PHONEPE" -> {
                        // PhonePe crisp purple circle with bold stylized 'पे' / P glyph
                        drawCircle(Color.White.copy(alpha = 0.16f), radius = w * 0.45f, center = Offset(cx, cy))
                        drawLine(Color.White, Offset(w * 0.22f, h * 0.24f), Offset(w * 0.78f, h * 0.24f), strokeWidth = h * 0.11f, cap = StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.62f, h * 0.24f), Offset(w * 0.62f, h * 0.80f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
                        drawArc(Color.White, startAngle = 90f, sweepAngle = 180f, useCenter = false, topLeft = Offset(w * 0.26f, h * 0.28f), size = Size(w * 0.42f, h * 0.34f), style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                    }
                    "PAYTM" -> {
                        // Paytm signature dual-tone navy + bright cyan wallet card bars
                        drawRoundRect(Color.White, Offset(w * 0.10f, h * 0.22f), Size(w * 0.46f, h * 0.56f), CornerRadius(w * 0.10f, w * 0.10f))
                        drawRoundRect(secondary, Offset(w * 0.48f, h * 0.22f), Size(w * 0.42f, h * 0.56f), CornerRadius(w * 0.10f, w * 0.10f))
                        drawCircle(primary, radius = w * 0.09f, center = Offset(w * 0.30f, cy))
                        drawCircle(Color.White, radius = w * 0.08f, center = Offset(w * 0.69f, cy))
                    }
                    "AMAZON_PAY" -> {
                        // Amazon Pay dark slate emblem with signature warm orange smile arrow
                        drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(w * 0.14f, h * 0.18f), Size(w * 0.72f, h * 0.42f), CornerRadius(8f, 8f))
                        drawLine(Color.White, Offset(w * 0.24f, h * 0.38f), Offset(w * 0.76f, h * 0.38f), strokeWidth = h * 0.10f, cap = StrokeCap.Round)
                        // Signature smile arc
                        drawArc(secondary, startAngle = 20f, sweepAngle = 140f, useCenter = false, topLeft = Offset(w * 0.14f, h * 0.38f), size = Size(w * 0.72f, h * 0.44f), style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                        // Arrow tip
                        val tip = Path().apply {
                            moveTo(w * 0.74f, h * 0.66f)
                            lineTo(w * 0.88f, h * 0.68f)
                            lineTo(w * 0.80f, h * 0.82f)
                        }
                        drawPath(tip, secondary, style = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    "UPI_LITE" -> {
                        // BHIM / UPI Lite twin tricolor forward chevron arrows (Saffron + Green)
                        val c1 = Path().apply {
                            moveTo(w * 0.24f, h * 0.18f)
                            lineTo(w * 0.56f, cy)
                            lineTo(w * 0.24f, h * 0.82f)
                        }
                        val c2 = Path().apply {
                            moveTo(w * 0.50f, h * 0.18f)
                            lineTo(w * 0.82f, cy)
                            lineTo(w * 0.50f, h * 0.82f)
                        }
                        drawPath(c1, Color(0xFFFF9933), style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(c2, Color(0xFF4ADE80), style = Stroke(width = w * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    "CRED" -> {
                        // CRED minimalist crisp geometric white shield
                        val shield = Path().apply {
                            moveTo(w * 0.18f, h * 0.14f)
                            lineTo(w * 0.82f, h * 0.14f)
                            lineTo(w * 0.82f, h * 0.56f)
                            lineTo(cx, h * 0.88f)
                            lineTo(w * 0.18f, h * 0.56f)
                            close()
                        }
                        drawPath(shield, Color.White, style = Stroke(width = w * 0.10f, join = StrokeJoin.Round))
                        val inner = Path().apply {
                            moveTo(w * 0.34f, h * 0.30f)
                            lineTo(w * 0.66f, h * 0.30f)
                            lineTo(w * 0.66f, h * 0.52f)
                            lineTo(cx, h * 0.70f)
                            lineTo(w * 0.34f, h * 0.52f)
                            close()
                        }
                        drawPath(inner, secondary, style = Stroke(width = w * 0.08f, join = StrokeJoin.Round))
                    }
                    "MOBIKWIK" -> {
                        // MobiKwik stylized sharp M-wave
                        val mPath = Path().apply {
                            moveTo(w * 0.14f, h * 0.76f)
                            lineTo(w * 0.28f, h * 0.24f)
                            lineTo(cx, h * 0.58f)
                            lineTo(w * 0.72f, h * 0.24f)
                            lineTo(w * 0.86f, h * 0.76f)
                        }
                        drawPath(mPath, Color.White, style = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    "FASTAG" -> {
                        // NETC FASTag highway + contactless RFID waves
                        drawArc(Color.White, -50f, 100f, false, Offset(w * 0.10f, h * 0.22f), Size(w * 0.50f, h * 0.56f), style = Stroke(width = w * 0.10f, cap = StrokeCap.Round))
                        drawArc(secondary, -50f, 100f, false, Offset(w * 0.34f, h * 0.14f), Size(w * 0.56f, h * 0.72f), style = Stroke(width = w * 0.10f, cap = StrokeCap.Round))
                        drawCircle(Color.White, radius = w * 0.10f, center = Offset(w * 0.26f, cy))
                    }
                    "APP_WALLET" -> {
                        // Generic digital App Wallet icon with card clasp
                        drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.24f), Size(w * 0.72f, h * 0.54f), CornerRadius(w * 0.14f, w * 0.14f))
                        drawRoundRect(secondary, Offset(w * 0.54f, h * 0.40f), Size(w * 0.34f, h * 0.22f), CornerRadius(w * 0.10f, w * 0.10f))
                        drawCircle(primary, radius = w * 0.055f, center = Offset(w * 0.68f, h * 0.51f))
                    }
                    "CASH" -> {
                        // Crisp emerald banknote stack
                        drawRoundRect(Color.White, Offset(w * 0.12f, h * 0.26f), Size(w * 0.76f, h * 0.48f), CornerRadius(8f, 8f), style = Stroke(width = w * 0.10f))
                        drawCircle(secondary, radius = w * 0.15f, center = Offset(cx, cy))
                    }
                    else -> {
                        // Classic vault pillars emblem
                        drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.22f), Size(w * 0.72f, h * 0.12f), CornerRadius(3f, 3f))
                        drawRect(Color.White, Offset(w * 0.22f, h * 0.38f), Size(w * 0.12f, h * 0.34f))
                        drawRect(secondary, Offset(w * 0.44f, h * 0.38f), Size(w * 0.12f, h * 0.34f))
                        drawRect(Color.White, Offset(w * 0.66f, h * 0.38f), Size(w * 0.12f, h * 0.34f))
                        drawRoundRect(Color.White, Offset(w * 0.12f, h * 0.76f), Size(w * 0.76f, h * 0.12f), CornerRadius(3f, 3f))
                    }
                }
            }
        }
    }
