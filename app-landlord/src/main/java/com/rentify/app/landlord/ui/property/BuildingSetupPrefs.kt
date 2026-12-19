package com.rentify.app.landlord.ui.property

import android.content.Context
import android.content.SharedPreferences

/**
 * Lưu danh sách tòa nhà đã duyệt đang trong quá trình thiết lập ở phía mobile
 * (do Backend chưa có trường setupCompleted riêng).
 */
object BuildingSetupPrefs {

    private const val PREF_NAME = "building_setup_prefs"
    private const val KEY_IN_SETUP_IDS = "in_setup_building_ids"

    @Volatile
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                }
            }
        }
    }

    fun isNeedSetup(buildingId: String, status: String?, totalRooms: Int): Boolean {
        if (!status.equals("approved", ignoreCase = true)) return false
        if (totalRooms == 0) {
            markInSetup(buildingId)
            return true
        }
        return isInSetup(buildingId)
    }

    fun isInSetup(buildingId: String): Boolean {
        if (buildingId.isBlank()) return false
        val current = prefs?.getStringSet(KEY_IN_SETUP_IDS, emptySet()).orEmpty()
        return buildingId in current
    }

    fun markInSetup(buildingId: String) {
        if (buildingId.isBlank()) return
        val store = prefs ?: return
        val current = store.getStringSet(KEY_IN_SETUP_IDS, emptySet()).orEmpty()
        if (buildingId in current) return
        val updated = HashSet(current).apply { add(buildingId) }
        store.edit().putStringSet(KEY_IN_SETUP_IDS, updated).apply()
    }

    fun markSetupCompleted(buildingId: String) {
        if (buildingId.isBlank()) return
        val store = prefs ?: return
        val current = store.getStringSet(KEY_IN_SETUP_IDS, emptySet()).orEmpty()
        if (buildingId !in current) return
        val updated = HashSet(current).apply { remove(buildingId) }
        store.edit().putStringSet(KEY_IN_SETUP_IDS, updated).apply()
    }
}
