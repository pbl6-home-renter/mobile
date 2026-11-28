package com.rentify.app.core.ui.splash

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import androidx.lifecycle.lifecycleScope
import com.rentify.app.core.data.local.datastore.AppDataStore
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.ui.base.BaseFragment
import com.rentify.app.core.ui.databinding.FragmentSplashBinding
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SplashFragment : BaseFragment<FragmentSplashBinding>(
    FragmentSplashBinding::inflate,
) {

    interface SplashListener {
        fun onSplashCompleted(isOnboardingCompleted: Boolean, hasAccessToken: Boolean)
    }

    private var listener: SplashListener? = null
    private var progressAnimator: ValueAnimator? = null
    private var hasCompleted = false

    override fun onAttach(context: Context) {
        super.onAttach(context)
        listener = context as? SplashListener
    }

    override fun onDetach() {
        super.onDetach()
        listener = null
    }

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)

        val iconRes = arguments?.getInt(ARG_ICON_RES, 0) ?: 0
        val resolvedIcon = if (iconRes != 0) iconRes else requireContext().applicationInfo.icon
        if (resolvedIcon != 0) {
            binding.ivSplashLogo.setImageResource(resolvedIcon)
        }
        binding.tvSplashTitle.text = arguments?.getString(ARG_TITLE).orEmpty().ifBlank { "Rentify" }
        applyBrandGradientToTitle()

        startProgressAndWarmUp()
    }

    private fun applyBrandGradientToTitle() {
        val titleView = binding.tvSplashTitle
        titleView.doOnLayout {
            val width = titleView.paint.measureText(titleView.text.toString())
            if (width <= 0f) return@doOnLayout
            val startColor = ContextCompat.getColor(requireContext(), com.rentify.app.core.ui.R.color.rentify_primary_light)
            val endColor = ContextCompat.getColor(requireContext(), com.rentify.app.core.ui.R.color.rentify_primary)
            titleView.paint.shader = LinearGradient(
                0f,
                0f,
                width,
                titleView.height.toFloat(),
                intArrayOf(startColor, endColor),
                null,
                Shader.TileMode.CLAMP,
            )
            titleView.invalidate()
        }
    }

    private fun startProgressAndWarmUp() {
        progressAnimator?.cancel()
        progressAnimator = ValueAnimator.ofInt(0, 85).apply {
            duration = 320L
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { anim ->
                if (view != null) {
                    binding.progressSplash.progress = anim.animatedValue as Int
                }
            }
            start()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val appContext = requireContext().applicationContext
            val initDeferred = async(Dispatchers.IO) {
                NetworkClient.warmUp()
                val appDataStore = AppDataStore(appContext)
                val tokenDataStore = TokenDataStore(appContext)
                val isOnboardingCompleted = appDataStore.isOnboardingCompleted.first()
                val token = tokenDataStore.accessToken.first()
                isOnboardingCompleted to !token.isNullOrBlank()
            }

            delay(360L)
            val (isOnboardingCompleted, hasAccessToken) = initDeferred.await()
            if (view == null || hasCompleted) return@launch

            finishProgressAndNavigate(isOnboardingCompleted, hasAccessToken)
        }
    }

    private fun finishProgressAndNavigate(
        isOnboardingCompleted: Boolean,
        hasAccessToken: Boolean,
    ) {
        progressAnimator?.cancel()
        val currentProgress = binding.progressSplash.progress
        progressAnimator = ValueAnimator.ofInt(currentProgress, 100).apply {
            duration = 90L
            addUpdateListener { anim ->
                if (view != null) {
                    binding.progressSplash.progress = anim.animatedValue as Int
                }
            }
            start()
        }

        binding.progressSplash.postDelayed({
            if (view == null || hasCompleted) return@postDelayed
            hasCompleted = true
            listener?.onSplashCompleted(isOnboardingCompleted, hasAccessToken)
        }, 100L)
    }

    override fun onDestroyView() {
        progressAnimator?.cancel()
        progressAnimator = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_ICON_RES = "arg_icon_res"
        private const val ARG_TITLE = "arg_title"

        fun newInstance(
            iconRes: Int = 0,
            title: String = "Rentify",
        ): SplashFragment {
            return SplashFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_ICON_RES, iconRes)
                    putString(ARG_TITLE, title)
                }
            }
        }
    }
}
