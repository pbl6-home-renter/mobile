package com.rentify.app.core.ui.component

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.view.WindowManager
import com.rentify.app.core.ui.R
import com.rentify.app.core.ui.databinding.DialogRentifyNoticeBinding

object RentifyNoticeDialog {

    enum class Type {
        SUCCESS,
        INFO,
        WARNING,
        ERROR
    }

    fun show(
        context: Context,
        title: String,
        message: String,
        type: Type = Type.SUCCESS,
        confirmText: String = "Đã hiểu",
        secondaryText: String? = null,
        cancelable: Boolean = false,
        onSecondary: (() -> Unit)? = null,
        onConfirm: () -> Unit = {}
    ): Dialog {
        val binding = DialogRentifyNoticeBinding.inflate(LayoutInflater.from(context))
        val dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(binding.root)
            setCancelable(cancelable)
            setCanceledOnTouchOutside(cancelable)
        }

        val (badgeBgHex, iconTintHex, iconRes) = when (type) {
            Type.SUCCESS -> Triple("#DCFCE7", "#16A34A", R.drawable.ic_check_circle)
            Type.INFO -> Triple("#EFF6FF", "#2563EB", R.drawable.ic_info)
            Type.WARNING -> Triple("#FFF7ED", "#EA580C", R.drawable.ic_alert_circle)
            Type.ERROR -> Triple("#FEF2F2", "#DC2626", R.drawable.ic_message_error)
        }

        binding.layoutIconBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(badgeBgHex))
        }
        binding.ivStatusIcon.setImageResource(iconRes)
        binding.ivStatusIcon.imageTintList = ColorStateList.valueOf(Color.parseColor(iconTintHex))

        binding.tvNoticeTitle.text = title
        binding.tvNoticeMessage.text = message

        binding.btnNoticeConfirm.text = confirmText
        binding.btnNoticeConfirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }

        if (!secondaryText.isNullOrBlank()) {
            binding.btnNoticeSecondary.visibility = View.VISIBLE
            binding.btnNoticeSecondary.text = secondaryText
            binding.btnNoticeSecondary.setOnClickListener {
                dialog.dismiss()
                onSecondary?.invoke()
            }
        } else {
            binding.btnNoticeSecondary.visibility = View.GONE
        }

        dialog.show()
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val dm = context.resources.displayMetrics
            val maxWidthPx = (360f * dm.density).toInt()
            val targetWidth = (dm.widthPixels * 0.90f).toInt().coerceAtMost(maxWidthPx)
            win.setLayout(targetWidth, WindowManager.LayoutParams.WRAP_CONTENT)
        }
        return dialog
    }
}
