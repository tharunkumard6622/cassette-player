package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight Android Canvas renderer producing crisp bitmaps for the 4x2
 * TapeDeck mini cassette player widget — draws a recessed deck door holding
 * a complete labeled cassette shell, proportional dual tape spools, rotating
 * sprocket hubs, corner screws, capstan notch, and acrylic door reflection.
 */
internal object CassetteWidgetRenderer {

    private const val PLAYER_WIDTH = 440
    private const val PLAYER_HEIGHT = 276
    private const val PROGRESS_WIDTH = 600
    private const val PROGRESS_HEIGHT = 18

    fun renderMiniCassettePlayerBitmap(
        title: String,
        artist: String,
        accentArgb: Int,
        progress: Float,
        leftAngleDeg: Float,
        rightAngleDeg: Float
    ): Bitmap {
        val clamped = progress.coerceIn(0f, 1f)
        val shellColor = accentArgb or 0xFF000000.toInt()
        val isLightShell = isLightColor(shellColor)

        val bitmap = Bitmap.createBitmap(PLAYER_WIDTH, PLAYER_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = PLAYER_WIDTH.toFloat()
        val h = PLAYER_HEIGHT.toFloat()

        // 1. Recessed cassette door well (dark metal bay behind the tape)
        val bayRect = RectF(2f, 2f, w - 2f, h - 2f)
        val bayCorner = 24f
        val bayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h,
                Color.parseColor("#07080B"),
                Color.parseColor("#14171D"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(bayRect, bayCorner, bayCorner, bayPaint)

        // Subtle bay rim highlight
        val bayStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        canvas.drawRoundRect(bayRect, bayCorner, bayCorner, bayStroke)

        // 2. Molded plastic cassette shell sitting snugly inside the bay
        val padX = 16f
        val padY = 14f
        val shellRect = RectF(padX, padY, w - padX, h - padY)
        val shellCorner = 20f
        val shellTop = blendColors(shellColor, Color.WHITE, if (isLightShell) 0.22f else 0.14f)
        val shellBottom = blendColors(shellColor, Color.BLACK, if (isLightShell) 0.14f else 0.26f)

        // Subtle shell drop shadow inside the bay
        val shellShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(140, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(shellRect.left + 2f, shellRect.top + 5f, shellRect.right - 2f, shellRect.bottom + 4f),
            shellCorner,
            shellCorner,
            shellShadow
        )

        val shellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, shellRect.top, 0f, shellRect.bottom,
                shellTop,
                shellBottom,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(shellRect, shellCorner, shellCorner, shellPaint)

        // Shell molded rim highlight
        val shellRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightShell) Color.argb(70, 0, 0, 0) else Color.argb(78, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(shellRect, shellCorner, shellCorner, shellRim)

        // 4 tiny corner Phillips screws on cassette shell
        val screwInsetX = 20f
        val screwInsetY = 20f
        drawScrew(canvas, shellRect.left + screwInsetX, shellRect.top + screwInsetY, isLightShell)
        drawScrew(canvas, shellRect.right - screwInsetX, shellRect.top + screwInsetY, isLightShell)
        drawScrew(canvas, shellRect.left + screwInsetX, shellRect.bottom - screwInsetY, isLightShell)
        drawScrew(canvas, shellRect.right - screwInsetX, shellRect.bottom - screwInsetY, isLightShell)

        // 3. Upper cream paper cassette label displaying real track title & artist
        val labelLeft = shellRect.left + 34f
        val labelRight = shellRect.right - 34f
        val labelTop = shellRect.top + 14f
        val labelBottom = shellRect.top + 88f
        val labelRect = RectF(labelLeft, labelTop, labelRight, labelBottom)
        val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, labelTop, 0f, labelBottom,
                Color.parseColor("#FAF6EE"),
                Color.parseColor("#EAE3D4"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(labelRect, 10f, 10f, labelBg)

        // Subtle label border
        val labelBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, 0, 0, 0)
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(labelRect, 10f, 10f, labelBorder)

        // Ruled vintage cassette stripe across bottom of label
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = blendColors(shellColor, Color.BLACK, 0.08f)
        }
        canvas.drawRect(labelLeft + 10f, labelBottom - 11f, labelRight - 10f, labelBottom - 6f, rulePaint)

        // Boxed Side 'A' badge
        val badgeRect = RectF(labelLeft + 14f, labelTop + 14f, labelLeft + 46f, labelTop + 46f)
        val badgeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2A2825")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(badgeRect, 5f, 5f, badgeStroke)
        val sideTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181715")
            textSize = 20f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("A", badgeRect.centerX(), badgeRect.centerY() + 7f, sideTextPaint)

        // Colored vertical bar next to 'A'
        canvas.drawRoundRect(
            RectF(badgeRect.right + 10f, labelTop + 14f, badgeRect.right + 15f, labelBottom - 18f),
            2f, 2f, rulePaint
        )

        // Track title & artist printed on the paper label
        val textLeft = badgeRect.right + 24f
        val maxTextW = (labelRight - 16f - textLeft).coerceAtLeast(80f)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#181614")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#57524B")
            textSize = 16f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val ellipsizedTitle = TextUtils.ellipsize(title, titlePaint, maxTextW, TextUtils.TruncateAt.END).toString()
        val ellipsizedArtist = TextUtils.ellipsize(artist, artistPaint, maxTextW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipsizedTitle, textLeft, labelTop + 34f, titlePaint)
        canvas.drawText(ellipsizedArtist, textLeft, labelTop + 56f, artistPaint)

        // 4. Recessed dark acrylic tape window in the center of the shell
        val winRect = RectF(shellRect.left + 34f, labelBottom + 12f, shellRect.right - 34f, shellRect.bottom - 38f)
        val winCorner = 14f
        val winClip = Path().apply {
            addRoundRect(winRect, winCorner, winCorner, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(winClip)

        val winBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, winRect.top, 0f, winRect.bottom,
                Color.parseColor("#0A0C10"),
                Color.parseColor("#161A22"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(winRect, winBg)

        val winCenterY = winRect.centerY()
        val leftX = winRect.left + winRect.width() * 0.24f
        val rightX = winRect.left + winRect.width() * 0.76f
        val winH = winRect.height()
        val minTapeR = winH * 0.28f
        val maxTapeR = winH * 0.56f
        val leftR = minTapeR + (maxTapeR - minTapeR) * (1f - clamped)
        val rightR = minTapeR + (maxTapeR - minTapeR) * clamped
        val hubR = winH * 0.24f

        // Magnetic oxide tape ribbon connecting spools
        val ribbonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#4E3A30")
            strokeWidth = 3.5f
            style = Paint.Style.STROKE
        }
        canvas.drawLine(leftX, winCenterY + leftR * 0.78f, rightX, winCenterY + rightR * 0.78f, ribbonPaint)

        // Proportional wound oxide spools + differential rotating hubs
        drawSpoolAndHub(canvas, leftX, winCenterY, leftR, hubR, leftAngleDeg, shellColor)
        drawSpoolAndHub(canvas, rightX, winCenterY, rightR, hubR, rightAngleDeg, shellColor)

        canvas.restore()

        val winBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightShell) Color.argb(72, 0, 0, 0) else Color.argb(62, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
        }
        canvas.drawRoundRect(winRect, winCorner, winCorner, winBorder)

        // 5. Classic bottom trapezoidal capstan bridge + guide holes
        val bridgeTop = shellRect.bottom - 28f
        val bridgeBottom = shellRect.bottom
        val shellLeft = shellRect.left
        val shellW = shellRect.width()
        val bridgePath = Path().apply {
            moveTo(shellLeft + shellW * 0.21f, bridgeBottom)
            lineTo(shellLeft + shellW * 0.25f, bridgeTop)
            lineTo(shellLeft + shellW * 0.75f, bridgeTop)
            lineTo(shellLeft + shellW * 0.79f, bridgeBottom)
            close()
        }
        val bridgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (isLightShell) 55 else 82, 0, 0, 0)
        }
        canvas.drawPath(bridgePath, bridgePaint)

        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111318")
        }
        canvas.drawCircle(shellLeft + shellW * 0.31f, bridgeTop + 14f, 6.2f, holePaint)
        canvas.drawCircle(shellLeft + shellW * 0.69f, bridgeTop + 14f, 6.2f, holePaint)
        canvas.drawCircle(shellLeft + shellW * 0.41f, bridgeTop + 15f, 4.2f, holePaint)
        canvas.drawCircle(shellLeft + shellW * 0.59f, bridgeTop + 15f, 4.2f, holePaint)

        // 6. Subtle diagonal acrylic glass door reflection spanning the whole bay
        val doorClip = Path().apply {
            addRoundRect(bayRect, bayCorner, bayCorner, Path.Direction.CW)
        }
        canvas.save()
        canvas.clipPath(doorClip)
        val sheen1 = Path().apply {
            moveTo(w * 0.08f, 0f)
            lineTo(w * 0.28f, 0f)
            lineTo(w * 0.13f, h)
            lineTo(-w * 0.02f, h)
            close()
        }
        val sheen2 = Path().apply {
            moveTo(w * 0.74f, 0f)
            lineTo(w * 0.81f, 0f)
            lineTo(w * 0.65f, h)
            lineTo(w * 0.58f, h)
            close()
        }
        val sheenPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(22, 255, 255, 255)
        }
        val sheenPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(12, 255, 255, 255)
        }
        canvas.drawPath(sheen1, sheenPaint1)
        canvas.drawPath(sheen2, sheenPaint2)
        canvas.restore()

        return bitmap
    }

    private fun drawScrew(canvas: Canvas, cx: Float, cy: Float, isLightShell: Boolean) {
        val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightShell) Color.argb(72, 0, 0, 0) else Color.argb(95, 0, 0, 0)
        }
        canvas.drawCircle(cx, cy, 7.5f, rim)
        val head = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isLightShell) Color.parseColor("#9A958A") else Color.parseColor("#6E7480")
        }
        canvas.drawCircle(cx, cy, 5.8f, head)
        val slot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#22252B")
            strokeWidth = 1.6f
        }
        canvas.drawLine(cx - 3.6f, cy, cx + 3.6f, cy, slot)
        canvas.drawLine(cx, cy - 3.6f, cx, cy + 3.6f, slot)
    }

    private fun drawSpoolAndHub(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        tapeRadius: Float,
        hubRadius: Float,
        angleDeg: Float,
        accentArgb: Int
    ) {
        val oxidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#241C17")
        }
        canvas.drawCircle(cx, cy, tapeRadius, oxidePaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#44342B")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawCircle(cx, cy, tapeRadius * 0.90f, ringPaint)
        canvas.drawCircle(cx, cy, tapeRadius * 0.76f, ringPaint)

        val hubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EDE9E0")
        }
        canvas.drawCircle(cx, cy, hubRadius, hubPaint)

        val borePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111419")
        }
        canvas.drawCircle(cx, cy, hubRadius * 0.56f, borePaint)

        val accentRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentArgb
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        canvas.drawCircle(cx, cy, hubRadius * 0.77f, accentRing)

        val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5F2EA")
            strokeWidth = 3.8f
            strokeCap = Paint.Cap.ROUND
        }
        val innerR = hubRadius * 0.34f
        val outerR = hubRadius * 0.60f
        for (i in 0 until 6) {
            val rad = Math.toRadians((angleDeg + i * 60f).toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            canvas.drawLine(
                cx + cosA * innerR,
                cy + sinA * innerR,
                cx + cosA * outerR,
                cy + sinA * outerR,
                toothPaint
            )
        }
    }

    fun renderProgressBarBitmap(
        accentArgb: Int,
        progress: Float
    ): Bitmap {
        val clamped = progress.coerceIn(0f, 1f)
        val bitmap = Bitmap.createBitmap(PROGRESS_WIDTH, PROGRESS_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = PROGRESS_WIDTH.toFloat()
        val h = PROGRESS_HEIGHT.toFloat()
        val trackHeight = 6f
        val top = (h - trackHeight) * 0.5f
        val bottom = top + trackHeight
        val radius = trackHeight * 0.5f
        val pad = h * 0.5f
        val usableW = w - pad * 2f

        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B303B")
        }
        canvas.drawRoundRect(RectF(pad, top, w - pad, bottom), radius, radius, trackPaint)

        val fillX = pad + usableW * clamped
        val accentSolid = accentArgb or 0xFF000000.toInt()
        if (clamped > 0.002f) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentSolid
            }
            canvas.drawRoundRect(RectF(pad, top, fillX.coerceAtLeast(pad + radius), bottom), radius, radius, fillPaint)
        }

        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(100, Color.red(accentSolid), Color.green(accentSolid), Color.blue(accentSolid))
        }
        canvas.drawCircle(fillX, h * 0.5f, h * 0.44f, glowPaint)

        val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5F7FA")
        }
        canvas.drawCircle(fillX, h * 0.5f, h * 0.25f, pipPaint)
        return bitmap
    }

    private fun isLightColor(argb: Int): Boolean {
        val r = Color.red(argb) / 255.0
        val g = Color.green(argb) / 255.0
        val b = Color.blue(argb) / 255.0
        return (0.2126 * r + 0.7152 * g + 0.0722 * b) > 0.58
    }

    private fun blendColors(c1: Int, c2: Int, ratio: Float): Int {
        val inv = 1f - ratio
        return Color.rgb(
            (Color.red(c1) * inv + Color.red(c2) * ratio).toInt().coerceIn(0, 255),
            (Color.green(c1) * inv + Color.green(c2) * ratio).toInt().coerceIn(0, 255),
            (Color.blue(c1) * inv + Color.blue(c2) * ratio).toInt().coerceIn(0, 255)
        )
    }
}
