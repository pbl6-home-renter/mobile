package com.rentify.app.core.ui.component

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import com.rentify.app.core.ui.R
import com.rentify.app.core.ui.databinding.ViewRentifyDropdownFieldBinding
import com.rentify.app.core.ui.util.RentifyDropdownHelper

class RentifyDropdownField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val binding = ViewRentifyDropdownFieldBinding.inflate(LayoutInflater.from(context), this, true)

    val autoComplete: AutoCompleteTextView
        get() = binding.autoComplete

    var text: String
        get() = binding.autoComplete.text?.toString().orEmpty()
        set(value) {
            binding.autoComplete.setText(value, false)
        }

    private val defaultStrokeSelector: ColorStateList? =
        ContextCompat.getColorStateList(context, R.color.sl_textfield_card_stroke)
    private val errorStrokeColor: ColorStateList =
        ColorStateList.valueOf(ContextCompat.getColor(context, R.color.rentify_error))

    init {
        if (attrs != null) {
            val ta = context.obtainStyledAttributes(attrs, R.styleable.RentifyDropdownField, defStyleAttr, 0)
            try {
                binding.autoComplete.hint = ta.getString(R.styleable.RentifyDropdownField_hint)
                if (!ta.getBoolean(R.styleable.RentifyDropdownField_android_enabled, true)) {
                    isEnabled = false
                }
            } finally {
                ta.recycle()
            }
        }

        binding.autoComplete.setDropDownBackgroundResource(R.drawable.bg_dropdown_popup)
        binding.cardContainer.setOnClickListener { showDropDown() }
        binding.autoComplete.setOnClickListener { showDropDown() }
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        binding.autoComplete.isEnabled = enabled
        binding.cardContainer.alpha = if (enabled) 1f else DISABLED_ALPHA
    }

    fun setItems(items: List<String>) {
        RentifyDropdownHelper.attachStyledDropdown(binding.autoComplete, items)
    }

    fun setAdapter(adapter: ArrayAdapter<*>) {
        if (adapter.count <= 5) {
            binding.autoComplete.dropDownHeight = ViewGroup.LayoutParams.WRAP_CONTENT
        }
        binding.autoComplete.setAdapter(adapter)
    }

    fun setText(value: CharSequence, filter: Boolean) {
        binding.autoComplete.setText(value, filter)
    }

    fun setOnItemClickListener(listener: AdapterView.OnItemClickListener) {
        binding.autoComplete.onItemClickListener = AdapterView.OnItemClickListener { parent, view, position, id ->
            setError(null)
            listener.onItemClick(parent, view, position, id)
        }
    }

    fun showDropDown() {
        if (isEnabled) binding.autoComplete.showDropDown()
    }

    fun setError(message: String?) {
        if (!message.isNullOrBlank()) {
            binding.cardContainer.setStrokeColor(errorStrokeColor)
            binding.tvFieldError.text = message
            binding.tvFieldError.visibility = View.VISIBLE
        } else {
            binding.cardContainer.setStrokeColor(defaultStrokeSelector)
            binding.tvFieldError.text = null
            binding.tvFieldError.visibility = View.GONE
        }
    }

    private companion object {
        const val DISABLED_ALPHA = 0.5f
    }
}
