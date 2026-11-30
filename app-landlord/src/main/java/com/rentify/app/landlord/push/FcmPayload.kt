package com.rentify.app.landlord.push

import org.json.JSONArray
import org.json.JSONObject

data class FcmPayload(
    val isChat: Boolean,
    val type: String,
    val title: String,
    val body: String,
    val deepLink: String?,
    val data: Map<String, Any?>,
    val notificationId: String?,
    val messageId: String?
) {

    companion object {
        private const val KEY_DATA = "data"
        private const val KEY_TITLE = "title"
        private const val KEY_BODY = "body"
        private const val KEY_TYPE = "type"
        private const val KEY_DEEP_LINK = "deepLink"
        private const val KEY_NOTIFICATION_ID = "notificationId"
        private const val KEY_MESSAGE_ID = "messageId"
        private const val KEY_CONVERSATION_ID = "conversationId"
        private const val KEY_MESSAGE_KEY = "messageKey"
        private const val TYPE_SYSTEM = "system"
        private const val TYPE_CHAT = "chat"

        fun from(raw: Map<String, String>, fallbackTitle: String? = null, fallbackBody: String? = null): FcmPayload? {
            val merged = LinkedHashMap<String, Any?>()
            raw.forEach { (key, value) -> merged[key] = value }
            raw[KEY_DATA]?.let { parseJsonObject(it) }?.let { nested ->
                merged.remove(KEY_DATA)
                nested.forEach { (key, value) -> merged.putIfAbsent(key, value) }
            }

            val conversationId = merged[KEY_CONVERSATION_ID] as? String
            val notificationId = merged[KEY_NOTIFICATION_ID] as? String
            val isChat = conversationId != null && notificationId == null
            val title = (merged[KEY_TITLE] as? String) ?: fallbackTitle.orEmpty()
            val body = (merged[KEY_BODY] as? String) ?: fallbackBody.orEmpty()
            if (!isChat && title.isBlank() && body.isBlank() && merged[KEY_MESSAGE_KEY] == null) return null

            return FcmPayload(
                isChat = isChat,
                type = if (isChat) TYPE_CHAT else (merged[KEY_TYPE] as? String) ?: TYPE_SYSTEM,
                title = title,
                body = body,
                deepLink = merged[KEY_DEEP_LINK] as? String,
                data = merged,
                notificationId = notificationId,
                messageId = merged[KEY_MESSAGE_ID] as? String
            )
        }

        private fun parseJsonObject(text: String): Map<String, Any?>? {
            if (!text.trimStart().startsWith("{")) return null
            return runCatching { jsonToMap(JSONObject(text)) }.getOrNull()
        }

        private fun jsonToMap(json: JSONObject): Map<String, Any?> {
            val result = LinkedHashMap<String, Any?>()
            json.keys().forEach { key -> result[key] = jsonValue(json.get(key)) }
            return result
        }

        private fun jsonValue(value: Any?): Any? = when (value) {
            JSONObject.NULL -> null
            is JSONArray -> (0 until value.length()).map { jsonValue(value.get(it)) }
            is JSONObject -> jsonToMap(value)
            else -> value
        }
    }
}
