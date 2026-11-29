package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.DrawableRes
import com.example.R
import java.io.File
import java.io.FileOutputStream
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Formatters {
    private val indianLocale = Locale("en", "IN")
    private val currencyFormat = DecimalFormat("##,##,##0.00", DecimalFormatSymbols(indianLocale))
    private val wholeCurrencyFormat = DecimalFormat("##,##,##0", DecimalFormatSymbols(indianLocale))
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
        isLenient = false
    }
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.ENGLISH)

    fun inr(amount: Double, showDecimals: Boolean = true): String {
        val sign = if (amount < -0.004) "-" else ""
        val absVal = abs(amount)
        val formatted = if (!showDecimals && absVal % 1.0 < 0.005) {
            wholeCurrencyFormat.format(absVal.roundToLong())
        } else {
            currencyFormat.format(absVal)
        }
        return "${sign}₹$formatted"
    }

    fun qty(value: Double): String {
        return if (abs(value - value.roundToLong()) < 0.001) {
            value.roundToLong().toString()
        } else {
            String.format(Locale.ENGLISH, "%.2f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun dateDDMMYYYY(millis: Long): String {
        if (millis <= 0L) return "—"
        return dateFormat.format(Date(millis))
    }

    fun dateTimeDDMMYYYY(millis: Long): String {
        if (millis <= 0L) return "—"
        return dateTimeFormat.format(Date(millis))
    }

    fun parseDDMMYYYY(text: String): Long? {
        return try {
            dateFormat.parse(text.trim())?.time
        } catch (_: Exception) {
            null
        }
    }

    fun startOfTodayMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun startOfWeekMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun startOfMonthMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun startOfYearMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @DrawableRes
    fun categoryDrawableRes(category: String): Int {
        return when (category) {
            "Rice and Grains", "Pulses and Dal", "Flour and Atta", "Spices and Masala" ->
                R.drawable.img_cat_staples_1795961887623
            "Cooking Oil", "Sugar and Salt", "Tea and Coffee", "Dairy Products" ->
                R.drawable.img_cat_oils_1795961887898
            else ->
                R.drawable.img_cat_fmcg_1795961888743
        }
    }

    fun copyPickedImageToInternal(
        context: Context,
        uri: Uri,
        subdir: String,
        filePrefix: String
    ): String? {
        return try {
            val dir = File(context.filesDir, subdir).apply { mkdirs() }
            val outFile = File(dir, "${filePrefix}_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val decoded = BitmapFactory.decodeStream(input) ?: return null
                val maxDim = 900
                val scale = minOf(
                    1f,
                    maxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1)
                )
                val target = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                } else decoded
                FileOutputStream(outFile).use { fos ->
                    target.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                }
                if (target != decoded) target.recycle()
                decoded.recycle()
            }
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }
}
