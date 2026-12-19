package com.rentify.app.landlord.data.repository

import com.rentify.app.core.network.adapter.NetworkResult
import com.rentify.app.core.network.dto.ApiListResponse
import com.rentify.app.core.network.dto.ApiSingleResponse
import com.rentify.app.core.network.dto.chat.ConversationCreateRequestDto
import com.rentify.app.core.network.dto.chat.ConversationDetailResponseDto
import com.rentify.app.core.network.dto.chat.ConversationListResponseDto
import com.rentify.app.core.network.dto.chat.ConversationMemberDto
import com.rentify.app.core.network.dto.chat.ConversationMetadataUpdateResponseDto
import com.rentify.app.core.network.dto.chat.MessageListResponseDto
import com.rentify.app.core.network.dto.chat.MessageMarkReadResponseDto
import com.rentify.app.core.network.dto.chat.MessageSearchResponseDto
import com.rentify.app.core.network.dto.chat.MessageSendResponseDto
import com.rentify.app.core.network.dto.user.UserDirectoryResponseDto

interface LandlordChatRepository {
    suspend fun getConversations(
        pageNo: Int = 1,
        pageSize: Int = 50,
        kind: String? = null,
        q: String? = null
    ): NetworkResult<ApiListResponse<ConversationListResponseDto>>

    suspend fun findContextConversation(
        contextType: String,
        contextId: String
    ): NetworkResult<ApiListResponse<ConversationListResponseDto>>

    suspend fun createConversation(
        request: ConversationCreateRequestDto
    ): NetworkResult<ApiSingleResponse<ConversationDetailResponseDto>>

    suspend fun getConversationDetail(
        conversationId: String
    ): NetworkResult<ApiSingleResponse<ConversationDetailResponseDto>>

    suspend fun updateConversationMetadata(
        conversationId: String,
        title: String?,
        avatarMediaId: String? = null
    ): NetworkResult<ApiSingleResponse<ConversationMetadataUpdateResponseDto>>

    suspend fun getConversationMembers(
        conversationId: String
    ): NetworkResult<ApiSingleResponse<List<ConversationMemberDto>>>

    suspend fun addConversationMembers(
        conversationId: String,
        userIds: List<String>
    ): NetworkResult<ApiSingleResponse<List<ConversationMemberDto>>>

    suspend fun removeConversationMember(
        conversationId: String,
        userId: String
    ): NetworkResult<ApiSingleResponse<Any?>>

    suspend fun updateMemberRole(
        conversationId: String,
        userId: String,
        role: String
    ): NetworkResult<ApiSingleResponse<Any?>>

    suspend fun leaveConversation(
        conversationId: String
    ): NetworkResult<ApiSingleResponse<Any?>>

    suspend fun getUsersDirectory(
        q: String? = null,
        pageNo: Int = 1,
        pageSize: Int = 30
    ): NetworkResult<ApiListResponse<UserDirectoryResponseDto>>

    suspend fun getMessages(
        conversationId: String,
        cursor: String? = null,
        pageSize: Int = 30,
        maxSequence: String? = null
    ): NetworkResult<ApiListResponse<MessageListResponseDto>>

    suspend fun searchMessages(
        conversationId: String,
        q: String,
        cursor: String? = null,
        pageSize: Int = 20
    ): NetworkResult<ApiListResponse<MessageSearchResponseDto>>

    suspend fun sendMessage(
        conversationId: String,
        content: String,
        type: String = "text",
        clientMessageId: String,
        mediaId: String? = null,
        replyToMessageId: String? = null
    ): NetworkResult<ApiSingleResponse<MessageSendResponseDto>>

    suspend fun sendBotReminder(
        conversationId: String,
        templateType: String,
        resourceId: String,
        clientMessageId: String
    ): NetworkResult<ApiSingleResponse<Any?>>

    suspend fun markMessagesAsRead(
        conversationId: String,
        lastReadSequence: String
    ): NetworkResult<ApiSingleResponse<MessageMarkReadResponseDto>>
}

