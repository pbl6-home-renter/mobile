package com.rentify.app.landlord.ui.property

import android.animation.ValueAnimator
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.fragment.app.commit
import androidx.interpolator.view.animation.FastOutSlowInInterpolator
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.component.RentifyNoticeDialog
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityCreateBuildingBinding

class CreateBuildingActivity : BaseActivity<ActivityCreateBuildingBinding>(
    ActivityCreateBuildingBinding::inflate
) {
    private val viewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(this)
    }

    private var currentStep = 1
    private var stepperAnimator: ValueAnimator? = null
    private var noticeDialog: Dialog? = null

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        binding.toolbar.setNavigationOnClickListener {
            handleBackNavigation()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackNavigation()
            }
        })

        if (supportFragmentManager.findFragmentById(R.id.stepFragmentContainer) == null) {
            currentStep = 1
            updateStepperUi(1)
            supportFragmentManager.commit {
                replace(R.id.stepFragmentContainer, CreateBuildingInfoFragment())
            }
        } else {
            updateStepperUi(currentStep)
        }
        viewModel.loadProvinces()
    }

    override fun observeData() {
        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is BuildingActionUiState.Loading -> {
                    binding.progressBar.visibility = View.VISIBLE
                }
                is BuildingActionUiState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    viewModel.resetActionState()
                    noticeDialog?.dismiss()
                    noticeDialog = RentifyNoticeDialog.show(
                        context = this,
                        title = "Đã gửi yêu cầu tạo tòa nhà",
                        message = "Thông tin tòa nhà và minh chứng sở hữu đã được gửi. Vui lòng chờ Admin xét duyệt trước khi tạo phòng.",
                        type = RentifyNoticeDialog.Type.SUCCESS,
                        confirmText = "Đã hiểu",
                        onConfirm = {
                            setResult(RESULT_OK)
                            finish()
                        }
                    )
                }
                is BuildingActionUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    if (state.code == "GEOCODING_FAILED") {
                        viewModel.updateCreateDraft { it.copy(step1ServerError = state.message) }
                        viewModel.resetActionState()
                        goToInfoStep()
                    }
                }
                is BuildingActionUiState.Idle -> {
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    fun goToInfoStep() {
        val isMovingBack = currentStep > 1
        currentStep = 1
        supportFragmentManager.commit {
            if (isMovingBack) {
                setCustomAnimations(R.anim.slide_in_left, R.anim.slide_out_right)
            }
            replace(R.id.stepFragmentContainer, CreateBuildingInfoFragment())
        }
        updateStepperUi(1, animate = isMovingBack)
    }

    fun goToProofStep() {
        currentStep = 2
        supportFragmentManager.commit {
            setCustomAnimations(R.anim.slide_in_right, R.anim.slide_out_left)
            replace(R.id.stepFragmentContainer, CreateBuildingProofFragment())
        }
        updateStepperUi(2, animate = true)
    }

    private fun updateStepperUi(step: Int, animate: Boolean = false) {
        val activeText = ContextCompat.getColor(this, CoreUiR.color.rentify_text_primary)
        val mutedText = ContextCompat.getColor(this, CoreUiR.color.rentify_text_muted)

        binding.tvStep1Badge.setBackgroundResource(R.drawable.bg_stepper_active)
        binding.tvStep1Badge.setTextColor(Color.WHITE)

        val applyStepLabels: (Int) -> Unit = { targetStep ->
            if (targetStep >= 2) {
                binding.tvStep2Badge.setBackgroundResource(R.drawable.bg_stepper_active)
                binding.tvStep2Badge.setTextColor(Color.WHITE)
                binding.tvStep1Label.setTextColor(mutedText)
                binding.tvStep1Label.setTypeface(binding.tvStep1Label.typeface, Typeface.NORMAL)
                binding.tvStep2Label.setTextColor(activeText)
                binding.tvStep2Label.setTypeface(binding.tvStep2Label.typeface, Typeface.BOLD)
            } else {
                binding.tvStep2Badge.setBackgroundResource(R.drawable.bg_stepper_inactive)
                binding.tvStep2Badge.setTextColor(Color.parseColor("#64748B"))
                binding.tvStep1Label.setTextColor(activeText)
                binding.tvStep1Label.setTypeface(binding.tvStep1Label.typeface, Typeface.BOLD)
                binding.tvStep2Label.setTextColor(mutedText)
                binding.tvStep2Label.setTypeface(binding.tvStep2Label.typeface, Typeface.NORMAL)
            }
        }

        val applyConnectorState: (Float) -> Unit = { weight ->
            val params = binding.viewStepConnectorFill.layoutParams as LinearLayout.LayoutParams
            params.weight = weight
            binding.viewStepConnectorFill.layoutParams = params
            val fraction = (weight - 1f).coerceIn(0f, 1f)
            binding.viewStepConnectorSolid.alpha = fraction
            binding.viewStepConnectorFade.alpha = 1f - fraction
        }

        val fillParams = binding.viewStepConnectorFill.layoutParams as LinearLayout.LayoutParams
        val targetWeight = if (step >= 2) 2f else 1f
        stepperAnimator?.cancel()

        if (!animate) {
            applyConnectorState(targetWeight)
            applyStepLabels(step)
            return
        }

        if (step == 1) {
            applyStepLabels(1)
        }

        val startWeight = fillParams.weight
        stepperAnimator = ValueAnimator.ofFloat(startWeight, targetWeight).apply {
            duration = STEP_TRANSITION_DURATION_MS
            interpolator = FastOutSlowInInterpolator()
            addUpdateListener { anim ->
                applyConnectorState(anim.animatedValue as Float)
            }
            doOnEnd {
                if (step >= 2) {
                    applyStepLabels(2)
                }
            }
            start()
        }
    }

    override fun onDestroy() {
        stepperAnimator?.cancel()
        noticeDialog?.dismiss()
        super.onDestroy()
    }

    companion object {
        private const val STEP_TRANSITION_DURATION_MS = 260L
    }

    private fun handleBackNavigation() {
        if (currentStep == 2) {
            goToInfoStep()
        } else {
            finish()
        }
    }
}
