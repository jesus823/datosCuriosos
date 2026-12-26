package com.example.updates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

sealed interface UpdateCheckResult {
    data object Idle : UpdateCheckResult
    data object Checking : UpdateCheckResult
    data class UpToDate(val currentVersion: String, val remoteVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val currentVersion: String,
        val remoteVersion: String,
        val releaseNotes: String,
        val releaseUrl: String,
        val apkDownloadUrl: String?
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {
    const val FIXED_REPO_SLUG = "jesus823/datosCuriosos"
    private val repoPattern = Regex("^[A-Za-z0-9_.-]{1,64}/[A-Za-z0-9_.-]{1,100}$")
    private const val TIMEOUT_MS = 8000
    private const val MAX_RESPONSE_BYTES = 65_536

    suspend fun checkLatestRelease(
        currentVersionName: String,
        repoSlug: String = FIXED_REPO_SLUG
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").removeSuffix("/").removeSuffix(".git")
        if (!repoPattern.matches(cleanSlug)) {
            return@withContext UpdateCheckResult.Error(
                "Ingresa el repositorio en formato usuario/repositorio (sin enlaces)."
            )
        }

        val parts = cleanSlug.split("/")
        val apiUrl = "https://api.github.com/repos/${parts[0]}/${parts[1]}/releases/latest"

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "DatoDia-Android/$currentVersionName")
            }

            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val body = readBoundedUtf8(connection)
                    parseReleaseJson(body, currentVersionName)
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    checkMainBranchVersion(parts[0], parts[1], currentVersionName)
                }
                403, 429 -> {
                    UpdateCheckResult.Error(
                        "Límite temporal de consultas de GitHub alcanzado. Intenta en unos minutos."
                    )
                }
                else -> {
                    UpdateCheckResult.Error("GitHub respondió con código $code al buscar actualizaciones.")
                }
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error("No pudimos conectar con GitHub. Revisa tu conexión a internet.")
        } finally {
            connection?.disconnect()
        }
    }

    private fun checkMainBranchVersion(
        owner: String,
        repo: String,
        currentVersionName: String
    ): UpdateCheckResult {
        val rawUrl = "https://raw.githubusercontent.com/$owner/$repo/main/app/build.gradle.kts"
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DatoDia-Android/$currentVersionName")
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val gradleContent = readBoundedUtf8(connection)
                val remoteRaw = Regex("""versionName\s*=\s*"([^"]+)"""")
                    .find(gradleContent)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.trim()
                val remoteVersion = normalizeVersion(remoteRaw.orEmpty())
                val localVersion = normalizeVersion(currentVersionName)
                if (remoteVersion.isBlank()) {
                    UpdateCheckResult.Error(
                        "Aún no hay un APK publicado en GitHub Releases."
                    )
                } else if (isRemoteNewer(remoteVersion, localVersion)) {
                    UpdateCheckResult.UpdateAvailable(
                        currentVersion = localVersion,
                        remoteVersion = remoteVersion,
                        releaseNotes = "Hay una nueva versión ($remoteVersion) en GitHub. Abre Releases para ver o descargar el APK cuando termine de compilarse.",
                        releaseUrl = "https://github.com/$owner/$repo/releases",
                        apkDownloadUrl = null
                    )
                } else {
                    UpdateCheckResult.UpToDate(
                        currentVersion = localVersion,
                        remoteVersion = remoteVersion
                    )
                }
            } else {
                UpdateCheckResult.Error(
                    "Aún no hay versiones publicadas en GitHub Releases."
                )
            }
        } catch (_: Exception) {
            UpdateCheckResult.Error(
                "Aún no hay versiones publicadas en GitHub Releases."
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun readBoundedUtf8(connection: HttpURLConnection): String {
        connection.inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > MAX_RESPONSE_BYTES) {
                    throw IllegalStateException("Respuesta demasiado grande")
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    private fun parseReleaseJson(jsonBody: String, currentVersionName: String): UpdateCheckResult {
        val json = JSONObject(jsonBody)
        val rawTag = json.optString("tag_name", "").trim()
        val remoteVersion = normalizeVersion(rawTag)
        if (remoteVersion.isBlank()) {
            return UpdateCheckResult.Error("La última versión publicada no tiene etiqueta válida.")
        }

        val htmlUrl = sanitizeGitHubUrl(json.optString("html_url", ""))
            ?: return UpdateCheckResult.Error("La URL de descarga no pertenece a GitHub.")

        val notes = json.optString("body", "")
            .trim()
            .take(300)
            .ifBlank { "Nueva compilación disponible en GitHub Releases." }

        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    val candidate = sanitizeGitHubUrl(asset.optString("browser_download_url", ""))
                    if (candidate != null) {
                        apkUrl = candidate
                        break
                    }
                }
            }
        }

        return if (isRemoteNewer(remoteVersion, normalizeVersion(currentVersionName))) {
            UpdateCheckResult.UpdateAvailable(
                currentVersion = normalizeVersion(currentVersionName),
                remoteVersion = remoteVersion,
                releaseNotes = notes,
                releaseUrl = htmlUrl,
                apkDownloadUrl = apkUrl
            )
        } else {
            UpdateCheckResult.UpToDate(
                currentVersion = normalizeVersion(currentVersionName),
                remoteVersion = remoteVersion
            )
        }
    }

    fun sanitizeGitHubUrl(rawUrl: String): String? {
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            if (scheme == "https" && (host == "github.com" || host == "www.github.com")) {
                uri.toString()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    internal fun isRemoteNewer(remote: String, local: String): Boolean {
        val remoteParts = remote.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val localParts = local.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }
}
