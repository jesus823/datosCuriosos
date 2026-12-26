package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val inviteCode: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteCodeRecord(
    @DocumentId val code: String = "",
    val ownerId: String = "",
    val displayName: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val creatorUid: String = "",
    val peerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val creatorName: String = "",
    val peerName: String = "",
    val creatorPubKey: String = "",
    val peerPubKey: String = "",
    val lastCoverFactId: String = "fact_01",
    val lastSenderUid: String = "",
    val hasUnreadCover: Boolean = false,
    val hasCustomSalt: Boolean = false,
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun otherName(myUid: String): String = when {
        creatorUid == peerUid -> "Notas cifradas (Prueba)"
        creatorUid == myUid -> peerName
        else -> creatorName
    }

    fun otherUid(myUid: String): String = if (creatorUid == myUid) peerUid else creatorUid

    fun otherPubKey(myUid: String): String = if (creatorUid == myUid) peerPubKey else creatorPubKey

    fun isSelfVault(): Boolean = creatorUid == peerUid
}

@Keep
@IgnoreExtraProperties
data class EncryptedMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val memberUids: List<String> = emptyList(),
    val senderUid: String = "",
    val ciphertextBase64: String = "",
    val ivBase64: String = "",
    val coverFactId: String = "fact_01",
    val coverCategory: String = "Ciencia",
    val messageType: String = "TEXT",
    val readByPeer: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DecryptedMessage(
    val id: String,
    val conversationId: String,
    val senderUid: String,
    val plaintext: String,
    val decryptionOk: Boolean,
    val coverFactId: String,
    val coverCategory: String,
    val readByPeer: Boolean,
    val createdAt: Timestamp?
)

data class PairingResult(
    val conversation: Conversation,
    val peerName: String
)
