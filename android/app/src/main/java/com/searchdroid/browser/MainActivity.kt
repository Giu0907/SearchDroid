package com.searchdroid.browser

import android.app.PictureInPictureParams
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.searchdroid.browser.model.LookMode
import com.searchdroid.browser.ui.BrowserScreen
import com.searchdroid.browser.ui.BrowserState
import com.searchdroid.browser.ui.SearchTheme

class MainActivity : ComponentActivity() {

    private lateinit var browserState: BrowserState

    private var isDefaultBrowserState by mutableStateOf(false)

    private val defaultBrowserRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val nowDefault = checkIsDefaultBrowser()
        isDefaultBrowserState = nowDefault
        if (::browserState.isInitialized && nowDefault) {
            browserState.statusBanner = "Search is now your default browser"
        }
    }

    private fun checkIsDefaultBrowser(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = getSystemService(RoleManager::class.java)
                roleManager?.isRoleHeld(RoleManager.ROLE_BROWSER) == true
            } else {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
                val res = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                res?.activityInfo?.packageName == packageName
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun requestDefaultBrowser() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER) && !roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                    defaultBrowserRoleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
                    return
                }
            }
            defaultBrowserRoleLauncher.launch(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        } catch (_: Exception) {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
        }
    }

    private var fileUploadCallback: android.webkit.ValueCallback<Array<Uri>>? = null

    private val webFileChooserLauncher = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        fileUploadCallback?.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
        fileUploadCallback = null
    }

    private val importFileLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                val name = resolveDisplayName(uri) ?: uri.lastPathSegment ?: "import.json"
                browserState.importFromFileText(text, name)
            } catch (e: Exception) {
                val err = "Import failed: ${e.message}"
                browserState.statusBanner = err
                browserState.lastTransferMessage = err
            }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private val exportBackupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = browserState.exportBackupJson()
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                browserState.statusBanner = "Backup exported"
                browserState.lastTransferMessage = "Backup exported successfully"
            } catch (e: Exception) {
                val err = "Export failed: ${e.message}"
                browserState.statusBanner = err
                browserState.lastTransferMessage = err
            }
        }
    }

    private val exportBookmarksLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { uri: Uri? ->
        if (uri != null) {
            try {
                val html = browserState.exportBookmarksHtml()
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(html) }
                browserState.statusBanner = "Bookmarks exported"
            } catch (e: Exception) {
                browserState.statusBanner = "Export failed: ${e.message}"
            }
        }
    }

    private val exportHistoryLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = browserState.exportHistoryJson()
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                browserState.statusBanner = "History exported"
            } catch (e: Exception) {
                browserState.statusBanner = "Export failed: ${e.message}"
            }
        }
    }

    private val exportSpacesLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = browserState.exportSpacesJson()
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                browserState.statusBanner = "Spaces exported"
            } catch (e: Exception) {
                browserState.statusBanner = "Export failed: ${e.message}"
            }
        }
    }

    private val exportPasswordsLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            try {
                val csv = browserState.exportPasswordsCsv()
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                browserState.statusBanner = "Passwords exported"
            } catch (e: Exception) {
                browserState.statusBanner = "Export failed: ${e.message}"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        browserState = BrowserState(applicationContext)
        browserState.onOpenFileChooser = { callback ->
            fileUploadCallback?.onReceiveValue(null)
            fileUploadCallback = callback
            webFileChooserLauncher.launch(arrayOf("*/*"))
        }
        val sysNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val initialDark = when (browserState.settings.look) {
            LookMode.SYSTEM -> sysNight
            LookMode.LIGHT -> false
            LookMode.DARK -> true
        }
        val initialStyle = if (initialDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = initialStyle, navigationBarStyle = initialStyle)
        isDefaultBrowserState = checkIsDefaultBrowser()
        handleIntentUrl(intent)

        setContent {
            val sysDark = isSystemInDarkTheme()
            val isDark = when (browserState.settings.look) {
                LookMode.SYSTEM -> sysDark
                LookMode.LIGHT -> false
                LookMode.DARK -> true
            }
            SideEffect {
                val style = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            SearchTheme(lookMode = browserState.settings.look) {
                BrowserScreen(
                    state = browserState,
                    onEnterPiP = { triggerPiP() },
                    onPickImportFile = { importFileLauncher.launch(arrayOf("*/*")) },
                    onExportBackup = { exportBackupLauncher.launch("SearchDroid-Backup.json") },
                    onExportBookmarks = { exportBookmarksLauncher.launch("Search Bookmarks.html") },
                    onExportHistory = { exportHistoryLauncher.launch("History.json") },
                    onExportSpaces = { exportSpacesLauncher.launch("Search Spaces.json") },
                    onExportPasswords = { exportPasswordsLauncher.launch("Search Passwords.csv") },
                    isDefaultBrowser = isDefaultBrowserState,
                    onRequestDefaultBrowser = { requestDefaultBrowser() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        isDefaultBrowserState = checkIsDefaultBrowser()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntentUrl(intent)
    }

    private fun handleIntentUrl(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_PROCESS_TEXT -> {
                val selected = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()
                if (!selected.isNullOrBlank()) {
                    browserState.newTab(url = browserState.resolveUrlOrSearch(selected))
                }
                return
            }
            Intent.ACTION_WEB_SEARCH -> {
                val q = intent.getStringExtra(android.app.SearchManager.QUERY)?.trim()
                if (!q.isNullOrBlank()) {
                    browserState.newTab(url = browserState.resolveUrlOrSearch(q))
                }
                return
            }
        }
        val url = intent.dataString ?: return
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            browserState.newTab(url = url)
        }
    }

    private fun triggerPiP() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }
}
