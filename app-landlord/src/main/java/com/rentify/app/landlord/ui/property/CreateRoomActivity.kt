package com.rentify.app.landlord.ui.property

import android.content.Context
import android.content.res.ColorStateList
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.view.View
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.viewModels
import com.rentify.app.core.network.dto.building.BuildingMyListResponseDto
import com.rentify.app.core.network.dto.room.RoomAmenitiesDto
import com.rentify.app.core.network.dto.room.RoomCreateRequestDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.core.ui.extension.showMessage
import com.rentify.app.core.ui.extension.showSuccess
import com.rentify.app.landlord.databinding.ActivityCreateRoomBinding

class CreateRoomActivity : BaseActivity<ActivityCreateRoomBinding>(
    ActivityCreateRoomBinding::inflate
) {
    private val viewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private var buildingsList: List<BuildingMyListResponseDto> = emptyList()
    private var selectedBuildingId: String? = null
    private var preselectedBuildingId: String? = null

    private val genderPolicyOptions = listOf(
        "Tất cả (Không giới hạn)" to "any",
        "Nam" to "male",
        "Nữ" to "female"
    )
    private var selectedGenderPolicy: String = "any"
    private var selectedRoomPhotos: List<Triple<ByteArray, String, String>> = emptyList()

    private val pickRoomPhotosLauncher = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        val loaded = uris.mapNotNull { uri ->
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@mapNotNull null
            val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: "room_${System.currentTimeMillis()}.jpg"
            val mime = contentResolver.getType(uri) ?: "image/jpeg"
            Triple(bytes, name, mime)
        }
        selectedRoomPhotos = loaded
        binding.tvRoomPhotosCount.text = if (loaded.isEmpty()) {
            "Chưa chọn ảnh"
        } else {
            "Đã chọn ${loaded.size} ảnh"
        }
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        preselectedBuildingId = intent.getStringExtra(EXTRA_BUILDING_ID)

        binding.toolbar.setNavigationOnClickListener {
            finish()
        }

        binding.etFloorNumber.text = "1"
        binding.etRentPrice.text = "0"

        setupDropdowns()

        binding.btnQuickFillDeposit.setOnClickListener {
            val rentText = binding.etRentPrice.text.trim()
            if (rentText.isNotEmpty()) {
                binding.etDepositAmount.text = rentText
                binding.etDepositAmount.setError(null)
            } else {
                showMessage("Vui lòng nhập giá thuê trước")
            }
        }

        binding.btnPickRoomPhotos.setOnClickListener {
            pickRoomPhotosLauncher.launch("image/*")
        }

        binding.btnSubmitRoom.setOnClickListener {
            submitRoom()
        }

        viewModel.loadApprovedBuildings()
    }

    private fun setupDropdowns() {
        binding.cardBuilding.setOnClickListener { binding.actvBuilding.showDropDown() }
        binding.actvBuilding.setOnClickListener { binding.actvBuilding.showDropDown() }
        binding.cardGenderPolicy.setOnClickListener { binding.actvGenderPolicy.showDropDown() }
        binding.actvGenderPolicy.setOnClickListener { binding.actvGenderPolicy.showDropDown() }

        binding.actvBuilding.setOnItemClickListener { _, _, position, _ ->
            selectedBuildingId = buildingsList.getOrNull(position)?.id
            clearBuildingError()
        }

        val genderAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_dropdown_item_1line,
            genderPolicyOptions.map { it.first }
        )
        binding.actvGenderPolicy.setAdapter(genderAdapter)
        binding.actvGenderPolicy.setText(genderPolicyOptions[0].first, false)
        binding.actvGenderPolicy.setOnItemClickListener { _, _, position, _ ->
            selectedGenderPolicy = genderPolicyOptions.getOrNull(position)?.second ?: "any"
        }
    }

    override fun observeData() {
        viewModel.approvedBuildings.collectWhenStarted { buildings ->
            buildingsList = buildings
            val adapter = ArrayAdapter(
                this,
                android.R.layout.simple_dropdown_item_1line,
                buildings.map { it.name }
            )
            binding.actvBuilding.setAdapter(adapter)
            if (buildings.isNotEmpty() && selectedBuildingId == null) {
                val target = preselectedBuildingId?.let { id ->
                    buildings.firstOrNull { it.id == id }
                } ?: buildings[0]
                binding.actvBuilding.setText(target.name, false)
                selectedBuildingId = target.id
            }
        }

        viewModel.actionState.collectWhenStarted { state ->
            when (state) {
                is RoomActionUiState.Loading -> {
                    binding.btnSubmitRoom.isEnabled = false
                    binding.progressBar.visibility = View.VISIBLE
                }
                is RoomActionUiState.Success -> {
                    binding.btnSubmitRoom.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                    showSuccess(state.message)
                    viewModel.resetActionState()
                    setResult(RESULT_OK)
                    finish()
                }
                is RoomActionUiState.Error -> {
                    binding.btnSubmitRoom.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                    showError(state.message)
                    viewModel.resetActionState()
                }
                is RoomActionUiState.Idle -> {
                    binding.btnSubmitRoom.isEnabled = true
                    binding.progressBar.visibility = View.GONE
                }
            }
        }
    }

    private fun submitRoom() {
        val buildingId = selectedBuildingId
        if (buildingId.isNullOrEmpty()) {
            binding.cardBuilding.setStrokeColor(
                ColorStateList.valueOf(ContextCompat.getColor(this, CoreUiR.color.rentify_error))
            )
            binding.tvBuildingError.text = "Vui lòng chọn tòa nhà"
            binding.tvBuildingError.visibility = View.VISIBLE
            return
        }
        clearBuildingError()

        val name = binding.etRoomName.text.trim()
        if (name.isEmpty()) {
            binding.etRoomName.setError("Vui lòng nhập tên/số phòng")
            return
        }
        binding.etRoomName.setError(null)

        val floorNumber = binding.etFloorNumber.text.trim().toIntOrNull()
        if (floorNumber == null || floorNumber < 1) {
            binding.etFloorNumber.setError("Vui lòng nhập số tầng hợp lệ")
            return
        }
        binding.etFloorNumber.setError(null)

        val area = binding.etArea.text.trim()
        if (area.isEmpty()) {
            binding.etArea.setError("Vui lòng nhập diện tích")
            return
        }
        binding.etArea.setError(null)

        val rentPrice = binding.etRentPrice.text.trim().toLongOrNull()
        if (rentPrice == null || rentPrice < 0) {
            binding.etRentPrice.setError("Vui lòng nhập giá thuê hợp lệ")
            return
        }
        binding.etRentPrice.setError(null)

        val depositAmount = binding.etDepositAmount.text.trim().toLongOrNull()
        if (depositAmount == null || depositAmount < 0) {
            binding.etDepositAmount.setError("Vui lòng nhập tiền cọc hợp lệ")
            return
        }
        binding.etDepositAmount.setError(null)

        val maxOccupancy = binding.etMaxOccupancy.text.trim().toIntOrNull()

        val amenities = RoomAmenitiesDto(
            aircon = binding.cbAircon.isChecked,
            fridge = binding.cbFridge.isChecked,
            wcInside = binding.cbWcInside.isChecked,
            waterHeater = binding.cbWaterHeater.isChecked,
            mezzanine = binding.cbMezzanine.isChecked,
            table = binding.cbTable.isChecked,
            chair = binding.cbChair.isChecked
        )

        if (selectedRoomPhotos.isEmpty()) {
            showError("Vui lòng chọn tối thiểu 1 ảnh phòng")
            return
        }

        val request = RoomCreateRequestDto(
            buildingId = buildingId,
            name = name,
            floorNumber = floorNumber,
            area = area,
            rentPrice = rentPrice,
            depositAmount = depositAmount,
            maxOccupancy = maxOccupancy,
            genderPolicy = selectedGenderPolicy,
            amenities = amenities,
            photoMediaIds = emptyList()
        )

        viewModel.createRoom(request, selectedRoomPhotos)
    }

    private fun clearBuildingError() {
        binding.cardBuilding.setStrokeColor(
            ContextCompat.getColorStateList(this, CoreUiR.color.sl_textfield_card_stroke)
        )
        binding.tvBuildingError.visibility = View.GONE
    }

    companion object {
        const val EXTRA_BUILDING_ID = "extra_building_id"

        fun newIntent(context: Context, buildingId: String? = null): Intent {
            return Intent(context, CreateRoomActivity::class.java).apply {
                if (!buildingId.isNullOrBlank()) {
                    putExtra(EXTRA_BUILDING_ID, buildingId)
                }
            }
        }
    }
}

