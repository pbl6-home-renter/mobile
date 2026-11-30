package com.rentify.app.landlord

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.airbnb.lottie.LottieCompositionFactory
import com.rentify.app.core.data.local.datastore.AppDataStore
import com.rentify.app.core.data.local.datastore.TokenDataStore
import com.rentify.app.core.data.repository.auth.AuthRepositoryImpl
import com.rentify.app.core.network.api.AuthApiService
import com.rentify.app.core.network.client.NetworkClient
import com.rentify.app.core.network.dto.auth.AuthLoginResponseDto
import com.rentify.app.core.network.dto.auth.AuthRegisterResponseDto
import com.rentify.app.core.ui.auth.ForgotPasswordFragment
import com.rentify.app.core.ui.auth.LoginFragment
import com.rentify.app.core.ui.auth.RegisterFragment
import com.rentify.app.core.ui.auth.ResetPasswordFragment
import com.rentify.app.core.ui.auth.VerifyEmailFragment
import com.rentify.app.core.ui.auth.VerifyOtpFragment
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.core.ui.splash.SplashFragment
import com.rentify.app.core.ui.home.HomePlaceholderFragment
import com.rentify.app.landlord.databinding.ActivityMainBinding
import com.rentify.app.landlord.push.FcmPayload
import com.rentify.app.landlord.push.PushNotificationPresenter
import com.rentify.app.landlord.push.PushRegistration
import com.rentify.app.landlord.ui.notification.NotificationNavigator
import com.rentify.app.landlord.ui.main.LandlordMainFragment
import com.rentify.app.landlord.ui.onboarding.OnboardingFragment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : BaseActivity<ActivityMainBinding>(
    ActivityMainBinding::inflate,
), SplashFragment.SplashListener,
    OnboardingFragment.OnboardingListener,
    LoginFragment.LoginListener,
    RegisterFragment.RegisterListener,
    ForgotPasswordFragment.ForgotPasswordListener,
    VerifyEmailFragment.VerifyEmailListener,
    VerifyOtpFragment.VerifyOtpListener,
    ResetPasswordFragment.ResetPasswordListener,
    HomePlaceholderFragment.HomePlaceholderListener,
    LandlordMainFragment.LandlordMainListener {

    private val tokenDataStore by lazy { TokenDataStore(applicationContext) }
    private val appDataStore by lazy { AppDataStore(applicationContext) }
    private var pendingPushPayload: FcmPayload? = null

    override fun initView() {
        lifecycleScope.launch(Dispatchers.IO) {
            NetworkClient.warmUp()
        }
        if (supportFragmentManager.findFragmentById(R.id.fragmentContainer) == null) {
            showSplashScreen()
        }
        capturePushIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        capturePushIntent(intent)
        openPendingPushIfHome()
    }

    private fun capturePushIntent(source: Intent?) {
        val extras = source?.extras ?: return
        val isPush = extras.getBoolean(PushNotificationPresenter.EXTRA_FROM_PUSH, false) ||
            extras.containsKey(SYSTEM_PUSH_MESSAGE_ID)
        if (!isPush) return
        val raw = extras.keySet()
            .filterNot { it.startsWith(SYSTEM_PUSH_PREFIX) || it == PushNotificationPresenter.EXTRA_FROM_PUSH }
            .mapNotNull { key -> extras.getString(key)?.let { key to it } }
            .toMap()
        pendingPushPayload = FcmPayload.from(raw)
        source.replaceExtras(Bundle())
    }

    private fun openPendingPushIfHome() {
        val payload = pendingPushPayload ?: return
        if (supportFragmentManager.findFragmentById(R.id.fragmentContainer) !is LandlordMainFragment) return
        pendingPushPayload = null
        NotificationNavigator.resolveIntent(this, payload.type, payload.deepLink, payload.data)
            ?.let { startActivity(it) }
    }

    private fun checkAppStartDestination() {
        lifecycleScope.launch {
            val token = tokenDataStore.accessToken.first()
            val isOnboardingCompleted = appDataStore.isOnboardingCompleted.first()

            when {
                !token.isNullOrBlank() -> {
                    showHomeScreen()
                }
                isOnboardingCompleted -> {
                    showLoginScreen()
                }
                else -> {
                    showOnboardingScreen()
                }
            }
        }
    }

    override fun onSplashCompleted(isOnboardingCompleted: Boolean, hasAccessToken: Boolean) {
        when {
            hasAccessToken -> showHomeScreen()
            isOnboardingCompleted -> showLoginScreen()
            else -> showOnboardingScreen()
        }
    }

    override fun onNavigateToLogin() {
        lifecycleScope.launch(Dispatchers.IO) {
            appDataStore.setOnboardingCompleted(true)
        }
        showLoginScreen()
    }

    override fun onLoginSuccess(response: AuthLoginResponseDto) {
        showSuccess("Đăng nhập thành công! Chào mừng ${response.profile.name}")
        showHomeScreen()
    }

    override fun onLogoutClicked() {
        performLogout()
    }

    override fun onNavigateToRegister() {
        showRegisterScreen()
    }

    override fun onNavigateToForgotPassword() {
        showForgotPasswordScreen()
    }

    override fun onRegisterSuccess(response: AuthRegisterResponseDto) {
        if (response.verificationRequired) {
            showVerifyEmailScreen(response.email, justSent = true)
        } else {
            showSuccess("Đăng ký thành công! Vui lòng đăng nhập")
            showLoginScreen()
        }
    }

    override fun onNavigateToVerifyEmail(email: String) {
        showVerifyEmailScreen(email, justSent = false)
    }

    override fun onVerifyEmailLoginRequested() {
        showLoginScreen()
    }

    override fun onRequestResetSuccess(email: String) {
        showSuccess("Đã gửi yêu cầu cho $email! Vui lòng kiểm tra mã xác thực")
        showVerifyOtpScreen(email)
    }

    override fun onVerifyOtpSuccess(token: String) {
        showResetPasswordScreen(token)
    }

    override fun onResetPasswordSuccess() {
        showSuccess("Đặt lại mật khẩu thành công! Vui lòng đăng nhập lại")
        supportFragmentManager.popBackStack(null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE)
        showLoginScreen()
    }

    private fun showSplashScreen() {
        LottieCompositionFactory.fromAsset(applicationContext, "onboarding_1.json")
        LottieCompositionFactory.fromAsset(applicationContext, "onboarding_2.json")
        LottieCompositionFactory.fromAsset(applicationContext, "onboarding_3.json")
        val splashFragment = SplashFragment.newInstance(
            iconRes = R.mipmap.ic_launcher_round,
            title = getString(R.string.app_name),
        )
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, splashFragment)
            .commit()
    }

    private fun showOnboardingScreen() {
        val onboardingFragment = OnboardingFragment.newInstance()
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.fragmentContainer, onboardingFragment)
            .commit()
    }

    private fun showLoginScreen() {
        pendingPushPayload = null
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.fragmentContainer, LoginFragment.newInstance())
            .commit()
    }

    override fun onLandlordLogoutRequested() {
        performLogout()
    }

    private fun performLogout() {
        lifecycleScope.launch {
            val token = tokenDataStore.accessToken.first()
            withContext(Dispatchers.IO) {
                runCatching { PushRegistration(applicationContext).unregister() }
            }
            val authApi = NetworkClient.createService<AuthApiService>(
                tokenProvider = { token }
            )
            val authRepo = AuthRepositoryImpl(authApi, tokenDataStore)
            authRepo.logout()
            showSuccess("Đã đăng xuất thành công")
            showLoginScreen()
        }
    }

    private fun showHomeScreen() {
        lifecycleScope.launch(Dispatchers.IO) {
            PushRegistration(applicationContext).registerCurrentToken()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, LandlordMainFragment.newInstance())
            .runOnCommit { openPendingPushIfHome() }
            .commit()
    }

    private fun showRegisterScreen() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, RegisterFragment.newInstance(role = "LANDLORD"))
            .commit()
    }

    private fun showVerifyEmailScreen(email: String, justSent: Boolean) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, VerifyEmailFragment.newInstance(email, justSent))
            .commit()
    }

    private fun showForgotPasswordScreen() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, ForgotPasswordFragment.newInstance())
            .commit()
    }

    private fun showVerifyOtpScreen(email: String) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, VerifyOtpFragment.newInstance(email))
            .addToBackStack(null)
            .commit()
    }

    private fun showResetPasswordScreen(token: String) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, ResetPasswordFragment.newInstance(token))
            .addToBackStack(null)
            .commit()
    }

    private companion object {
        const val SYSTEM_PUSH_PREFIX = "google."
        const val SYSTEM_PUSH_MESSAGE_ID = "google.message_id"
    }
}
