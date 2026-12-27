package com.example.notifications

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.example.crypto.VaultCryptoManager
import com.example.data.CuriousFactsCatalog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

object PushAvisos {
    private const val CARTERO = "https://datodia-avisos.rickjeims1106.workers.dev"
    private const val TAG = "PushAvisos"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Este teléfono queda pendiente de los avisos de su usuario. */
    fun subscribe(uid: String) {
        FirebaseMessaging.getInstance().subscribeToTopic("u_$uid")
            .addOnFailureListener { Log.w(TAG, "No se pudo suscribir", it) }
    }

    /** Pide al cartero que avise a la otra persona del chat. */
    fun notifyPeer(conversationId: String) {
        scope.launch {
            try {
                val token = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                    ?: return@launch
                val connection = URL(CARTERO).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "POST"
                    connection.connectTimeout = 10000
                    connection.readTimeout = 10000
                    connection.doOutput = true
                    connection.setRequestProperty("Authorization", "Bearer $token")
                    connection.setRequestProperty("Content-Type", "application/json")
                    val body = JSONObject().put("conversationId", conversationId).toString()
                    connection.outputStream.use { it.write(body.toByteArray()) }
                    Log.d(TAG, "Cartero respondió ${connection.responseCode}")
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo avisar", e)
            }
        }
    }
}

/** Recibe el aviso aunque la app esté cerrada y muestra un «dato curioso». */
class AvisoService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        if (message.data["to"] != uid) return
        val conversationId = message.data["conversationId"] ?: return

        // Con la app abierta ya avisa la propia app
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        if (state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return

        getSharedPreferences("pending_reads_$uid", Context.MODE_PRIVATE)
            .edit().putBoolean(conversationId, true).apply()

        val enabled = runBlocking { VaultCryptoManager(applicationContext).notificationsEnabledFlow.first() }
        if (!enabled) return
        DecoyNotificationHelper.showCuriousFactNotification(this, CuriousFactsCatalog.randomFact())
        DecoyNotificationHelper.scheduleReminder(this)
    }
}
