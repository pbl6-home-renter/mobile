package com.rentify.app.landlord.ui.property

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.rentify.app.core.network.dto.billing.RateItemDto
import com.rentify.app.core.network.dto.billing.RateTierStepDto
import com.rentify.app.core.ui.R as CoreUiR
import com.rentify.app.core.ui.base.BaseActivity
import com.rentify.app.core.ui.component.RentifyDropdownField
import com.rentify.app.core.ui.component.RentifyTextField
import com.rentify.app.core.ui.extension.applySystemBarsPadding
import com.rentify.app.core.ui.extension.enableClearFocusOnTouchOutside
import com.rentify.app.core.ui.extension.setOnSingleClickListener
import com.rentify.app.core.ui.extension.showError
import com.rentify.app.landlord.R
import com.rentify.app.landlord.databinding.ActivityRatePolicyBinding
import com.rentify.app.landlord.ui.common.MoneyInputHelper
import org.json.JSONArray
import org.json.JSONObject

class RatePolicyActivity : BaseActivity<ActivityRatePolicyBinding>(
    ActivityRatePolicyBinding::inflate
) {

    private class TierRowHolder(
        val rootView: View,
        val viewDivider: View,
        val tvTitle: TextView,
        val btnRemove: MaterialButton,
        val etFrom: RentifyTextField,
        val etTo: RentifyTextField,
        val etPrice: RentifyTextField,
        val tvLastNote: TextView
    )

    private class BlockHolder(
        val rootView: View,
        val isBasicContainer: Boolean,
        val preservedTieredItem: RateItemDto?,
        var typeCode: String,
        var rateKindCode: String,
        var billingUnitCode: String,
        val btnRemove: MaterialButton,
        val etName: RentifyTextField,
        val etPrice: RentifyTextField,
        val actvUnit: RentifyDropdownField,
        val tierHolders: MutableList<TierRowHolder> = mutableListOf()
    )

    sealed interface Result {
        data class Save(val rates: List<RateItemDto>) : Result
        object InheritBuilding : Result
    }

    private val holders = mutableListOf<BlockHolder>()

    override fun initView() {
        binding.root.applySystemBarsPadding(top = true, bottom = true)
        binding.root.enableClearFocusOnTouchOutside()

        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Thiết lập dịch vụ"
        val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)
        val canInherit = intent.getBooleanExtra(EXTRA_CAN_INHERIT_BUILDING, false)
        val initialRates = parseRatesJson(intent.getStringExtra(EXTRA_RATES_JSON))

        binding.toolbar.title = title
        binding.toolbar.setNavigationOnClickListener { finish() }

        if (!subtitle.isNullOrBlank()) {
            binding.tvRateSubtitle.text = subtitle
        }

        if (canInherit) {
            binding.btnInheritBuildingRate.visibility = View.VISIBLE
            binding.btnInheritBuildingRate.setOnSingleClickListener {
                setResult(
                    Activity.RESULT_OK,
                    Intent().putExtra(EXTRA_ACTION, ACTION_INHERIT)
                )
                finish()
            }
        }

        val normalizedRates = initialRates.map {
            it.copy(type = PolicySettingBottomSheetHelper.normalizeServiceType(it.type))
        }
        val existingElectricity = normalizedRates.firstOrNull { it.type == "electricity" }
            ?: RateItemDto(
                type = "electricity",
                name = PolicySettingBottomSheetHelper.defaultNameForType("electricity"),
                rateKind = "flat",
                unitPrice = null,
                billingUnit = "kwh"
            )
        val existingWater = normalizedRates.firstOrNull { it.type == "water" }
            ?: RateItemDto(
                type = "water",
                name = PolicySettingBottomSheetHelper.defaultNameForType("water"),
                rateKind = "flat",
                unitPrice = null,
                billingUnit = "m3"
            )
        val optionalRates = normalizedRates.filter {
            it !== existingElectricity && it !== existingWater &&
                it.type != "electricity" && it.type != "water"
        }

        addBlock(existingElectricity, isBasic = true)
        addBlock(existingWater, isBasic = true)
        optionalRates.forEach { addBlock(it, isBasic = false) }
        refreshOptionalEmptyState()

        binding.btnAddRateBlock.setOnSingleClickListener {
            showPickServiceTypeSheet()
        }

        binding.btnSaveRatePolicies.setOnSingleClickListener {
            saveAndReturn()
        }
    }

    private fun refreshOptionalEmptyState() {
        val hasOptional = holders.any { !it.isBasicContainer }
        binding.tvOptionalRatesEmpty.isVisible = !hasOptional
    }

    private fun showPickServiceTypeSheet() {
        val dialog = BottomSheetDialog(this)
        val sheetView = LayoutInflater.from(this).inflate(R.layout.bottom_sheet_pick_service_type, null)
        dialog.setContentView(sheetView)

        val optionsContainer = sheetView.findViewById<LinearLayout>(R.id.layoutServiceTypeOptions)
        PolicySettingBottomSheetHelper.OPTIONAL_SERVICE_TYPES.forEach { option ->
            val row = TextView(this).apply {
                text = option.label
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, CoreUiR.color.rentify_text_primary))
                typeface = ResourcesCompat.getFont(context, CoreUiR.font.be_vietnam_pro_medium)
                setPadding(dp(12), dp(14), dp(12), dp(14))
                val outValue = android.util.TypedValue()
                context.theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
                setBackgroundResource(outValue.resourceId)
                setOnClickListener {
                    dialog.dismiss()
                    val defaultKind = PolicySettingBottomSheetHelper.defaultRateKindForType(option.code)
                    val defaultUnit = PolicySettingBottomSheetHelper.defaultBillingUnitFor(option.code, defaultKind)
                    addBlock(
                        prefill = RateItemDto(
                            type = option.code,
                            name = PolicySettingBottomSheetHelper.defaultNameForType(option.code),
                            rateKind = defaultKind,
                            unitPrice = null,
                            billingUnit = defaultUnit
                        ),
                        isBasic = false
                    )
                    refreshOptionalEmptyState()
                }
            }
            optionsContainer.addView(row)
        }

        dialog.show()
    }

    private fun addBlock(prefill: RateItemDto, isBasic: Boolean) {
        val container = if (isBasic) binding.layoutBasicRatesContainer else binding.layoutOptionalRatesContainer
        val blockView = LayoutInflater.from(this).inflate(R.layout.item_rate_policy_block, container, false)

        val tvTitle = blockView.findViewById<TextView>(R.id.tvRateBlockTitle)
        val tvElectricityMode = blockView.findViewById<TextView>(R.id.tvElectricityStaticMode)
        val btnRemove = blockView.findViewById<MaterialButton>(R.id.btnRemoveRateBlock)
        val layoutReadOnlyTiered = blockView.findViewById<LinearLayout>(R.id.layoutReadOnlyTiered)
        val tvReadOnlyTierSummary = blockView.findViewById<TextView>(R.id.tvReadOnlyTierSummary)
        val layoutEditableFields = blockView.findViewById<LinearLayout>(R.id.layoutEditableFields)

        val layoutElectricityModeGroup = blockView.findViewById<LinearLayout>(R.id.layoutElectricityModeGroup)
        val btnElectricityFlat = blockView.findViewById<TextView>(R.id.btnElectricityFlat)
        val btnElectricityTiered = blockView.findViewById<TextView>(R.id.btnElectricityTiered)
        val layoutElectricityTierSection = blockView.findViewById<LinearLayout>(R.id.layoutElectricityTierSection)
        val layoutElectricityTierRows = blockView.findViewById<LinearLayout>(R.id.layoutElectricityTierRows)
        val btnAddElectricityTier = blockView.findViewById<MaterialButton>(R.id.btnAddElectricityTier)

        val layoutWaterModeGroup = blockView.findViewById<LinearLayout>(R.id.layoutWaterModeGroup)
        val btnWaterMetered = blockView.findViewById<TextView>(R.id.btnWaterMetered)
        val btnWaterPerHead = blockView.findViewById<TextView>(R.id.btnWaterPerHead)
        val btnWaterPerRoom = blockView.findViewById<TextView>(R.id.btnWaterPerRoom)

        val actvType = blockView.findViewById<RentifyDropdownField>(R.id.actvServiceType)
        val etName = blockView.findViewById<RentifyTextField>(R.id.etServiceName)
        val actvKind = blockView.findViewById<RentifyDropdownField>(R.id.actvRateKind)
        val actvUnit = blockView.findViewById<RentifyDropdownField>(R.id.actvBillingUnit)
        val layoutUnitPriceField = blockView.findViewById<View>(R.id.layoutUnitPriceField)
        val etPrice = blockView.findViewById<RentifyTextField>(R.id.etUnitPrice)
        val tvUnitPriceSuffix = blockView.findViewById<TextView>(R.id.tvUnitPriceSuffix)

        val typeCode = PolicySettingBottomSheetHelper.normalizeServiceType(prefill.type)
        val isReadOnlyTiered = prefill.rateKind.equals("tiered", ignoreCase = true) && typeCode != "electricity"

        if (isReadOnlyTiered) {
            tvTitle.text = prefill.name.ifBlank {
                PolicySettingBottomSheetHelper.defaultNameForType(typeCode).ifBlank { "Dịch vụ bậc thang" }
            }
            btnRemove.visibility = View.GONE
            layoutEditableFields.visibility = View.GONE
            layoutReadOnlyTiered.visibility = View.VISIBLE
            tvReadOnlyTierSummary.text = formatTierStepsSummary(prefill.steps, prefill.billingUnit)

            val holder = BlockHolder(
                rootView = blockView,
                isBasicContainer = isBasic,
                preservedTieredItem = prefill,
                typeCode = typeCode,
                rateKindCode = prefill.rateKind,
                billingUnitCode = prefill.billingUnit,
                btnRemove = btnRemove,
                etName = etName,
                etPrice = etPrice,
                actvUnit = actvUnit
            )
            holders.add(holder)
            container.addView(blockView)
            return
        }

        val initialKind = prefill.rateKind.ifBlank {
            PolicySettingBottomSheetHelper.defaultRateKindForType(typeCode)
        }
        val initialUnit = prefill.billingUnit.ifBlank {
            PolicySettingBottomSheetHelper.defaultBillingUnitFor(typeCode, initialKind)
        }

        val holder = BlockHolder(
            rootView = blockView,
            isBasicContainer = isBasic,
            preservedTieredItem = null,
            typeCode = typeCode,
            rateKindCode = initialKind,
            billingUnitCode = initialUnit,
            btnRemove = btnRemove,
            etName = etName,
            etPrice = etPrice,
            actvUnit = actvUnit
        )

        MoneyInputHelper.attachThousandsFormatter(etPrice)
        etPrice.editText.setSelectAllOnFocus(true)
        etName.text = prefill.name
        val cleanDigits = prefill.unitPrice?.substringBefore(".")?.filter { it.isDigit() }.orEmpty()
        if (cleanDigits.isNotEmpty()) {
            etPrice.text = MoneyInputHelper.formatThousands(cleanDigits.toLongOrNull() ?: 0L)
        }

        fun updatePriceDecorations() {
            val unitLabel = PolicySettingBottomSheetHelper.unitLabelFor(holder.billingUnitCode)
            etPrice.textInputLayout.isExpandedHintEnabled = false
            etPrice.textInputLayout.prefixText = null
            etPrice.textInputLayout.suffixText = null
            etPrice.textInputLayout.hint = "Đơn giá"
            etPrice.textInputLayout.placeholderText = PolicySettingBottomSheetHelper.priceHintForType(holder.typeCode)
            tvUnitPriceSuffix.text = "đ / $unitLabel"
            etPrice.editText.setPaddingRelative(
                etPrice.editText.paddingStart,
                etPrice.editText.paddingTop,
                dp(88),
                etPrice.editText.paddingBottom
            )
        }

        fun updateOtherUnitVisibility() {
            val showUnitDropdown = holder.typeCode == "other" &&
                (holder.rateKindCode == "fixed_per_period" || holder.rateKindCode == "flat")
            actvUnit.isVisible = showUnitDropdown
            if (showUnitDropdown) {
                val unitAdapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    PolicySettingBottomSheetHelper.OTHER_FLEX_UNITS.map { it.label }
                )
                actvUnit.setAdapter(unitAdapter)
                val selectedUnit = PolicySettingBottomSheetHelper.OTHER_FLEX_UNITS.firstOrNull {
                    it.code == holder.billingUnitCode
                } ?: PolicySettingBottomSheetHelper.OTHER_FLEX_UNITS.first()
                holder.billingUnitCode = selectedUnit.code
                actvUnit.setText(selectedUnit.label, false)
            }
        }

        when {
            typeCode == "electricity" -> {
                tvTitle.text = "Điện"
                btnRemove.visibility = View.GONE
                tvElectricityMode.visibility = View.GONE
                layoutElectricityModeGroup.visibility = View.VISIBLE
                etName.visibility = View.GONE
                if (etName.text.isBlank()) {
                    etName.text = PolicySettingBottomSheetHelper.defaultNameForType("electricity")
                }
                actvType.visibility = View.GONE
                actvKind.visibility = View.GONE
                actvUnit.visibility = View.GONE
                layoutWaterModeGroup.visibility = View.GONE
                holder.billingUnitCode = "kwh"

                fun refreshTierRows() {
                    holder.tierHolders.forEachIndexed { index, tier ->
                        tier.viewDivider.visibility = if (index == 0) View.GONE else View.VISIBLE
                        tier.tvTitle.text = "Bậc ${index + 1}"
                        tier.btnRemove.visibility = if (holder.tierHolders.size > 2) View.VISIBLE else View.GONE
                        val isLast = index == holder.tierHolders.lastIndex
                        tier.etTo.textInputLayout.hint = "Đến"
                        tier.etTo.textInputLayout.placeholderText = if (isLast) "Trở lên" else null
                        tier.tvLastNote.visibility = if (isLast) View.VISIBLE else View.GONE
                    }
                }

                fun addTierRow(fromVal: Int, toVal: Int?, priceVal: String?) {
                    val tierView = LayoutInflater.from(this)
                        .inflate(R.layout.item_rate_tier_step, layoutElectricityTierRows, false)
                    val viewDivider = tierView.findViewById<View>(R.id.viewTierDivider)
                    val tierTitle = tierView.findViewById<TextView>(R.id.tvTierTitle)
                    val btnRemoveTier = tierView.findViewById<MaterialButton>(R.id.btnRemoveTier)
                    val etFrom = tierView.findViewById<RentifyTextField>(R.id.etTierFrom)
                    val etTo = tierView.findViewById<RentifyTextField>(R.id.etTierTo)
                    val etTierPrice = tierView.findViewById<RentifyTextField>(R.id.etTierPrice)
                    val tvLastNote = tierView.findViewById<TextView>(R.id.tvTierLastNote)

                    etFrom.textInputLayout.isExpandedHintEnabled = false
                    etTo.textInputLayout.isExpandedHintEnabled = false
                    etTierPrice.textInputLayout.isExpandedHintEnabled = false
                    etFrom.editText.setSelectAllOnFocus(true)
                    etTo.editText.setSelectAllOnFocus(true)
                    etTierPrice.editText.setSelectAllOnFocus(true)
                    etFrom.text = fromVal.toString()
                    etTo.text = toVal?.toString().orEmpty()
                    etFrom.editText.setPaddingRelative(
                        etFrom.editText.paddingStart,
                        etFrom.editText.paddingTop,
                        dp(54),
                        etFrom.editText.paddingBottom
                    )
                    etTo.editText.setPaddingRelative(
                        etTo.editText.paddingStart,
                        etTo.editText.paddingTop,
                        dp(54),
                        etTo.editText.paddingBottom
                    )
                    MoneyInputHelper.attachThousandsFormatter(etTierPrice)
                    etTierPrice.textInputLayout.hint = "Đơn giá"
                    etTierPrice.textInputLayout.placeholderText = "2.500"
                    etTierPrice.editText.setPaddingRelative(
                        etTierPrice.editText.paddingStart,
                        etTierPrice.editText.paddingTop,
                        dp(88),
                        etTierPrice.editText.paddingBottom
                    )
                    val tierDigits = priceVal?.substringBefore(".")?.filter { it.isDigit() }.orEmpty()
                    if (tierDigits.isNotEmpty()) {
                        etTierPrice.text = MoneyInputHelper.formatThousands(tierDigits.toLongOrNull() ?: 0L)
                    }

                    val tierHolder = TierRowHolder(
                        rootView = tierView,
                        viewDivider = viewDivider,
                        tvTitle = tierTitle,
                        btnRemove = btnRemoveTier,
                        etFrom = etFrom,
                        etTo = etTo,
                        etPrice = etTierPrice,
                        tvLastNote = tvLastNote
                    )

                    etTo.editText.addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            val idx = holder.tierHolders.indexOf(tierHolder)
                            if (idx >= 0 && idx + 1 < holder.tierHolders.size) {
                                val toNum = s?.toString()?.trim()?.toIntOrNull()
                                val fromNum = etFrom.text.trim().toIntOrNull() ?: 0
                                if (toNum != null && toNum >= fromNum) {
                                    holder.tierHolders[idx + 1].etFrom.text = (toNum + 1).toString()
                                }
                            }
                        }
                    })

                    btnRemoveTier.setOnClickListener {
                        if (holder.tierHolders.size > 2) {
                            holder.tierHolders.remove(tierHolder)
                            layoutElectricityTierRows.removeView(tierView)
                            refreshTierRows()
                        }
                    }

                    holder.tierHolders.add(tierHolder)
                    layoutElectricityTierRows.addView(tierView)
                    refreshTierRows()
                }

                fun applyElectricityMode(isTiered: Boolean, clearOnSwitch: Boolean) {
                    if (isTiered) {
                        holder.rateKindCode = "tiered"
                        styleSegmentButton(btnElectricityTiered, selected = true)
                        styleSegmentButton(btnElectricityFlat, selected = false)
                        layoutUnitPriceField.visibility = View.GONE
                        layoutElectricityTierSection.visibility = View.VISIBLE
                        if (holder.tierHolders.isEmpty()) {
                            val initialSteps = prefill.steps
                            if (!initialSteps.isNullOrEmpty()) {
                                initialSteps.forEach { step ->
                                    addTierRow(step.from, step.to, step.price)
                                }
                            } else {
                                addTierRow(0, 50, null)
                                addTierRow(51, null, null)
                            }
                        }
                    } else {
                        holder.rateKindCode = "flat"
                        styleSegmentButton(btnElectricityFlat, selected = true)
                        styleSegmentButton(btnElectricityTiered, selected = false)
                        layoutElectricityTierSection.visibility = View.GONE
                        layoutUnitPriceField.visibility = View.VISIBLE
                        if (clearOnSwitch) {
                            etPrice.text = ""
                            etPrice.setError(null)
                        }
                        updatePriceDecorations()
                    }
                }

                applyElectricityMode(
                    isTiered = holder.rateKindCode.equals("tiered", ignoreCase = true),
                    clearOnSwitch = false
                )
                btnElectricityFlat.setOnClickListener {
                    if (holder.rateKindCode != "flat") {
                        applyElectricityMode(isTiered = false, clearOnSwitch = true)
                    }
                }
                btnElectricityTiered.setOnClickListener {
                    if (holder.rateKindCode != "tiered") {
                        applyElectricityMode(isTiered = true, clearOnSwitch = true)
                    }
                }
                btnAddElectricityTier.setOnClickListener {
                    val lastTier = holder.tierHolders.lastOrNull()
                    val lastFrom = lastTier?.etFrom?.text?.trim()?.toIntOrNull() ?: 0
                    var lastTo = lastTier?.etTo?.text?.trim()?.toIntOrNull()
                    if (lastTier != null && lastTo == null) {
                        lastTo = lastFrom + 50
                        lastTier.etTo.text = lastTo.toString()
                    }
                    val nextFrom = (lastTo ?: (lastFrom + 50)) + 1
                    addTierRow(nextFrom, null, null)
                }
            }
            typeCode == "water" -> {
                tvTitle.text = "Nước"
                btnRemove.visibility = View.GONE
                tvElectricityMode.visibility = View.GONE
                layoutElectricityModeGroup.visibility = View.GONE
                etName.visibility = View.GONE
                if (etName.text.isBlank()) {
                    etName.text = PolicySettingBottomSheetHelper.defaultNameForType("water")
                }
                actvType.visibility = View.GONE
                actvKind.visibility = View.GONE
                actvUnit.visibility = View.GONE
                layoutWaterModeGroup.visibility = View.VISIBLE

                fun applyWaterMode(targetRateKind: String, clearPrice: Boolean) {
                    val normalizedKind = when (targetRateKind) {
                        "per_head" -> "per_head"
                        "fixed_per_period" -> "fixed_per_period"
                        else -> "flat"
                    }
                    holder.rateKindCode = normalizedKind
                    holder.billingUnitCode = when (normalizedKind) {
                        "per_head" -> "person"
                        "fixed_per_period" -> "room"
                        else -> "m3"
                    }
                    styleSegmentButton(btnWaterMetered, selected = normalizedKind == "flat")
                    styleSegmentButton(btnWaterPerHead, selected = normalizedKind == "per_head")
                    styleSegmentButton(btnWaterPerRoom, selected = normalizedKind == "fixed_per_period")
                    if (clearPrice) {
                        etPrice.text = ""
                        etPrice.setError(null)
                    }
                    updatePriceDecorations()
                }

                applyWaterMode(targetRateKind = holder.rateKindCode, clearPrice = false)
                btnWaterMetered.setOnClickListener {
                    if (holder.rateKindCode != "flat") {
                        applyWaterMode(targetRateKind = "flat", clearPrice = true)
                    }
                }
                btnWaterPerHead.setOnClickListener {
                    if (holder.rateKindCode != "per_head") {
                        applyWaterMode(targetRateKind = "per_head", clearPrice = true)
                    }
                }
                btnWaterPerRoom.setOnClickListener {
                    if (holder.rateKindCode != "fixed_per_period") {
                        applyWaterMode(targetRateKind = "fixed_per_period", clearPrice = true)
                    }
                }
            }
            else -> {
                tvTitle.text = PolicySettingBottomSheetHelper.OPTIONAL_SERVICE_TYPES
                    .firstOrNull { it.code == typeCode }?.label ?: "Dịch vụ khác"
                btnRemove.visibility = View.VISIBLE
                tvElectricityMode.visibility = View.GONE
                layoutWaterModeGroup.visibility = View.GONE
                actvType.visibility = View.VISIBLE
                actvKind.visibility = View.VISIBLE

                val typeOptions = PolicySettingBottomSheetHelper.OPTIONAL_SERVICE_TYPES
                val typeAdapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    typeOptions.map { it.label }
                )
                actvType.setAdapter(typeAdapter)
                val initTypeOpt = typeOptions.firstOrNull { it.code == typeCode } ?: typeOptions.last()
                actvType.setText(initTypeOpt.label, false)

                fun bindRateKindsForCurrentType(resetToDefault: Boolean) {
                    val allowedKinds = PolicySettingBottomSheetHelper.allowedRateKindsForType(holder.typeCode)
                    val kindAdapter = ArrayAdapter(
                        this,
                        android.R.layout.simple_dropdown_item_1line,
                        allowedKinds.map { it.label }
                    )
                    actvKind.setAdapter(kindAdapter)
                    val targetKind = if (resetToDefault) {
                        PolicySettingBottomSheetHelper.defaultRateKindForType(holder.typeCode)
                    } else {
                        holder.rateKindCode
                    }
                    val chosenKind = allowedKinds.firstOrNull { it.code == targetKind } ?: allowedKinds.first()
                    holder.rateKindCode = chosenKind.code
                    actvKind.setText(chosenKind.label, false)
                    holder.billingUnitCode = PolicySettingBottomSheetHelper.defaultBillingUnitFor(
                        holder.typeCode,
                        holder.rateKindCode
                    )
                    updateOtherUnitVisibility()
                    updatePriceDecorations()
                }

                bindRateKindsForCurrentType(resetToDefault = false)
                etName.textInputLayout.placeholderText = null

                actvType.setOnItemClickListener { _, _, position, _ ->
                    val selected = typeOptions.getOrNull(position) ?: return@setOnItemClickListener
                    if (selected.code == holder.typeCode) return@setOnItemClickListener
                    holder.typeCode = selected.code
                    tvTitle.text = selected.label

                    if (PolicySettingBottomSheetHelper.isDefaultServiceName(etName.text)) {
                        etName.text = PolicySettingBottomSheetHelper.defaultNameForType(selected.code)
                    }
                    etName.textInputLayout.placeholderText = null
                    etPrice.text = ""
                    etPrice.setError(null)
                    bindRateKindsForCurrentType(resetToDefault = true)
                }

                actvKind.setOnItemClickListener { _, _, position, _ ->
                    val allowedKinds = PolicySettingBottomSheetHelper.allowedRateKindsForType(holder.typeCode)
                    val selected = allowedKinds.getOrNull(position) ?: return@setOnItemClickListener
                    holder.rateKindCode = selected.code
                    holder.billingUnitCode = PolicySettingBottomSheetHelper.defaultBillingUnitFor(
                        holder.typeCode,
                        selected.code
                    )
                    updateOtherUnitVisibility()
                    updatePriceDecorations()
                }

                actvUnit.setOnItemClickListener { _, _, position, _ ->
                    val selected = PolicySettingBottomSheetHelper.OTHER_FLEX_UNITS.getOrNull(position)
                        ?: return@setOnItemClickListener
                    holder.billingUnitCode = selected.code
                    updatePriceDecorations()
                }

                btnRemove.setOnClickListener {
                    holders.remove(holder)
                    container.removeView(blockView)
                    refreshOptionalEmptyState()
                }
            }
        }

        holders.add(holder)
        container.addView(blockView)
    }

    private fun styleSegmentButton(view: TextView, selected: Boolean) {
        if (selected) {
            view.setBackgroundResource(R.drawable.bg_pill_white)
            view.setTextColor(android.graphics.Color.parseColor("#3978E8"))
            view.typeface = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_semibold)
        } else {
            view.background = null
            view.setTextColor(ContextCompat.getColor(this, CoreUiR.color.rentify_text_secondary))
            view.typeface = ResourcesCompat.getFont(this, CoreUiR.font.be_vietnam_pro_medium)
        }
    }

    private fun formatTierStepsSummary(steps: List<RateTierStepDto>?, billingUnit: String): String {
        if (steps.isNullOrEmpty()) return "Biểu giá bậc thang đã cấu hình sẵn"
        val unitLabel = PolicySettingBottomSheetHelper.unitLabelFor(billingUnit)
        return steps.joinToString("\n") { step ->
            val range = if (step.to != null) "Từ ${step.from} đến ${step.to} $unitLabel" else "Từ ${step.from} $unitLabel trở lên"
            val price = step.price.toDoubleOrNull()?.toLong()?.let { MoneyInputHelper.formatThousands(it) } ?: step.price
            "$range: $price đ/$unitLabel"
        }
    }

    private fun saveAndReturn() {
        val collected = mutableListOf<RateItemDto>()
        var firstErrorView: View? = null

        for (h in holders) {
            if (h.preservedTieredItem != null) {
                collected.add(h.preservedTieredItem)
                continue
            }

            val name = h.etName.text.trim()
            if (name.isEmpty()) {
                h.etName.setError("Nhập tên dịch vụ")
                if (firstErrorView == null) firstErrorView = h.etName
            } else {
                h.etName.setError(null)
            }

            if (h.typeCode == "electricity" && h.rateKindCode == "tiered") {
                val collectedSteps = mutableListOf<RateTierStepDto>()
                var prevTo = -1
                var tierHasError = false
                h.tierHolders.forEachIndexed { index, tier ->
                    val isLast = index == h.tierHolders.lastIndex
                    val fromVal = tier.etFrom.text.trim().toIntOrNull()
                    val toRaw = tier.etTo.text.trim()
                    val toVal = if (toRaw.isEmpty()) null else toRaw.toIntOrNull()

                    if (fromVal == null || fromVal < 0 || (index > 0 && fromVal <= prevTo)) {
                        tier.etFrom.setError("Không hợp lệ")
                        if (firstErrorView == null) firstErrorView = tier.etFrom
                        tierHasError = true
                    } else {
                        tier.etFrom.setError(null)
                    }

                    val isToInvalid = if (!isLast) {
                        toVal == null || (fromVal != null && toVal <= fromVal)
                    } else {
                        toRaw.isNotEmpty() && (toVal == null || (fromVal != null && toVal <= fromVal))
                    }
                    if (isToInvalid) {
                        tier.etTo.setError(if (isLast) "Phải > Từ" else "Nhập Đến > Từ")
                        if (firstErrorView == null) firstErrorView = tier.etTo
                        tierHasError = true
                    } else {
                        tier.etTo.setError(null)
                    }

                    val tierPriceLong = tier.etPrice.text.filter { it.isDigit() }.toLongOrNull()
                    if (tierPriceLong == null || tierPriceLong < 0L) {
                        tier.etPrice.setError("Nhập đơn giá hợp lệ")
                        if (firstErrorView == null) firstErrorView = tier.etPrice
                        tierHasError = true
                    } else {
                        tier.etPrice.setError(null)
                    }

                    if (toVal != null) prevTo = toVal
                    if (!tierHasError && fromVal != null && tierPriceLong != null) {
                        collectedSteps.add(
                            RateTierStepDto(
                                from = fromVal,
                                to = toVal,
                                price = tierPriceLong.toString()
                            )
                        )
                    }
                }

                if (firstErrorView == null && !tierHasError) {
                    collected.add(
                        RateItemDto(
                            type = h.typeCode,
                            name = name,
                            rateKind = "tiered",
                            unitPrice = null,
                            steps = collectedSteps,
                            billingUnit = "kwh"
                        )
                    )
                }
            } else {
                val priceDigits = h.etPrice.text.filter { it.isDigit() }
                val priceLong = priceDigits.toLongOrNull()
                if (priceLong == null || priceLong < 0L) {
                    h.etPrice.setError("Nhập đơn giá hợp lệ")
                    if (firstErrorView == null) firstErrorView = h.etPrice
                } else {
                    h.etPrice.setError(null)
                }

                if (firstErrorView == null) {
                    collected.add(
                        RateItemDto(
                            type = h.typeCode,
                            name = name,
                            rateKind = h.rateKindCode,
                            unitPrice = priceLong.toString(),
                            steps = null,
                            billingUnit = h.billingUnitCode
                        )
                    )
                }
            }
        }

        if (firstErrorView != null) {
            val targetView = firstErrorView
            binding.scrollRateContent.post {
                val rect = android.graphics.Rect()
                targetView.getDrawingRect(rect)
                binding.scrollRateContent.offsetDescendantRectToMyCoords(targetView, rect)
                binding.scrollRateContent.smoothScrollTo(0, (rect.top - dp(16)).coerceAtLeast(0))
                targetView.requestFocus()
            }
            showError("Vui lòng nhập đủ thông tin")
            return
        }

        val hasElectricity = collected.any { it.type.equals("electricity", ignoreCase = true) }
        val hasWater = collected.any { it.type.equals("water", ignoreCase = true) }
        if (!hasElectricity || !hasWater) {
            showError("Biểu giá bắt buộc phải có dịch vụ Điện và Nước")
            return
        }

        setResult(
            Activity.RESULT_OK,
            Intent()
                .putExtra(EXTRA_ACTION, ACTION_SAVE)
                .putExtra(EXTRA_RATES_JSON, encodeRatesJson(collected))
        )
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SUBTITLE = "extra_subtitle"
        private const val EXTRA_RATES_JSON = "extra_rates_json"
        private const val EXTRA_CAN_INHERIT_BUILDING = "extra_can_inherit_building"
        private const val EXTRA_ACTION = "extra_action"
        private const val ACTION_SAVE = "save"
        private const val ACTION_INHERIT = "inherit"

        fun newIntent(
            context: Context,
            title: String,
            subtitle: String? = null,
            initialRates: List<RateItemDto>,
            canInheritBuilding: Boolean = false
        ): Intent {
            return Intent(context, RatePolicyActivity::class.java)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_SUBTITLE, subtitle)
                .putExtra(EXTRA_RATES_JSON, encodeRatesJson(initialRates))
                .putExtra(EXTRA_CAN_INHERIT_BUILDING, canInheritBuilding)
        }

        fun parseResult(data: Intent?): Result? {
            data ?: return null
            return when (data.getStringExtra(EXTRA_ACTION)) {
                ACTION_INHERIT -> Result.InheritBuilding
                ACTION_SAVE -> Result.Save(parseRatesJson(data.getStringExtra(EXTRA_RATES_JSON)))
                else -> null
            }
        }

        private fun encodeRatesJson(rates: List<RateItemDto>): String {
            val array = JSONArray()
            rates.forEach { rate ->
                array.put(
                    JSONObject().apply {
                        put("type", rate.type)
                        put("name", rate.name)
                        put("rateKind", rate.rateKind)
                        if (rate.unitPrice != null) {
                            put("unitPrice", rate.unitPrice)
                        }
                        put("billingUnit", rate.billingUnit)
                        rate.steps?.takeIf { it.isNotEmpty() }?.let { tierSteps ->
                            val stepsArray = JSONArray()
                            tierSteps.forEach { step ->
                                stepsArray.put(
                                    JSONObject().apply {
                                        put("from", step.from)
                                        if (step.to != null) put("to", step.to)
                                        put("price", step.price)
                                    }
                                )
                            }
                            put("steps", stepsArray)
                        }
                    }
                )
            }
            return array.toString()
        }

        private fun parseRatesJson(raw: String?): List<RateItemDto> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                buildList<RateItemDto> {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val stepsArray = obj.optJSONArray("steps")
                        val steps = if (stepsArray != null) {
                            buildList<RateTierStepDto> {
                                for (j in 0 until stepsArray.length()) {
                                    val s = stepsArray.getJSONObject(j)
                                    add(
                                        RateTierStepDto(
                                            from = s.optInt("from", 0),
                                            to = if (s.has("to") && !s.isNull("to")) s.optInt("to") else null,
                                            price = s.optString("price", "0")
                                        )
                                    )
                                }
                            }
                        } else {
                            null
                        }
                        add(
                            RateItemDto(
                                type = obj.optString("type", "other"),
                                name = obj.optString("name", ""),
                                rateKind = obj.optString("rateKind", "flat"),
                                unitPrice = if (obj.has("unitPrice") && !obj.isNull("unitPrice")) {
                                    obj.optString("unitPrice")
                                } else {
                                    null
                                },
                                steps = steps,
                                billingUnit = obj.optString("billingUnit", "kwh")
                            )
                        )
                    }
                }
            }.getOrElse { emptyList() }
        }
    }
}
