package com.rentify.app.landlord.ui.contract

import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import androidx.activity.viewModels
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.contract.ContractCreateRequestDto
import com.rentify.app.core.network.dto.room.RoomMyListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.databinding.ActivityCreateContractBinding
import com.rentify.app.landlord.ui.property.BuildingViewModel
import com.rentify.app.landlord.ui.property.BuildingViewModelFactory
import com.rentify.app.landlord.ui.property.RoomListUiState
import com.rentify.app.landlord.ui.property.RoomViewModel
import com.rentify.app.landlord.ui.property.RoomViewModelFactory
import java.util.Calendar

class CreateContractActivity : BaseActivity<ActivityCreateContractBinding>(
    ActivityCreateContractBinding::inflate
) {
    private val contractViewModel: ContractViewModel by viewModels {
        ContractViewModelFactory(this)
    }

    private val buildingViewModel: BuildingViewModel by viewModels {
        BuildingViewModelFactory(this)
    }

    private val roomViewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private var buildingsList: List<BuildingMyListResponseDto> = emptyList()
    private var roomsList: List<RoomMyListResponseDto> = emptyList()

    private var selectedRoomId: String? = null

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.etVehicleCount.text = "1"
        binding.cardRoom.alpha = DISABLED_ALPHA

        setupDropdowns()
        setupDatePickers()

        binding.btnSubmitContract.setOnClickListener {
            submitContract()
        }

        buildingViewModel.loadBuildings(status = "approved")
    }

    private fun setupDropdowns() {
        binding.cardBuilding.setOnClickListener { binding.actvBuilding.showDropDown() }
        binding.actvBuilding.setOnClickListener { binding.actvBuilding.showDropDown() }
        binding.cardRoom.setOnClickListener {
            if (binding.actvRoom.isEnabled) binding.actvRoom.showDropDown()
        }
        binding.actvRoom.setOnClickListener {
            if (binding.actvRoom.isEnabled) binding.actvRoom.showDropDown()
        }

        binding.actvBuilding.setOnItemClickListener { _, _, position, _ ->
            val building = buildingsList.getOrNull(position) ?: return@setOnItemClickListener
            selectedRoomId = null
            binding.actvRoom.setText("", false)
            binding.actvRoom.isEnabled = true
            binding.cardRoom.alpha = 1f
            roomViewModel.loadRooms(buildingId = building.id, status = "available")
        }

        binding.actvRoom.setOnItemClickListener { _, _, position, _ ->
            val room = roomsList.getOrNull(position) ?: return@setOnItemClickListener
            selectedRoomId = room.id
            clearRoomError()
            binding.etRentPrice.text = room.rentPrice.toString()
            binding.etDepositAmount.text = room.rentPrice.toString()
        }
    }

    private fun setupDatePickers() {
        bindDateField(binding.etStartDate)
        bindDateField(binding.etEndDate)
    }

    private fun bindDateField(field: RentifyTextField) {
        field.editText.apply {
            isFocusable = false
            isCursorVisible = false
            setOnClickListener {
                showDatePicker { dateStr ->
                    field.text = dateStr
                    field.setError(null)
                }
            }
        }
    }

    private fun showDatePicker(onDateSelected: (String) -> Unit) {
        val calendar = Calendar.getInstance()
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH)
        val day = calendar.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(this, { _, selectedYear, selectedMonth, selectedDay ->
            val formatted = String.format("%04d-%02d-%02d", selectedYear, selectedMonth + 1, selectedDay)
            onDateSelected(formatted)
        }, year, month, day).show()
    }

    override fun observeData() {
        buildingViewModel.buildingListState.collectWhenStarted { state ->
            if (state is com.rentify.app.landlord.ui.property.BuildingListUiState.Success) {
                buildingsList = state.buildings
                val adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    state.buildings.map { it.name }
                )
                binding.actvBuilding.setAdapter(adapter)
            }
        }

        roomViewModel.roomListState.collectWhenStarted { state ->
            if (state is RoomListUiState.Success) {
                roomsList = state.rooms
                val adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    state.rooms.map { "Phòng ${it.name}" }
                )
                binding.actvRoom.setAdapter(adapter)
            }
        }

        contractViewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is ContractActionUiState.Loading -> {
                    binding.btnSubmitContract.isEnabled = false
                    binding.progressBar.visibility = View.VISIBLE
                }
                is ContractActionUiState.Success -> {
                    binding.btnSubmitContract.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                    showSuccess(state.message)
                    contractViewModel.resetActionState()
                    setResult(RESULT_OK)
                    finish()
                }
                is ContractActionUiState.Error -> {
                    binding.btnSubmitContract.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                    showError(state.message)
                    contractViewModel.resetActionState()
                }
                is ContractActionUiState.Idle -> {
                    binding.btnSubmitContract.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    private fun submitContract() {
        val roomId = selectedRoomId
        if (roomId.isNullOrEmpty()) {
            binding.cardRoom.setStrokeColor(
                ColorStateList.valueOf(ContextCompat.getColor(this, CoreUiR.color.rentify_error))
            )
            binding.tvRoomError.text = "Vui lòng chọn phòng trống"
            binding.tvRoomError.visibility = View.VISIBLE
            return
        }
        clearRoomError()

        val tenantName = binding.etTenantName.text.trim()
        if (tenantName.isEmpty()) {
            binding.etTenantName.setError("Vui lòng nhập họ tên người thuê")
            return
        }
        binding.etTenantName.setError(null)

        val tenantPhone = binding.etTenantPhone.text.trim()
        if (tenantPhone.isEmpty()) {
            binding.etTenantPhone.setError("Vui lòng nhập số điện thoại")
            return
        }
        binding.etTenantPhone.setError(null)

        val rentPrice = binding.etRentPrice.text.trim().toDoubleOrNull()
        if (rentPrice == null || rentPrice < 0) {
            binding.etRentPrice.setError("Vui lòng nhập giá thuê hợp lệ")
            return
        }
        binding.etRentPrice.setError(null)

        val depositAmount = binding.etDepositAmount.text.trim().toDoubleOrNull()
        if (depositAmount == null || depositAmount < 0) {
            binding.etDepositAmount.setError("Vui lòng nhập tiền cọc hợp lệ")
            return
        }
        binding.etDepositAmount.setError(null)

        val startDate = binding.etStartDate.text.trim()
        if (startDate.isEmpty()) {
            binding.etStartDate.setError("Vui lòng chọn ngày bắt đầu")
            return
        }
        binding.etStartDate.setError(null)

        val endDate = binding.etEndDate.text.trim()
        if (endDate.isEmpty()) {
            binding.etEndDate.setError("Vui lòng chọn ngày kết thúc")
            return
        }
        binding.etEndDate.setError(null)

        val vehicleCount = binding.etVehicleCount.text.trim().toIntOrNull() ?: 1

        val request = ContractCreateRequestDto(
            roomId = roomId,
            tenantName = tenantName,
            tenantPhone = tenantPhone,
            rentPrice = rentPrice,
            depositAmount = depositAmount,
            startDate = startDate,
            endDate = endDate,
            vehicleCount = vehicleCount
        )

        contractViewModel.createContract(request)
    }

    private fun clearRoomError() {
        binding.cardRoom.setStrokeColor(
            ContextCompat.getColorStateList(this, CoreUiR.color.sl_textfield_card_stroke)
        )
        binding.tvRoomError.visibility = View.GONE
    }

    private companion object {
        const val DISABLED_ALPHA = 0.5f
    }
}
