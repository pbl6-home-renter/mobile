package com.rentify.app.landlord.ui.common

import com.rentify.app.core.network.dto.user.UserCurrentResponseDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AccountLockSnapshot(
    val userId: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val status: String = "active",
    val lockReason: String? = null,
    val lockedAt: String? = null
) {
    val isLocked: Boolean
        get() = status == "locked"
}

object LandlordAccountLockState {
    private val _state = MutableStateFlow(AccountLockSnapshot())
    val state: StateFlow<AccountLockSnapshot> = _state.asStateFlow()

    val isLocked: Boolean
        get() = _state.value.isLocked

    fun updateFromUser(user: UserCurrentResponseDto) {
        _state.value = AccountLockSnapshot(
            userId = user.id.takeIf { it.isNotBlank() },
            email = user.email.takeIf { it.isNotBlank() },
            phone = user.phone.takeIf { it.isNotBlank() },
            status = user.status,
            lockReason = user.lockReason,
            lockedAt = user.lockedAt
        )
    }

    fun reset() {
        _state.value = AccountLockSnapshot()
    }
}
