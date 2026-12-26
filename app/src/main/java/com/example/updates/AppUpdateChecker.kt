package com.example.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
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
    data class Downloading(
        val remoteVersion: String,
        val progressPercent: Int,
        val downloadedMb: Float,
        val totalMb: Float
    ) : UpdateCheckResult
    data class ReadyToInstall(
        val remoteVersion: String,
        val apkFilePath: String,
        val releaseNotes: String,
        val releaseUrl: String,
        val statusNote: String? = null
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object PermissionRequested : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

object AppUpdateChecker {
    const val FIXED_REPO_SLUG = "jesus823/datosCuriosos"
    private val repoPattern = Regex("^[A-Za-z0-9_.-]{1,64}/[A-Za-z0-9_.-]{1,100}$")
    private val allowedDownloadHosts = setOf(
        "api.github.com",
        "github.com",
        "www.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "codeload.github.com"
    )
    private val zipMagicHeader = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private const val TIMEOUT_MS = 10_000
    private const val DOWNLOAD_TIMEOUT_MS = 30_000
    private const val MAX_RESPONSE_BYTES = 65_536
    private const val MAX_APK_BYTES = 150L * 1024L * 1024L
    private const val MAX_REDIRECTS = 5
    private const val UPDATES_CACHE_DIR = "updates"
    private const val UPDATE_APK_NAME = "update.apk"
    private const val UPDATE_PART_NAME = "update.apk.part"

    suspend fun checkLatestRelease(
        currentVersionName: String,
        repoSlug: String = FIXED_REPO_SLUG
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val cleanSlug = repoSlug.trim().removePrefix("https://github.com/").removeSuffix("/").removeSuffix(".git")
        if (!repoPattern.matches(cleanSlug)) {
            return@withContext UpdateCheckResult.Error(
                "Repositorio de actualizaciones inválido."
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

    fun cleanupCachedUpdates(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, UPDATES_CACHE_DIR)
            if (dir.exists()) {
                dir.listFiles()?.forEach { file ->
                    file.delete()
                }
            }
        }
    }

    suspend fun downloadApkToCache(
        context: Context,
        apkUrl: String,
        currentVersionName: String,
        onProgress: (percent: Int, downloadedMb: Float, totalMb: Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val initialSafe = sanitizeDownloadUrl(apkUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("URL de descarga no válida."))

        val updatesDir = File(context.cacheDir, UPDATES_CACHE_DIR).apply { mkdirs() }
        val targetFile = File(updatesDir, UPDATE_APK_NAME)
        val tempFile = File(updatesDir, UPDATE_PART_NAME)

        // Delete any leftover temp file before starting
        if (tempFile.exists()) tempFile.delete()

        var currentUrl = initialSafe
        var connection: HttpURLConnection? = null
        try {
            var responseCode: Int
            var redirectCount = 0
            while (true) {
                connection?.disconnect()
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = DOWNLOAD_TIMEOUT_MS
                    readTimeout = DOWNLOAD_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "DatoDia-Android/$currentVersionName")
                }
                responseCode = connection.responseCode
                if (responseCode in listOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                        ?: return@withContext Result.failure(IllegalStateException("Redirección sin destino."))
                    val resolved = URI(currentUrl).resolve(location).toString()
                    currentUrl = sanitizeDownloadUrl(resolved)
                        ?: return@withContext Result.failure(SecurityException("Dominio de descarga no autorizado."))
                    redirectCount++
                    if (redirectCount > MAX_REDIRECTS) {
                        return@withContext Result.failure(IllegalStateException("Demasiadas redirecciones al descargar."))
                    }
                    continue
                }
                break
            }

            if (responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(
                    IllegalStateException("No se pudo descargar el APK (HTTP $responseCode).")
                )
            }

            val totalBytes = connection.contentLengthLong
            if (totalBytes > MAX_APK_BYTES) {
                return@withContext Result.failure(
                    IllegalStateException("El archivo de actualización excede el tamaño máximo permitido.")
                )
            }

            var downloadedBytes = 0L
            var lastPercent = -1
            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloadedBytes += read
                        if (downloadedBytes > MAX_APK_BYTES) {
                            throw IllegalStateException("El archivo excede el límite permitido.")
                        }
                        output.write(buffer, 0, read)
                        val percent = if (totalBytes > 0L) {
                            ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        if (percent != lastPercent || totalBytes <= 0L) {
                            lastPercent = percent
                            val dlMb = downloadedBytes / (1024f * 1024f)
                            val totMb = if (totalBytes > 0L) totalBytes / (1024f * 1024f) else 0f
                            onProgress(percent, dlMb, totMb)
                        }
                    }
                }
            }

            // Validation (b): Verify ZIP/APK magic header (0x50 0x4B 0x03 0x04)
            if (!hasValidApkMagicHeader(tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    SecurityException("El archivo descargado no es un APK válido.")
                )
            }

            // Validation (c): Verify packageName matches this app exactly
            if (!hasMatchingPackageName(context, tempFile)) {
                tempFile.delete()
                return@withContext Result.failure(
                    SecurityException("El paquete del APK no coincide con ${context.packageName}.")
                )
            }

            // Replace previous update.apk atomically with the validated update.apk.part
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            Result.success(targetFile)
        } catch (cancel: CancellationException) {
            tempFile.delete()
            throw cancel
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun hasValidApkMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < zipMagicHeader.size) return false
        return try {
            val header = ByteArray(zipMagicHeader.size)
            FileInputStream(file).use { input ->
                val read = input.read(header)
                read == zipMagicHeader.size && header.contentEquals(zipMagicHeader)
            }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun hasMatchingPackageName(context: Context, apkFile: File): Boolean {
        return try {
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            archiveInfo?.packageName == context.packageName
        } catch (_: Exception) {
            false
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) {
            return InstallLaunchResult.Failed("El archivo temporal ya no existe. Descárgalo de nuevo.")
        }
        return try {
            // Verify canonical path is strictly inside cacheDir/updates/
            val updatesDirCanonical = File(context.cacheDir, UPDATES_CACHE_DIR).canonicalPath + File.separator
            val apkCanonical = apkFile.canonicalPath
            if (!apkCanonical.startsWith(updatesDirCanonical)) {
                return InstallLaunchResult.Failed("Ruta de archivo de actualización no autorizada.")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                return InstallLaunchResult.PermissionRequested
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        } catch (_: Exception) {
            InstallLaunchResult.Failed("No pudimos abrir el instalador de Android en este dispositivo.")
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
                        releaseNotes = "Hay una nueva versión ($remoteVersion) en GitHub. Cuando termine de compilarse el Release podrás actualizarla aquí mismo.",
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
                    val candidate = sanitizeDownloadUrl(asset.optString("browser_download_url", ""))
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

    private fun sanitizeDownloadUrl(rawUrl: String): String? {
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            if (scheme == "https" && host in allowedDownloadHosts) {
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
