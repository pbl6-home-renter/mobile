package com.rentify.app.landlord.ui.component

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.airbnb.lottie.LottieAnimationView
import com.airbnb.lottie.LottieDrawable
import com.rentify.app.landlord.R
import com.rentify.app.core.ui.R as CoreUiR

class LandlordLoadingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var attachedHost: ViewGroup? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(0, 0)
    }

    override fun setVisibility(visibility: Int) {
        super.setVisibility(visibility)
        syncOverlayState()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        syncOverlayState()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        syncOverlayState()
    }

    override fun onDetachedFromWindow() {
        unregisterFromHost()
        super.onDetachedFromWindow()
    }

    private fun syncOverlayState() {
        val shouldShow = isAttachedToWindow && visibility == VISIBLE && isShown
        if (shouldShow) {
            val host = findWindowHost() ?: return
            attachedHost?.takeIf { it !== host }?.let {
                OverlayController.get(it)?.setSourceActive(this, false)
            }
            attachedHost = host
            OverlayController.getOrCreate(host).setSourceActive(this, true)
        } else {
            unregisterFromHost()
        }
    }

    private fun unregisterFromHost() {
        val host = attachedHost ?: findWindowHost()
        if (host != null) {
            OverlayController.get(host)?.setSourceActive(this, false)
        }
        attachedHost = null
    }

    private fun findWindowHost(): ViewGroup? {
        val root = rootView ?: return null
        return root.findViewById<ViewGroup>(android.R.id.content) ?: (root as? ViewGroup)
    }

    private class OverlayController(private val host: ViewGroup) {

        private val activeSources = LinkedHashSet<LandlordLoadingView>()
        private val overlayLayout: FrameLayout
        private val lottieView: LottieAnimationView
        private val density = host.resources.displayMetrics.density

        init {
            val sizePx = (LOTTIE_SIZE_DP * density + 0.5f).toInt()
            lottieView = LottieAnimationView(host.context).apply {
                setAnimation(LOTTIE_ASSET)
                repeatCount = LottieDrawable.INFINITE
                layoutParams = FrameLayout.LayoutParams(sizePx, sizePx, Gravity.CENTER)
            }

            val scrimAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) SCRIM_ALPHA_BLUR else SCRIM_ALPHA_PLAIN
            val surface = ContextCompat.getColor(host.context, CoreUiR.color.rentify_surface)
            overlayLayout = FrameLayout(host.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(ColorUtils.setAlphaComponent(surface, scrimAlpha))
                isClickable = true
                isFocusable = true
                elevation = OVERLAY_ELEVATION_DP * density
                visibility = GONE
                addView(lottieView)
            }
        }

        fun setSourceActive(source: LandlordLoadingView, active: Boolean) {
            if (active) {
                activeSources.add(source)
            } else {
                activeSources.remove(source)
            }
            activeSources.removeAll { !it.isAttachedToWindow || it.visibility != VISIBLE || !it.isShown }

            if (activeSources.isNotEmpty()) {
                showOverlay()
            } else {
                hideOverlay()
            }
        }

        private fun showOverlay() {
            if (overlayLayout.parent == null) {
                host.addView(overlayLayout)
            } else {
                overlayLayout.bringToFront()
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val blurPx = BLUR_RADIUS_DP * density
                val blurEffect = RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                for (i in 0 until host.childCount) {
                    val child = host.getChildAt(i)
                    if (child !== overlayLayout) {
                        child.setRenderEffect(blurEffect)
                    }
                }
            }

            overlayLayout.visibility = VISIBLE
            if (!lottieView.isAnimating) {
                lottieView.playAnimation()
            }
        }

        private fun hideOverlay() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                for (i in 0 until host.childCount) {
                    val child = host.getChildAt(i)
                    if (child !== overlayLayout) {
                        child.setRenderEffect(null)
                    }
                }
            }

            if (lottieView.isAnimating) {
                lottieView.cancelAnimation()
            }
            overlayLayout.visibility = GONE
        }

        companion object {
            private const val LOTTIE_ASSET = "loading_ring_ball.json"
            private const val LOTTIE_SIZE_DP = 320f
            private const val OVERLAY_ELEVATION_DP = 100f
            private const val BLUR_RADIUS_DP = 10f
            private const val SCRIM_ALPHA_BLUR = 0xB3
            private const val SCRIM_ALPHA_PLAIN = 0xE6

            fun get(host: ViewGroup): OverlayController? {
                return host.getTag(R.id.landlord_loading_overlay) as? OverlayController
            }

            fun getOrCreate(host: ViewGroup): OverlayController {
                return get(host) ?: OverlayController(host).also {
                    host.setTag(R.id.landlord_loading_overlay, it)
                }
            }
        }
    }
}
