package com.rentify.app.landlord.ui.property

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.rentify.app.core.network.dto.room.RoomMyListResponseDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.landlord.ui.common.StatusPalette
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityBuildingRoomsOverviewBinding

class BuildingRoomsOverviewActivity : BaseActivity<ActivityBuildingRoomsOverviewBinding>(
    ActivityBuildingRoomsOverviewBinding::inflate
) {

    private val roomViewModel: RoomViewModel by viewModels {
        RoomViewModelFactory(this)
    }

    private lateinit var floorAdapter: FloorSectionAdapter
    private var buildingId: String = ""
    private var selectedStatusFilter: String? = null
    private var hasMutated = false

    private val roomDetailLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && buildingId.isNotEmpty()) {
            hasMutated = true
            setResult(RESULT_OK)
            roomViewModel.loadRooms(buildingId = buildingId, status = null)
        }
    }

    private val createRoomLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && buildingId.isNotEmpty()) {
            hasMutated = true
            setResult(RESULT_OK)
            roomViewModel.loadRooms(buildingId = buildingId, status = null)
        }
    }

    override fun initView() {
        binding.rootLayout.applySystemBarsPadding(top = true, bottom = true)

        buildingId = intent.getStringExtra(EXTRA_BUILDING_ID).orEmpty()
        val buildingName = intent.getStringExtra(EXTRA_BUILDING_NAME).orEmpty()
        if (buildingId.isEmpty()) {
            showError("Không tìm thấy mã tòa nhà")
            finish()
            return
        }

        binding.toolbar.title = buildingName.ifBlank { "Danh sách phòng" }
        binding.toolbar.setNavigationOnClickListener {
            if (hasMutated) setResult(RESULT_OK)
            finish()
        }

        setupLegendDots()
        setupFilters()

        floorAdapter = FloorSectionAdapter { room ->
            val intent = LandlordRoomDetailActivity.newIntent(this, room.id)
            roomDetailLauncher.launch(intent)
        }
        binding.rvFloorSections.apply {
            layoutManager = LinearLayoutManager(this@BuildingRoomsOverviewActivity)
            adapter = floorAdapter
        }

        binding.swipeRefresh.setOnRefreshListener {
            roomViewModel.loadRooms(buildingId = buildingId, status = null)
        }

        binding.fabAddRoom.setOnClickListener {
            val intent = CreateRoomActivity.newIntent(this, buildingId)
            createRoomLauncher.launch(intent)
        }

        roomViewModel.loadRooms(buildingId = buildingId, status = null)
    }

    private fun setupLegendDots() {
        binding.dotLegendOccupied.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#2563EB"))
        }
        binding.dotLegendAvailable.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(StatusPalette.successText(this@BuildingRoomsOverviewActivity))
        }
        binding.dotLegendMaintenance.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(StatusPalette.warningText(this@BuildingRoomsOverviewActivity))
        }
    }

    private fun setupFilters() {
        binding.chipStatusAll.setOnClickListener { selectFilter(null) }
        binding.chipStatusOccupied.setOnClickListener { selectFilter("occupied") }
        binding.chipStatusAvailable.setOnClickListener { selectFilter("available") }
        binding.chipStatusMaintenance.setOnClickListener { selectFilter("maintenance") }
    }

    private fun selectFilter(status: String?) {
        selectedStatusFilter = status
        val chips = listOf(
            binding.chipStatusAll to null,
            binding.chipStatusOccupied to "occupied",
            binding.chipStatusAvailable to "available",
            binding.chipStatusMaintenance to "maintenance"
        )
        val selectedTextColor = ContextCompat.getColor(this, CoreUiR.color.rentify_on_primary)
        val unselectedTextColor = ContextCompat.getColor(this, CoreUiR.color.rentify_text_primary)
        for ((chipView, chipStatus) in chips) {
            val isSelected = chipStatus == status
            chipView.setBackgroundResource(
                if (isSelected) CoreUiR.drawable.bg_pill_gradient else R.drawable.bg_filter_chip_unselected
            )
            chipView.setTextColor(if (isSelected) selectedTextColor else unselectedTextColor)
        }
        floorAdapter.updateFilter(selectedStatusFilter)
    }

    override fun observeData() {
        roomViewModel.roomListState.collectWhenStarted { state ->
            when (state) {
                is RoomListUiState.Loading -> {
                    if (!binding.swipeRefresh.isRefreshing && floorAdapter.itemCount == 0) {
                        binding.progressBar.visibility = View.VISIBLE
                    }
                }
                is RoomListUiState.Success -> {
                    binding.progressBar.visibility = View.GONE
                    binding.swipeRefresh.isRefreshing = false
                    bindRooms(state.rooms)
                }
                is RoomListUiState.Error -> {
                    binding.progressBar.visibility = View.GONE
                    binding.swipeRefresh.isRefreshing = false
                    showError(state.message)
                }
            }
        }
    }

    private fun bindRooms(rooms: List<RoomMyListResponseDto>) {
        val occupiedCount = rooms.count { it.status.equals("occupied", ignoreCase = true) }
        val availableCount = rooms.count { it.status.equals("available", ignoreCase = true) }
        val maintenanceCount = rooms.size - occupiedCount - availableCount

        binding.chipStatusAll.text = "Tất cả ${rooms.size}"
        binding.chipStatusOccupied.text = "Đã thuê $occupiedCount"
        binding.chipStatusAvailable.text = "Phòng trống $availableCount"
        binding.chipStatusMaintenance.text = "Bảo trì $maintenanceCount"

        if (rooms.isEmpty()) {
            binding.tvEmptyRooms.visibility = View.VISIBLE
            binding.rvFloorSections.visibility = View.GONE
            floorAdapter.submitSections(emptyList(), selectedStatusFilter)
            return
        }

        binding.tvEmptyRooms.visibility = View.GONE
        binding.rvFloorSections.visibility = View.VISIBLE

        val grouped = rooms
            .groupBy { (it.floorNumber ?: 1).coerceAtLeast(1) }
            .toSortedMap()
            .map { (floor, floorRooms) ->
                FloorSectionItem(
                    floorNumber = floor,
                    title = "Tầng $floor",
                    rooms = floorRooms.sortedBy { it.name }
                )
            }

        floorAdapter.submitSections(grouped, selectedStatusFilter)
    }

    companion object {
        private const val EXTRA_BUILDING_ID = "extra_building_id"
        private const val EXTRA_BUILDING_NAME = "extra_building_name"

        fun newIntent(context: Context, buildingId: String, buildingName: String): Intent {
            return Intent(context, BuildingRoomsOverviewActivity::class.java)
                .putExtra(EXTRA_BUILDING_ID, buildingId)
                .putExtra(EXTRA_BUILDING_NAME, buildingName)
        }
    }
}
