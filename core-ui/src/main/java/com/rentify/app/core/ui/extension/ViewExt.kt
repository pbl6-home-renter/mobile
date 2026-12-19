package com.rentify.app.core.ui.extension

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.view.inputmethod.InputMethodManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.rentify.app.core.ui.R
import java.lang.ref.WeakReference

fun View.visible() {
    visibility = View.VISIBLE
}

fun View.gone() {
    visibility = View.GONE
}

fun View.invisible() {
    visibility = View.INVISIBLE
}

fun View.showIf(condition: Boolean) {
    visibility = if (condition) View.VISIBLE else View.GONE
}

fun View.setOnSingleClickListener(intervalMs: Long = 600L, onClick: (View) -> Unit) {
    setOnClickListener(object : View.OnClickListener {
        private var lastClickTime: Long = 0L

        override fun onClick(v: View) {
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastClickTime >= intervalMs) {
                lastClickTime = currentTime
                onClick(v)
            }
        }
    })
}

fun Fragment.hideKeyboard() {
    val currentView = activity?.currentFocus ?: view ?: return
    val imm = context?.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.hideSoftInputFromWindow(currentView.windowToken, 0)
}

fun Activity.hideKeyboard() {
    val currentView = currentFocus ?: window.decorView
    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.hideSoftInputFromWindow(currentView.windowToken, 0)
}

fun View.enableClearFocusOnTouchOutside(vararg excludedViews: View) {
    if (excludedViews.isNotEmpty()) {
        setTag(R.id.tag_clear_focus_excluded_views, excludedViews.map { WeakReference(it) })
    }
}

internal fun View.isPointInsideView(rawX: Int, rawY: Int): Boolean {
    if (!isShown) return false
    val location = IntArray(2)
    getLocationOnScreen(location)
    val rect = Rect(location[0], location[1], location[0] + width, location[1] + height)
    return rect.contains(rawX, rawY)
}

internal fun View.isPointInsideExcludedViews(rawX: Int, rawY: Int): Boolean {
    @Suppress("UNCHECKED_CAST")
    val refs = getTag(R.id.tag_clear_focus_excluded_views) as? List<WeakReference<View>> ?: return false
    return refs.any { ref -> ref.get()?.isPointInsideView(rawX, rawY) == true }
}

internal fun View.findEditTextAt(rawX: Int, rawY: Int): EditText? {
    if (!isPointInsideView(rawX, rawY)) return null
    if (this is EditText) return this
    if (this !is ViewGroup) return null
    for (i in childCount - 1 downTo 0) {
        getChildAt(i).findEditTextAt(rawX, rawY)?.let { return it }
    }
    return null
}

internal fun Window.clearFocusOnTouchOutside(ev: MotionEvent) {
    val focused = currentFocus as? EditText ?: return
    val rawX = ev.rawX.toInt()
    val rawY = ev.rawY.toInt()
    val touchedOutside = !focused.isPointInsideView(rawX, rawY) &&
        !focused.isPointInsideExcludedViews(rawX, rawY) &&
        decorView.findEditTextAt(rawX, rawY) == null
    if (touchedOutside) {
        focused.clearFocus()
        WindowCompat.getInsetsController(this, focused).hide(WindowInsetsCompat.Type.ime())
    }
}

fun Dialog.enableClearFocusOnTouchOutside() {
    val dialogWindow = window ?: return
    val original = dialogWindow.callback
    if (original is ClearFocusWindowCallback) return
    dialogWindow.callback = ClearFocusWindowCallback(original, dialogWindow)
}

private class ClearFocusWindowCallback(
    original: Window.Callback,
    private val window: Window
) : Window.Callback by original {
    private val delegate = original

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) window.clearFocusOnTouchOutside(event)
        return delegate.dispatchTouchEvent(event)
    }
}
