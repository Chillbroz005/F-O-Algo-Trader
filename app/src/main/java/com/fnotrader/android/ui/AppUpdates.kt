package com.fnotrader.android.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fnotrader.android.BuildConfig
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class AppRelease(val versionCode: Long, val name: String, val url: String, val size: Long)

class AppUpdates(application: Application) : AndroidViewModel(application) {
    var release by mutableStateOf<AppRelease?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set
    var ready by mutableStateOf<File?>(null)
        private set
    var showPrompt by mutableStateOf(false)
    private var checked = false
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.MINUTES).build()

    fun check(automatic: Boolean = false) {
        if (busy || (automatic && checked)) return
        checked = true
        busy = true
        message = "Checking for updates…"
        viewModelScope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    val repo = BuildConfig.UPDATE_REPOSITORY
                    val request = Request.Builder()
                        .url("https://api.github.com/repos/$repo/releases/latest")
                        .header("Accept", "application/vnd.github+json").build()
                    client.newCall(request).execute().use { response ->
                        if (response.code == 404) return@withContext null
                        check(response.isSuccessful) { "Update service unavailable (${response.code}). Try again later." }
                        val json = JSONObject(response.body?.string() ?: error("Empty release response"))
                        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return@withContext null
                        val assets = json.getJSONArray("assets")
                        (0 until assets.length()).mapNotNull { index ->
                            val asset = assets.getJSONObject(index)
                            val code = Regex("fno-trader-(\\d+)\\.apk").matchEntire(asset.getString("name"))
                                ?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
                            val url = asset.getString("browser_download_url")
                            if (!url.startsWith("https://github.com/$repo/releases/download/")) return@mapNotNull null
                            AppRelease(code, json.optString("tag_name"), url, asset.optLong("size"))
                        }.filter { it.versionCode > BuildConfig.VERSION_CODE }.maxByOrNull { it.versionCode }
                    }
                }
                release = found
                message = if (found == null) "No newer release is available." else "Update ${found.name} is available."
                showPrompt = found != null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Could not check for updates."
            } finally {
                busy = false
            }
        }
    }

    fun download() {
        val update = release ?: return
        if (busy) return
        busy = true
        message = "Downloading update… Keep the app open."
        viewModelScope.launch {
            try {
                ready = withContext(Dispatchers.IO) {
                    val dir = File(getApplication<Application>().cacheDir, "updates").apply { mkdirs() }
                    val file = File(dir, "update.apk")
                    val partial = File(dir, "update.part")
                    try {
                        client.newCall(Request.Builder().url(update.url).build()).execute().use { response ->
                            check(response.isSuccessful) { "Download failed (${response.code})." }
                            val body = response.body ?: error("Empty update download")
                            body.byteStream().use { source -> partial.outputStream().use { source.copyTo(it) } }
                        }
                        check(update.size > 0 && partial.length() == update.size) { "Incomplete update download. Try again." }
                        verifyApk(partial, update.versionCode)
                        check(!file.exists() || file.delete()) { "Could not replace cached update." }
                        check(partial.renameTo(file)) { "Could not save update." }
                        file
                    } finally {
                        partial.delete()
                    }
                }
                message = "Update ready. Tap Install to continue."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = e.message ?: "Update download failed."
            } finally {
                busy = false
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyApk(file: File, expectedCode: Long) {
        val context = getApplication<Application>()
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val apk = pm.getPackageArchiveInfo(file.path, flags) ?: error("Invalid APK download.")
        check(apk.packageName == context.packageName) { "Update belongs to a different application." }
        val code = if (Build.VERSION.SDK_INT >= 28) apk.longVersionCode else apk.versionCode.toLong()
        check(code == expectedCode && code > BuildConfig.VERSION_CODE) { "Update version does not match the release." }
        val installed = pm.getPackageInfo(context.packageName, flags)
        val incoming = if (Build.VERSION.SDK_INT >= 28) apk.signingInfo?.apkContentsSigners else apk.signatures
        val current = if (Build.VERSION.SDK_INT >= 28) installed.signingInfo?.apkContentsSigners else installed.signatures
        check(!incoming.isNullOrEmpty() && !current.isNullOrEmpty() && incoming.toSet() == current.toSet()) {
            "Update signing key differs from this installation. Ask the publisher for a compatible build."
        }
    }

    fun install(context: Context) {
        val file = ready ?: return
        try {
            if (!context.packageManager.canRequestPackageInstalls()) {
                message = "Allow updates from this app, return here, and tap Install again."
                context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: Exception) {
            message = "Could not open installer: ${e.message}"
        }
    }
}

@Composable
fun UpdatePrompt(updates: AppUpdates = viewModel()) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { updates.check(automatic = true) }
    if (updates.showPrompt) {
        AlertDialog(
            onDismissRequest = { updates.showPrompt = false },
            title = { Text("App update") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(updates.message)
                if (updates.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            } },
            confirmButton = {
                TextButton(enabled = !updates.busy, onClick = {
                    if (updates.ready != null) updates.install(context) else updates.download()
                }) { Text(if (updates.ready != null) "Install" else "Download") }
            },
            dismissButton = { TextButton(onClick = { updates.showPrompt = false }) { Text("Later") } }
        )
    }
}

@Composable
fun UpdateSettings(updates: AppUpdates = viewModel()) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("App updates", style = MaterialTheme.typography.titleMedium)
            Text("Version ${BuildConfig.VERSION_NAME}. Updates are checked automatically when the app opens.")
            if (updates.message.isNotBlank()) Text(updates.message)
            OutlinedButton(enabled = !updates.busy, onClick = {
                if (updates.release != null) updates.showPrompt = true else updates.check()
            }) { Text(if (updates.release != null) "View update" else "Check for updates") }
        }
    }
}
