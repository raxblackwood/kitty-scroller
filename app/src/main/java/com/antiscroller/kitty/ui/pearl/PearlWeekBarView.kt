package com.antiscroller.kitty.ui.pearl

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.antiscroller.kitty.R
import com.antiscroller.kitty.data.ScrollDataManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class PearlBarSlot(
    val label: String,
    val count: Int,
    val limit: Int,
    val isToday: Boolean,
    val historyItem: ScrollDataManager.DailyHistoryItem?
)

object PearlChartHelper {
    private val WEEK_LABELS = listOf("M", "T", "W", "T", "F", "S", "S")

    /**
     * Maps the current Monday..Sunday week onto 7 bar slots using [history] keyed by yyyy-MM-dd.
     * Future days in the current week stay at 0; today's slot is marked [PearlBarSlot.isToday].
     */
    fun buildWeekSlots(
        history: List<ScrollDataManager.DailyHistoryItem>,
        defaultLimit: Int,
        today: Calendar = Calendar.getInstance()
    ): List<PearlBarSlot> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val byDate = history.associateBy { it.dateString }
        val todayStr = fmt.format(today.time)

        val dayOfWeek = today.get(Calendar.DAY_OF_WEEK)
        val offsetFromMonday = when (dayOfWeek) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            else -> 6
        }

        val monday = (today.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -offsetFromMonday)
        }

        return (0 until 7).map { i ->
            val cal = (monday.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, i) }
            val dateStr = fmt.format(cal.time)
            val item = byDate[dateStr]
            PearlBarSlot(
                label = WEEK_LABELS[i],
                count = item?.count ?: 0,
                limit = item?.limit ?: defaultLimit,
                isToday = dateStr == todayStr,
                historyItem = item
            )
        }
    }

    /** Maps up to 30 recent days (oldest -> newest) for Month mode in History. */
    fun buildMonthSlots(history: List<ScrollDataManager.DailyHistoryItem>): List<PearlBarSlot> {
        return history.reversed().mapIndexed { idx, item ->
            val label = when {
                item.isToday -> "T"
                idx % 7 == 0 -> item.dateString.takeLast(2).trimStart('0').ifEmpty { "1" }
                else -> ""
            }
            PearlBarSlot(
                label = label,
                count = item.count,
                limit = item.limit,
                isToday = item.isToday,
                historyItem = item
            )
        }
    }
}

/**
 * Vertical bar chart matching Pearl's Home "This week" and History "Week / Month" views.
 */
class PearlWeekBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var slots: List<PearlBarSlot> = emptyList()
    private var selectedIndex: Int = -1
    var softClayMode: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var interactiveSelection: Boolean = false
    var onBarSelectedListener: ((PearlBarSlot) -> Unit)? = null

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private val nunitoFont: Typeface? = try {
        ResourcesCompat.getFont(context, R.font.nunito)
    } catch (_: Exception) {
        null
    }
    private val figtreeRegular: Typeface? = try {
        ResourcesCompat.getFont(context, R.font.figtree_regular)
    } catch (_: Exception) {
        null
    }
    private val figtreeSemibold: Typeface? = try {
        ResourcesCompat.getFont(context, R.font.figtree_semibold)
    } catch (_: Exception) {
        null
    }

    fun setSlots(newSlots: List<PearlBarSlot>, selectToday: Boolean = false) {
        slots = newSlots
        selectedIndex = if (selectToday) newSlots.indexOfFirst { it.isToday } else -1
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactiveSelection || slots.isEmpty()) return super.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val colW = width.toFloat() / slots.size.coerceAtLeast(1)
            val idx = (event.x / colW).toInt().coerceIn(0, slots.size - 1)
            selectedIndex = idx
            invalidate()
            onBarSelectedListener?.invoke(slots[idx])
            return true
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (slots.isEmpty()) return

        val d = resources.displayMetrics.density
        val n = slots.size
        val w = width.toFloat()
        val h = height.toFloat()

        val labelAreaH = 20f * d
        val topPad = 4f * d
        val maxBarH = (h - labelAreaH - topPad).coerceAtLeast(8f * d)
        val baselineY = h - labelAreaH

        val gap = if (n > 10) 3f * d else 7f * d
        val totalGap = gap * (n - 1)
        val barW = ((w - totalGap) / n).coerceAtLeast(4f * d)
        val corner = if (n > 10) 4f * d else 7f * d

        val maxScale = slots.maxOf { maxOf(it.count, it.limit) }.coerceAtLeast(1)

        if (softClayMode) {
            val cyanColor = ContextCompat.getColor(context, R.color.clay_cyan_accent)
            val idleBarColor = 0xFFD5DDE7.toInt()
            val clayInk = ContextCompat.getColor(context, R.color.clay_ink)
            val clayFaint = ContextCompat.getColor(context, R.color.clay_ink_faint)

            labelPaint.textSize = if (n > 10) 9.5f * d else 11f * d

            slots.forEachIndexed { index, slot ->
                val left = index * (barW + gap)
                val right = left + barW
                val fraction = (slot.count.toFloat() / maxScale.toFloat()).coerceIn(0f, 1f)
                val barH = maxOf(4f * d, maxBarH * fraction * 0.90f)
                val top = baselineY - barH

                val isHighlighted = slot.isToday || index == selectedIndex
                barPaint.color = if (slot.isToday) cyanColor else idleBarColor
                canvas.drawRoundRect(left, top, right, baselineY, corner, corner, barPaint)

                if (index == selectedIndex && !slot.isToday) {
                    strokePaint.color = cyanColor
                    strokePaint.strokeWidth = 1.8f * d
                    val half = strokePaint.strokeWidth / 2f
                    canvas.drawRoundRect(left + half, top + half, right - half, baselineY - half, corner, corner, strokePaint)
                }

                if (slot.label.isNotEmpty()) {
                    labelPaint.color = if (isHighlighted) clayInk else clayFaint
                    labelPaint.typeface = if (isHighlighted) {
                        figtreeSemibold ?: Typeface.DEFAULT_BOLD
                    } else {
                        figtreeRegular ?: Typeface.DEFAULT
                    }
                    canvas.drawText(slot.label, (left + right) / 2f, h - 4f * d, labelPaint)
                }
            }
            return
        }

        val idleColor = ContextCompat.getColor(context, R.color.pearl_bar_idle)
        val limeColor = ContextCompat.getColor(context, R.color.pearl_lime_bar)
        val inkColor = ContextCompat.getColor(context, R.color.pearl_ink)
        val faintColor = ContextCompat.getColor(context, R.color.pearl_ink_faint)

        labelPaint.textSize = if (n > 10) 9.5f * d else 11f * d

        slots.forEachIndexed { index, slot ->
            val left = index * (barW + gap)
            val right = left + barW
            val fraction = (slot.count.toFloat() / maxScale.toFloat()).coerceIn(0f, 1f)
            val barH = maxOf(4f * d, maxBarH * fraction * 0.90f)
            val top = baselineY - barH

            val isHighlighted = slot.isToday || index == selectedIndex
            barPaint.color = if (slot.isToday) limeColor else idleColor
            canvas.drawRoundRect(left, top, right, baselineY, corner, corner, barPaint)

            if (isHighlighted) {
                strokePaint.color = inkColor
                strokePaint.strokeWidth = if (index == selectedIndex && !slot.isToday) 2f * d else 1.5f * d
                val half = strokePaint.strokeWidth / 2f
                canvas.drawRoundRect(left + half, top + half, right - half, baselineY - half, corner, corner, strokePaint)
            }

            if (slot.label.isNotEmpty()) {
                labelPaint.color = if (isHighlighted) inkColor else faintColor
                labelPaint.typeface = if (isHighlighted) {
                    Typeface.create(nunitoFont ?: Typeface.DEFAULT, Typeface.BOLD)
                } else {
                    nunitoFont ?: Typeface.DEFAULT
                }
                canvas.drawText(slot.label, (left + right) / 2f, h - 4f * d, labelPaint)
            }
        }
    }
}
