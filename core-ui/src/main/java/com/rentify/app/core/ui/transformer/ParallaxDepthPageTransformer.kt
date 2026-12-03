package com.rentify.app.core.ui.transformer

import android.view.View
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.abs
import kotlin.math.pow

class ParallaxDepthPageTransformer(
    private val minScale: Float = 0.86f
) : ViewPager2.PageTransformer {

    private var idsResolved = false
    private var animationViewId = 0
    private var titleViewId = 0
    private var descriptionViewId = 0

    override fun transformPage(page: View, position: Float) {
        val absPosition = abs(position)
        val pageWidth = page.width.toFloat()
        val density = page.resources.displayMetrics.density

        if (absPosition >= 1f) {
            page.alpha = 0f
            page.visibility = View.INVISIBLE
            page.translationX = 0f
            return
        }

        resolveViewIdsIfNeeded(page)

        page.visibility = View.VISIBLE
        page.pivotX = pageWidth * 0.5f
        page.pivotY = page.height * 0.5f

        val factor = (1f - absPosition).coerceIn(0f, 1f)
        val easedAlpha = factor.pow(1.4f)
        val scale = minScale + (1f - minScale) * factor

        page.scaleX = scale
        page.scaleY = scale
        page.alpha = easedAlpha
        page.translationX = -position * (pageWidth * 0.12f)

        page.findViewById<View>(animationViewId)?.apply {
            translationX = position * (pageWidth * 0.42f)
            val animScale = 0.82f + 0.18f * factor
            scaleX = animScale
            scaleY = animScale
        }
        page.findViewById<View>(titleViewId)?.apply {
            translationX = position * (pageWidth * 0.18f)
            translationY = absPosition * (18f * density)
        }
        page.findViewById<View>(descriptionViewId)?.apply {
            translationX = position * (pageWidth * 0.08f)
            translationY = absPosition * (32f * density)
        }
    }

    private fun resolveViewIdsIfNeeded(page: View) {
        if (idsResolved) return
        idsResolved = true
        val res = page.resources
        val pkg = page.context.packageName
        val animId = res.getIdentifier("animationView", "id", pkg)
        animationViewId = if (animId != 0) animId else res.getIdentifier("ivImage", "id", pkg)
        titleViewId = res.getIdentifier("tvTitle", "id", pkg)
        descriptionViewId = res.getIdentifier("tvDescription", "id", pkg)
    }
}
