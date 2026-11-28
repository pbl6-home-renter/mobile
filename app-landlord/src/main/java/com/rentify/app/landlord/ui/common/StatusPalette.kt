package com.rentify.app.landlord.ui.common

import android.content.Context
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import com.rentify.app.core.ui.R as CoreUiR

object StatusPalette {

    @ColorInt fun successText(context: Context) = color(context, CoreUiR.color.rentify_success)
    @ColorInt fun successBg(context: Context) = color(context, CoreUiR.color.rentify_status_success_bg)
    @ColorInt fun infoText(context: Context) = color(context, CoreUiR.color.rentify_primary)
    @ColorInt fun infoBg(context: Context) = color(context, CoreUiR.color.rentify_card_near_bg)
    @ColorInt fun warningText(context: Context) = color(context, CoreUiR.color.rentify_status_warning_text)
    @ColorInt fun warningBg(context: Context) = color(context, CoreUiR.color.rentify_status_warning_bg)
    @ColorInt fun dangerText(context: Context) = color(context, CoreUiR.color.rentify_error)
    @ColorInt fun dangerBg(context: Context) = color(context, CoreUiR.color.rentify_status_danger_bg)
    @ColorInt fun neutralText(context: Context) = color(context, CoreUiR.color.rentify_text_muted)
    @ColorInt fun neutralBg(context: Context) = color(context, CoreUiR.color.rentify_field_bg)
    @ColorInt fun purpleText(context: Context) = color(context, CoreUiR.color.rentify_status_purple_text)
    @ColorInt fun purpleBg(context: Context) = color(context, CoreUiR.color.rentify_status_purple_bg)
    @ColorInt fun secondaryText(context: Context) = color(context, CoreUiR.color.rentify_text_secondary)

    @ColorInt
    private fun color(context: Context, colorRes: Int): Int = ContextCompat.getColor(context, colorRes)
}
