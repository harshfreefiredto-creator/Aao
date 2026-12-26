package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.OverlayRuntimeState
import kotlin.math.abs

@SuppressLint("ViewConstructor")
class FloatingWindowView(
    context: Context,
    private val onToggleDate: (Boolean) -> Unit,
    private val onToggleYear: (Boolean) -> Unit,
    private val onClose: () -> Unit,
    private val onDrag: (dx: Float, dy: Float) -> Unit,
    private val onMinimizeChanged: (Boolean) -> Unit
) : FrameLayout(context) {

    private val expandedCard: LinearLayout
    private val minimizedPill: LinearLayout
    private val dateStatusView: TextView
    private val yearStatusView: TextView
    private val dateButton: TextView
    private val yearButton: TextView
    private val dateProgress: ProgressBar
    private val yearProgress: ProgressBar
    private val feedbackView: TextView
    private val pillStatusDot: View

    private var currentState = OverlayRuntimeState()
    private var isMinimized = false

    init {
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val bgCard = ContextCompat.getColor(context, R.color.surface_card)
        val bgElevated = ContextCompat.getColor(context, R.color.surface_elevated)
        val stroke = ContextCompat.getColor(context, R.color.surface_stroke)
        val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)
        val textPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.text_secondary)

        // Expanded Floating Panel
        expandedCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            minimumWidth = dp(248)
            background = GradientDrawable().apply {
                setColor(bgCard)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), stroke)
            }
            elevation = dp(12).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(12))
        }

        // Header Row (Draggable)
        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(2), dp(0), dp(8))
        }
        val titleDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentBlue)
            }
        }
        val headerTitle = TextView(context).apply {
            text = context.getString(R.string.floating_header)
            setTextColor(textPrimary)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.1f
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val minimizeBtn = TextView(context).apply {
            text = "—"
            setTextColor(textSecondary)
            textSize = 15f
            gravity = Gravity.CENTER
            contentDescription = "Minimize floating window"
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                marginEnd = dp(2)
            }
            background = GradientDrawable().apply {
                setColor(bgElevated)
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { setMinimized(true) }
        }
        val closeBtn = TextView(context).apply {
            text = "×"
            setTextColor(textPrimary)
            textSize = 16f
            gravity = Gravity.CENTER
            contentDescription = "Close floating window"
            layoutParams = LinearLayout.LayoutParams(dp(36), dp(36))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#351418"))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { onClose() }
        }
        headerRow.addView(titleDot)
        headerRow.addView(headerTitle)
        headerRow.addView(minimizeBtn)
        headerRow.addView(closeBtn)
        attachDragHandler(headerRow, tapToExpand = false)

        // Subtle Divider
        val divider = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(1)).apply {
                bottomMargin = dp(10)
            }
            setBackgroundColor(stroke)
        }

        // Row 1: DATE
        val dateRow = createToggleRow(
            label = context.getString(R.string.floating_label_date),
            dp = ::dp,
            bgElevated = bgElevated,
            stroke = stroke,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            onToggleClick = {
                if (!currentState.dateLoading) {
                    onToggleDate(!currentState.dateEnabled)
                }
            }
        )
        dateStatusView = dateRow.statusText
        dateButton = dateRow.toggleButton
        dateProgress = dateRow.progress

        // Row 2: YEAR
        val yearRow = createToggleRow(
            label = context.getString(R.string.floating_label_year),
            dp = ::dp,
            bgElevated = bgElevated,
            stroke = stroke,
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            onToggleClick = {
                if (!currentState.yearLoading) {
                    onToggleYear(!currentState.yearEnabled)
                }
            }
        )
        yearStatusView = yearRow.statusText
        yearButton = yearRow.toggleButton
        yearProgress = yearRow.progress

        // Feedback Banner
        feedbackView = TextView(context).apply {
            textSize = 11f
            setTextColor(textSecondary)
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            visibility = View.GONE
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(8)
            }
            background = GradientDrawable().apply {
                setColor(bgElevated)
                cornerRadius = dp(10).toFloat()
            }
        }

        expandedCard.addView(headerRow)
        expandedCard.addView(divider)
        expandedCard.addView(dateRow.container)
        expandedCard.addView(yearRow.container)
        expandedCard.addView(feedbackView)

        // Minimized Pill
        minimizedPill = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(bgCard)
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), accentBlue)
            }
            elevation = dp(12).toFloat()
            visibility = View.GONE
            contentDescription = "Expand Asset Injector floating window"
        }
        pillStatusDot = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(9), dp(9)).apply {
                marginEnd = dp(8)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(accentBlue)
            }
        }
        val pillLabel = TextView(context).apply {
            text = "AI"
            setTextColor(textPrimary)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        minimizedPill.addView(pillStatusDot)
        minimizedPill.addView(pillLabel)
        attachDragHandler(minimizedPill, tapToExpand = true)

        addView(expandedCard)
        addView(minimizedPill)

        render(currentState)
    }

    private data class ToggleRowRefs(
        val container: LinearLayout,
        val statusText: TextView,
        val toggleButton: TextView,
        val progress: ProgressBar
    )

    private fun createToggleRow(
        label: String,
        dp: (Int) -> Int,
        bgElevated: Int,
        stroke: Int,
        textPrimary: Int,
        textSecondary: Int,
        onToggleClick: () -> Unit
    ): ToggleRowRefs {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(8), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT,
                LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(8)
            }
            background = GradientDrawable().apply {
                setColor(bgElevated)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), stroke)
            }
        }

        val leftColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val title = TextView(context).apply {
            text = label
            setTextColor(textPrimary)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val status = TextView(context).apply {
            text = "Ready"
            setTextColor(textSecondary)
            textSize = 10f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        leftColumn.addView(title)
        leftColumn.addView(status)

        val progress = ProgressBar(context).apply {
            isIndeterminate = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(6)
            }
        }

        val button = TextView(context).apply {
            text = "TURN ON"
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(76)
            minimumHeight = dp(34)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            contentDescription = "$label toggle switch"
            setOnClickListener { onToggleClick() }
        }

        row.addView(leftColumn)
        row.addView(progress)
        row.addView(button)
        return ToggleRowRefs(row, status, button, progress)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachDragHandler(target: View, tapToExpand: Boolean) {
        var lastRawX = 0f
        var lastRawY = 0f
        var totalMove = 0f
        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    totalMove = 0f
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    totalMove += abs(dx) + abs(dy)
                    onDrag(dx, dy)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (tapToExpand && totalMove < 12f) {
                        setMinimized(false)
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun setMinimized(minimized: Boolean) {
        isMinimized = minimized
        expandedCard.visibility = if (minimized) View.GONE else View.VISIBLE
        minimizedPill.visibility = if (minimized) View.VISIBLE else View.GONE
        onMinimizeChanged(minimized)
    }

    fun render(state: OverlayRuntimeState) {
        currentState = state
        val density = resources.displayMetrics.density
        val radius = 10f * density
        val accentBlue = ContextCompat.getColor(context, R.color.accent_blue)
        val successGreen = ContextCompat.getColor(context, R.color.status_success)
        val errorRed = ContextCompat.getColor(context, R.color.status_error)
        val mutedColor = Color.parseColor("#1F2A40")
        val textPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val textSecondary = ContextCompat.getColor(context, R.color.text_secondary)

        dateStatusView.text = state.dateStatus
        dateProgress.visibility = if (state.dateLoading) View.VISIBLE else View.GONE
        dateButton.isEnabled = !state.dateLoading
        dateButton.text = if (state.dateEnabled) "TURN OFF" else "TURN ON"
        dateButton.setTextColor(if (state.dateEnabled) Color.parseColor("#070A10") else textPrimary)
        dateButton.background = GradientDrawable().apply {
            setColor(if (state.dateEnabled) successGreen else mutedColor)
            cornerRadius = radius
        }

        yearStatusView.text = state.yearStatus
        yearProgress.visibility = if (state.yearLoading) View.VISIBLE else View.GONE
        yearButton.isEnabled = !state.yearLoading
        yearButton.text = if (state.yearEnabled) "TURN OFF" else "TURN ON"
        yearButton.setTextColor(if (state.yearEnabled) Color.parseColor("#070A10") else textPrimary)
        yearButton.background = GradientDrawable().apply {
            setColor(if (state.yearEnabled) successGreen else mutedColor)
            cornerRadius = radius
        }

        val anyOn = state.dateEnabled || state.yearEnabled
        pillStatusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (anyOn) successGreen else accentBlue)
        }

        val msg = state.lastMessage
        if (msg.isNullOrBlank()) {
            feedbackView.visibility = View.GONE
        } else {
            feedbackView.visibility = View.VISIBLE
            feedbackView.text = msg
            feedbackView.setTextColor(if (state.lastError) errorRed else successGreen)
            feedbackView.background = GradientDrawable().apply {
                setColor(if (state.lastError) Color.parseColor("#351418") else Color.parseColor("#0B2E26"))
                cornerRadius = radius
            }
        }

        if (isMinimized) {
            expandedCard.visibility = View.GONE
            minimizedPill.visibility = View.VISIBLE
        } else {
            expandedCard.visibility = View.VISIBLE
            minimizedPill.visibility = View.GONE
            if (state.lastError) {
                feedbackView.setTextColor(errorRed)
            } else if (msg.isNullOrBlank()) {
                feedbackView.setTextColor(textSecondary)
            }
        }
    }
}
