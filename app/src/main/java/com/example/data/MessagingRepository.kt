package com.example.data

import android.content.Context
import com.example.R
import com.example.crypto.VaultCryptoManager
import com.example.notifications.PushAvisos
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MessagingRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para sincronizar mensajes.")
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        publicKeyBase64: String,
        fingerprint: String
    ): Result<UserProfile> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().ifBlank { "Lector" }.take(60)
            val safeEmail = email.trim().take(120)
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val existingSnap = userRef.get().await()

            val inviteCode = if (existingSnap.exists()) {
                val existingProfile = existingSnap.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                existingProfile?.inviteCode?.ifBlank { null }
                    ?: VaultCryptoManager.generateInviteCode(uid)
            } else {
                VaultCryptoManager.generateInviteCode(uid)
            }

            if (!existingSnap.exists()) {
                val userPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "inviteCode" to inviteCode,
                    "publicKeyBase64" to publicKeyBase64,
                    "keyFingerprint" to fingerprint,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                userRef.set(userPayload).await()
            } else {
                userRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "email" to safeEmail,
                        "publicKeyBase64" to publicKeyBase64,
                        "keyFingerprint" to fingerprint,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val codeRef = db.collection("invite_codes").document(inviteCode)
            val codeSnap = codeRef.get().await()
            if (!codeSnap.exists()) {
                codeRef.set(
                    mapOf(
                        "ownerId" to uid,
                        "displayName" to safeName,
                        "publicKeyBase64" to publicKeyBase64,
                        "keyFingerprint" to fingerprint,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val owner = codeSnap.getString("ownerId")
                if (owner == uid) {
                    codeRef.update(
                        mapOf(
                            "displayName" to safeName,
                            "publicKeyBase64" to publicKeyBase64,
                            "keyFingerprint" to fingerprint,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            val refreshed = userRef.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = safeName,
                    email = safeEmail,
                    inviteCode = inviteCode,
                    publicKeyBase64 = publicKeyBase64,
                    keyFingerprint = fingerprint
                )
            Result.success(refreshed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val path = "conversations"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String, userId: String): Flow<List<EncryptedMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId)
                .collection("messages")
                .whereArrayContains("memberUids", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        EncryptedMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun openOrCreateSelfVault(profile: UserProfile): Result<Conversation> {
        var docPath = "conversations/self_${profile.userId}"
        return try {
            val uid = requireUserId()
            check(uid == profile.userId) { "Sesión cambiada" }
            val convId = "self_$uid"
            val convRef = db.collection("conversations").document(convId)
            docPath = convRef.path
            val snap = convRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "creatorUid" to uid,
                    "peerUid" to uid,
                    "memberUids" to listOf(uid),
                    "creatorName" to profile.displayName.take(60),
                    "peerName" to "Notas cifradas (Prueba)",
                    "creatorPubKey" to profile.publicKeyBase64,
                    "peerPubKey" to profile.publicKeyBase64,
                    "lastCoverFactId" to "fact_01",
                    "lastSenderUid" to uid,
                    "hasUnreadCover" to false,
                    "hasCustomSalt" to false,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                convRef.set(payload).await()
            }
            val loaded = convRef.get().await()
                .toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("No se pudo abrir la bóveda personal.")
            Result.success(loaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun pairByInviteCode(
        rawCode: String,
        myProfile: UserProfile
    ): Result<PairingResult> {
        val code = rawCode.trim().uppercase()
        var docPath = "invite_codes/$code"
        return try {
            val uid = requireUserId()
            require(code.matches(Regex("^DT-[A-Z0-9]{4,12}$"))) {
                "El código debe tener formato DT-XXXXXX."
            }
            val codeSnap = db.collection("invite_codes").document(code).get().await()
            if (!codeSnap.exists()) {
                return Result.failure(IllegalArgumentException("No encontramos ningún lector con el código $code."))
            }
            val record = codeSnap.toObject(
                InviteCodeRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Código inválido."))

            if (record.ownerId == uid) {
                val self = openOrCreateSelfVault(myProfile).getOrThrow()
                return Result.success(PairingResult(self, "Notas cifradas (Prueba)"))
            }

            val sortedMembers = listOf(uid, record.ownerId).sorted()
            val convId = "${sortedMembers[0]}_${sortedMembers[1]}"
            val convRef = db.collection("conversations").document(convId)
            docPath = convRef.path
            val convSnap = convRef.get().await()

            if (!convSnap.exists()) {
                val payload = mapOf(
                    "creatorUid" to uid,
                    "peerUid" to record.ownerId,
                    "memberUids" to sortedMembers,
                    "creatorName" to myProfile.displayName.take(60),
                    "peerName" to record.displayName.take(60),
                    "creatorPubKey" to myProfile.publicKeyBase64,
                    "peerPubKey" to record.publicKeyBase64,
                    "lastCoverFactId" to "fact_02",
                    "lastSenderUid" to uid,
                    "hasUnreadCover" to false,
                    "hasCustomSalt" to false,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                convRef.set(payload).await()
            } else {
                val existing = convSnap.toObject(Conversation::class.java)
                val pubField = if (existing?.creatorUid == uid) "creatorPubKey" else "peerPubKey"
                val peerPubField = if (existing?.creatorUid == uid) "peerPubKey" else "creatorPubKey"
                val peerNameField = if (existing?.creatorUid == uid) "peerName" else "creatorName"
                convRef.update(
                    mapOf(
                        pubField to myProfile.publicKeyBase64,
                        peerPubField to record.publicKeyBase64,
                        peerNameField to record.displayName.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val loaded = convRef.get().await()
                .toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("No se pudo crear la conversación cifrada.")
            Result.success(PairingResult(loaded, record.displayName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendEncryptedMessage(
        conversation: Conversation,
        ciphertextBase64: String,
        ivBase64: String,
        coverFact: CuriousFact
    ): Result<String> {
        val convRef = db.collection("conversations").document(conversation.id)
        val messageId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val msgRef = convRef.collection("messages").document(messageId)
        return try {
            val uid = requireUserId()
            require(uid in conversation.memberUids) { "No perteneces a esta conversación." }
            require(ciphertextBase64.length in 1..8000) { "Mensaje cifrado excede el tamaño máximo." }

            val msgPayload = mapOf(
                "conversationId" to conversation.id,
                "memberUids" to conversation.memberUids,
                "senderUid" to uid,
                "ciphertextBase64" to ciphertextBase64,
                "ivBase64" to ivBase64,
                "coverFactId" to coverFact.id,
                "coverCategory" to coverFact.category,
                "messageType" to "TEXT",
                "readByPeer" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()

            convRef.update(
                mapOf(
                    "lastCoverFactId" to coverFact.id,
                    "lastSenderUid" to uid,
                    "hasUnreadCover" to true,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Timbre en el celular de la otra persona
            PushAvisos.notifyPeer(conversation.id)

            Result.success(messageId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversation: Conversation): Result<Unit> {
        val convRef = db.collection("conversations").document(conversation.id)
        return try {
            val uid = requireUserId()
            if (uid !in conversation.memberUids) return Result.success(Unit)
            convRef.update(
                mapOf(
                    "hasUnreadCover" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }

    suspend fun markMessageRead(conversationId: String, messageId: String): Result<Unit> {
        val msgRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
        return try {
            requireUserId()
            msgRef.update(mapOf("readByPeer" to true)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteOwnMessage(conversationId: String, messageId: String): Result<Unit> {
        val msgRef = db.collection("conversations").document(conversationId)
            .collection("messages").document(messageId)
        return try {
            requireUserId()
            msgRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun syncConversationCustomSaltFlag(conversationId: String, enabled: Boolean): Result<Unit> {
        val convRef = db.collection("conversations").document(conversationId)
        return try {
            requireUserId()
            convRef.update(
                mapOf(
                    "hasCustomSalt" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, convRef.path)
            Result.failure(e)
        }
    }
}
