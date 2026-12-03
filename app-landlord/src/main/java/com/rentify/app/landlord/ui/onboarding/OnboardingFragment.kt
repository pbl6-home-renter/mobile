package com.rentify.app.landlord.ui.onboarding

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.airbnb.lottie.LottieAnimationView
import com.google.android.material.tabs.TabLayoutMediator
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.transformer.ParallaxDepthPageTransformer
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.FragmentOnboardingBinding

class OnboardingFragment : BaseFragment<FragmentOnboardingBinding>(
    FragmentOnboardingBinding::inflate,
) {

    interface OnboardingListener {
        fun onNavigateToLogin()
    }

    private var listener: OnboardingListener? = null

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = context as? OnboardingListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    private val onboardingAdapter = OnboardingAdapter()

    private val pages = listOf(
        OnboardingPage(
            animationAsset = "onboarding_1.json",
            titleRes = R.string.onboarding_title_1,
            descriptionRes = R.string.onboarding_desc_1,
        ),
        OnboardingPage(
            animationAsset = "onboarding_2.json",
            titleRes = R.string.onboarding_title_2,
            descriptionRes = R.string.onboarding_desc_2,
        ),
        OnboardingPage(
            animationAsset = "onboarding_3.json",
            titleRes = R.string.onboarding_title_3,
            descriptionRes = R.string.onboarding_desc_3,
        ),
    )

    private var pageChangeCallback: ViewPager2.OnPageChangeCallback? = null
    private var isLastPageShown = false
    private var hasNavigated = false
    private var pageAdvanceAnimator: ValueAnimator? = null

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)
        setupViewPager()
        setupIndicator()
        setupListeners()
    }

    private fun setupViewPager() {
        binding.vpOnboarding.adapter = onboardingAdapter
        binding.vpOnboarding.offscreenPageLimit = (pages.size - 1).coerceAtLeast(1)
        binding.vpOnboarding.setPageTransformer(ParallaxDepthPageTransformer())
        onboardingAdapter.submitList(pages)

        pageChangeCallback = object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                super.onPageSelected(position)
                val isLastPage = position == (pages.size - 1)
                updateNextButtonLabel(isLastPage)
            }
        }
        pageChangeCallback?.let { binding.vpOnboarding.registerOnPageChangeCallback(it) }
    }

    private fun updateNextButtonLabel(isLastPage: Boolean) {
        if (isLastPage == isLastPageShown) return
        isLastPageShown = isLastPage
        val targetRes = if (isLastPage) R.string.onboarding_start else R.string.onboarding_continue
        binding.btnNext.animate()
            .alpha(0.6f)
            .scaleX(0.97f)
            .scaleY(0.97f)
            .setDuration(100L)
            .withEndAction {
                if (view == null) return@withEndAction
                binding.btnNext.setText(targetRes)
                binding.btnNext.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(140L)
                    .start()
            }
            .start()
    }

    private fun setupIndicator() {
        TabLayoutMediator(binding.tabIndicator, binding.vpOnboarding) { _, _ -> }.attach()
    }

    private fun setupListeners() {
        binding.btnNext.setOnClickListener {
            if (hasNavigated) return@setOnClickListener
            val pager = binding.vpOnboarding
            if (isLastPageShown || pager.currentItem >= (pages.size - 1)) {
                hasNavigated = true
                pageAdvanceAnimator?.cancel()
                pauseOnboardingAnimations()
                binding.btnNext.isEnabled = false
                binding.btnNext.animate().cancel()
                binding.btnNext.animate()
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .alpha(0.8f)
                    .setDuration(70L)
                    .withEndAction {
                        if (view != null) navigateToLogin()
                    }
                    .start()
            } else if (!pager.isFakeDragging) {
                playNextTapFeedback()
                smoothAdvanceToNextPage()
            }
        }
    }

    private fun smoothAdvanceToNextPage() {
        val pager = binding.vpOnboarding
        if (pager.width <= 0 || pager.isFakeDragging) {
            pager.setCurrentItem(pager.currentItem + 1, true)
            return
        }
        pageAdvanceAnimator?.cancel()
        var previousValue = 0f
        if (!pager.beginFakeDrag()) {
            pager.setCurrentItem(pager.currentItem + 1, true)
            return
        }
        val dragDistance = pager.width.toFloat()
        pageAdvanceAnimator = ValueAnimator.ofFloat(0f, dragDistance).apply {
            duration = 350L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { anim ->
                if (view == null) return@addUpdateListener
                val currentValue = anim.animatedValue as Float
                val delta = currentValue - previousValue
                previousValue = currentValue
                pager.fakeDragBy(-delta)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (view != null && pager.isFakeDragging) {
                        pager.endFakeDrag()
                    }
                }

                override fun onAnimationCancel(animation: Animator) {
                    if (view != null && pager.isFakeDragging) {
                        pager.endFakeDrag()
                    }
                }
            })
            start()
        }
    }

    private fun playNextTapFeedback() {
        binding.btnNext.animate().cancel()
        binding.btnNext.animate()
            .scaleX(0.96f)
            .scaleY(0.96f)
            .alpha(0.85f)
            .setDuration(70L)
            .withEndAction {
                if (view == null) return@withEndAction
                binding.btnNext.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(90L)
                    .start()
            }
            .start()
    }

    private fun pauseOnboardingAnimations() {
        val recyclerView = binding.vpOnboarding.getChildAt(0) as? RecyclerView ?: return
        for (i in 0 until recyclerView.childCount) {
            recyclerView.getChildAt(i)
                .findViewById<LottieAnimationView>(R.id.animationView)
                ?.pauseAnimation()
        }
    }

    private fun navigateToLogin() {
        listener?.onNavigateToLogin()
    }

    override fun onDestroyView() {
        pageAdvanceAnimator?.cancel()
        pageAdvanceAnimator = null
        pageChangeCallback?.let { binding.vpOnboarding.unregisterOnPageChangeCallback(it) }
        pageChangeCallback = null
        super.onDestroyView()
    }

    companion object {
        fun newInstance(): OnboardingFragment = OnboardingFragment()
    }
}
