package com.rentify.app.core.ui.view

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.google.android.material.card.MaterialCardView
import com.rentify.app.core.ui.R

class RentifyFloatingBottomBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : MaterialCardView(context, attrs, defStyleAttr) {

    data class TabItem(
        val id: Int,
        val titleRes: Int,
        val iconRes: Int
    )

    private var tabs: List<TabItem> = emptyList()

    private val colorInactive = Color.parseColor("#9CA3AF")
    private val colorActive = Color.parseColor("#FFFFFF")

    private val pillHeightPx = dpToPx(42f)
    private val iconSizePx = dpToPx(24f)
    private val iconLabelSpacingPx = dpToPx(6f)
    private val minTouchTargetPx = dpToPx(44f)
    private val horizontalPaddingPx = dpToPx(6f)

    private val pillGlowView: View
    private val pillIndicatorView: View
    private val tabViewsContainer: FrameLayout
    private val tabItemViews = mutableListOf<TabViewHolder>()

    private var selectedIndex = 0
    private var currentAnimator: ValueAnimator? = null

    private var onTabSelectedListener: ((Int) -> Boolean)? = null

    init {
        radius = dpToPx(30f).toFloat()
        cardElevation = dpToPx(8f).toFloat()
        maxCardElevation = dpToPx(10f).toFloat()
        setCardBackgroundColor(Color.WHITE)
        strokeWidth = 0
        strokeColor = Color.TRANSPARENT

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            outlineSpotShadowColor = Color.parseColor("#262563EB")
            outlineAmbientShadowColor = Color.parseColor("#14000000")
        }

        val rootLayout = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            clipChildren = false
            clipToPadding = false
        }
        pillGlowView = View(context).apply {
            background = ContextCompat.getDrawable(context, R.drawable.bg_nav_pill_glow)
            layoutParams = FrameLayout.LayoutParams(0, pillHeightPx).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
            translationY = dpToPx(3f).toFloat()
        }
        rootLayout.addView(pillGlowView)

        pillIndicatorView = View(context).apply {
            background = ContextCompat.getDrawable(context, R.drawable.bg_pill_gradient)
            layoutParams = FrameLayout.LayoutParams(0, pillHeightPx).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        }
        rootLayout.addView(pillIndicatorView)

        tabViewsContainer = FrameLayout(context).apply {
            layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
            clipChildren = false
            clipToPadding = false
        }

        setupTabViews()
        rootLayout.addView(tabViewsContainer)
        addView(rootLayout)
    }

    private class TabViewHolder(
        val hitTarget: View,
        val icon: ImageView,
        val label: TextView,
        val item: TabItem,
        val textWidth: Float
    )

    private fun setupTabViews() {
        tabItemViews.clear()
        tabViewsContainer.removeAllViews()

        val typeface = try {
            ResourcesCompat.getFont(context, R.font.be_vietnam_pro_semibold)
        } catch (_: Exception) {
            android.graphics.Typeface.DEFAULT_BOLD
        }

        tabs.forEachIndexed { index, item ->
            val hitTarget = View(context).apply {
                isClickable = true
                isFocusable = true
                layoutParams = FrameLayout.LayoutParams(0, pillHeightPx).apply {
                    gravity = Gravity.CENTER_VERTICAL
                }
                setOnClickListener {
                    handleTabClick(index)
                }
            }

            val iconView = ImageView(context).apply {
                setImageResource(item.iconRes)
                imageTintList = ColorStateList.valueOf(if (index == selectedIndex) colorActive else colorInactive)
                layoutParams = FrameLayout.LayoutParams(iconSizePx, iconSizePx).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                }
            }

            val labelView = TextView(context).apply {
                setText(item.titleRes)
                setTextColor(colorActive)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface)
                isSingleLine = true
                includeFontPadding = false
                gravity = Gravity.CENTER_VERTICAL
                visibility = if (index == selectedIndex) View.VISIBLE else View.GONE
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                }
            }

            val measuredTextW = labelView.paint.measureText(context.getString(item.titleRes))
            tabViewsContainer.addView(hitTarget)
            tabViewsContainer.addView(iconView)
            tabViewsContainer.addView(labelView)

            tabItemViews.add(TabViewHolder(hitTarget, iconView, labelView, item, measuredTextW))
        }
    }

    fun setTabs(items: List<TabItem>) {
        tabs = items
        selectedIndex = 0
        setupTabViews()
        post { applyLayoutState(selectedIndex) }
    }

    private fun handleTabClick(targetIndex: Int) {
        if (targetIndex == selectedIndex) return

        val targetTab = tabs[targetIndex]
        val canSelect = onTabSelectedListener?.invoke(targetTab.id) ?: true
        if (canSelect) {
            animateToTab(targetIndex)
        }
    }

    fun setOnTabSelectedListener(listener: (Int) -> Boolean) {
        this.onTabSelectedListener = listener
    }

    var selectedItemId: Int
        get() = tabs.getOrNull(selectedIndex)?.id ?: View.NO_ID
        set(value) {
            val index = tabs.indexOfFirst { it.id == value }
            if (index != -1 && index != selectedIndex) {
                animateToTab(index)
            }
        }

    fun setSelectedTab(id: Int, animate: Boolean = true) {
        val index = tabs.indexOfFirst { it.id == valueOrFirst(id) }
        if (index != -1) {
            if (animate) {
                if (index != selectedIndex) {
                    animateToTab(index)
                }
            } else {
                currentAnimator?.cancel()
                selectedIndex = index
                applyLayoutState(index)
            }
        }
    }

    private fun valueOrFirst(id: Int): Int {
        return if (tabs.any { it.id == id }) id else tabs.first().id
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post {
            applyLayoutState(selectedIndex)
        }
    }

    private data class TabMetrics(
        val left: Float,
        val width: Float,
        val iconX: Float,
        val labelX: Float
    )

    private fun calculateMetrics(activeIndex: Int, totalW: Float): List<TabMetrics> {
        val count = tabs.size
        val availableW = totalW - horizontalPaddingPx * 2

        val activeHolder = tabItemViews[activeIndex]
        val activeTextW = activeHolder.textWidth
        val pillPadding = dpToPx(26f).toFloat()

        val activePillW = (iconSizePx + iconLabelSpacingPx + activeTextW + pillPadding)
            .coerceAtLeast(dpToPx(88f).toFloat())
        val remainingW = (availableW - activePillW).coerceAtLeast((count - 1) * minTouchTargetPx.toFloat())
        val inactiveW = remainingW / (count - 1)

        val result = mutableListOf<TabMetrics>()
        var currentX = horizontalPaddingPx.toFloat()

        for (i in 0 until count) {
            if (i == activeIndex) {
                val contentW = iconSizePx + iconLabelSpacingPx + activeTextW
                val iconX = currentX + (activePillW - contentW) / 2f
                val labelX = iconX + iconSizePx + iconLabelSpacingPx
                result.add(TabMetrics(currentX, activePillW, iconX, labelX))
                currentX += activePillW
            } else {
                val iconX = currentX + (inactiveW - iconSizePx) / 2f
                val labelX = iconX + iconSizePx + iconLabelSpacingPx
                result.add(TabMetrics(currentX, inactiveW, iconX, labelX))
                currentX += inactiveW
            }
        }
        return result
    }

    private fun applyLayoutState(activeIndex: Int) {
        if (width <= 0 || tabItemViews.isEmpty()) return

        val metrics = calculateMetrics(activeIndex, width.toFloat())
        val activeMetrics = metrics[activeIndex]

        pillIndicatorView.translationX = activeMetrics.left
        pillIndicatorView.layoutParams = pillIndicatorView.layoutParams.apply {
            width = activeMetrics.width.toInt()
        }

        pillGlowView.translationX = activeMetrics.left
        pillGlowView.layoutParams = pillGlowView.layoutParams.apply {
            width = activeMetrics.width.toInt()
        }

        for (i in tabItemViews.indices) {
            val holder = tabItemViews[i]
            val m = metrics[i]

            holder.hitTarget.translationX = m.left
            holder.hitTarget.layoutParams = holder.hitTarget.layoutParams.apply {
                width = m.width.toInt()
            }

            holder.icon.translationX = m.iconX
            holder.label.translationX = m.labelX

            if (i == activeIndex) {
                holder.label.visibility = View.VISIBLE
                holder.label.alpha = 1f
                holder.icon.imageTintList = ColorStateList.valueOf(colorActive)
            } else {
                holder.label.visibility = View.GONE
                holder.label.alpha = 0f
                holder.icon.imageTintList = ColorStateList.valueOf(colorInactive)
            }
        }
    }

    private fun animateToTab(targetIndex: Int) {
        if (width <= 0 || tabItemViews.isEmpty()) {
            selectedIndex = targetIndex
            return
        }

        currentAnimator?.cancel()

        val fromIndex = selectedIndex
        selectedIndex = targetIndex

        val toMetrics = calculateMetrics(targetIndex, width.toFloat())
        val fromPillX = pillIndicatorView.translationX
        val fromPillW = pillIndicatorView.width.toFloat().takeIf { it > 0f }
            ?: calculateMetrics(fromIndex, width.toFloat())[fromIndex].width

        val toPill = toMetrics[targetIndex]

        val startIconXs = FloatArray(tabItemViews.size) { tabItemViews[it].icon.translationX }
        val startLabelXs = FloatArray(tabItemViews.size) { tabItemViews[it].label.translationX }

        val oldHolder = tabItemViews[fromIndex]
        val newHolder = tabItemViews[targetIndex]

        // Cập nhật hitTarget ngay theo trạng thái mới (tránh requestLayout mỗi frame)
        for (i in tabItemViews.indices) {
            val holder = tabItemViews[i]
            val m = toMetrics[i]
            holder.hitTarget.translationX = m.left
            holder.hitTarget.layoutParams = holder.hitTarget.layoutParams.apply {
                width = m.width.toInt()
            }
        }

        newHolder.label.visibility = View.VISIBLE
        newHolder.label.alpha = 0f

        var isCancelled = false

        currentAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 260L
            interpolator = FastOutSlowInInterpolator()

            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                val pillX = lerp(fromPillX, toPill.left, f)
                val pillW = lerp(fromPillW, toPill.width, f)

                pillIndicatorView.translationX = pillX
                val indLp = pillIndicatorView.layoutParams
                if (indLp.width != pillW.toInt()) {
                    indLp.width = pillW.toInt()
                    pillIndicatorView.requestLayout()
                }

                pillGlowView.translationX = pillX
                val glowLp = pillGlowView.layoutParams
                if (glowLp.width != pillW.toInt()) {
                    glowLp.width = pillW.toInt()
                    pillGlowView.requestLayout()
                }

                for (i in tabItemViews.indices) {
                    val holder = tabItemViews[i]
                    val endM = toMetrics[i]
                    holder.icon.translationX = lerp(startIconXs[i], endM.iconX, f)
                }

                // Label tab cũ mờ nhanh ở nửa đầu, giữ nguyên vị trí không làm lệch icon
                oldHolder.label.translationX = lerp(startLabelXs[fromIndex], toMetrics[fromIndex].labelX, f)
                oldHolder.label.alpha = (1f - f * 2.5f).coerceIn(0f, 1f)

                // Label tab mới trượt cùng icon mới và hiện dần ở nửa sau
                newHolder.label.translationX = newHolder.icon.translationX + iconSizePx + iconLabelSpacingPx
                newHolder.label.alpha = ((f - 0.25f) / 0.75f).coerceIn(0f, 1f)

                oldHolder.icon.imageTintList = ColorStateList.valueOf(
                    ColorUtils.blendARGB(colorActive, colorInactive, f)
                )
                newHolder.icon.imageTintList = ColorStateList.valueOf(
                    ColorUtils.blendARGB(colorInactive, colorActive, f)
                )
            }

            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    isCancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (!isCancelled) {
                        applyLayoutState(targetIndex)
                    }
                }
            })

            start()
        }
    }

    private fun lerp(a: Float, b: Float, f: Float): Float {
        return a + (b - a) * f
    }

    private fun dpToPx(dp: Float): Int {
        return (dp * context.resources.displayMetrics.density + 0.5f).toInt()
    }
}
