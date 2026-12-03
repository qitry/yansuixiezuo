package com.yansui.writer

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.yansui.writer.data.AppThemeModePreference
import com.yansui.writer.data.CustomFontSlot
import com.yansui.writer.data.CrashLogStore
import com.yansui.writer.data.CustomFontStore
import com.yansui.writer.data.PreferencesRepository
import com.yansui.writer.data.ReaderThemePreference
import com.yansui.writer.data.UserPreferences
import com.yansui.writer.file.DocumentSource
import com.yansui.writer.file.ExternalFileCache
import com.yansui.writer.file.tryTakePersistablePermission
import com.yansui.writer.ui.MarkReaderApp
import com.yansui.writer.ui.theme.AppTheme
import com.yansui.writer.ui.theme.MarkReaderTheme
import com.yansui.writer.ui.theme.resolveReadingFontFamily
import com.yansui.writer.webview.EditorHostHolder
import com.yansui.writer.webview.LocalEditorHostHolder
import com.yansui.writer.webview.LocalReaderHostHolder
import com.yansui.writer.webview.ReaderHostHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    private var externalUri by mutableStateOf<String?>(null)
    private var externalUriNonce by mutableLongStateOf(0L)
    private var launchedExternally by mutableStateOf(false)
    private var freshCrash = false

    /**
     * The reader's WebView, held here rather than rebuilt per document.
     *
     * Owned by the Activity because that is the widest scope a WebView can safely have — see
     * [ReaderHostHolder]. It is warmed after the first frame and released in [onDestroy]; a
     * configuration change builds a new one, with the new resources.
     */
    private val readerHost by lazy { ReaderHostHolder(this, lifecycleScope) }
    private val editorHostHolder by lazy { EditorHostHolder(this, lifecycleScope) }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only handle the intent on a fresh launch. After a config change the
        // ViewerViewModel already holds the content; re-running handleIntent would
        // re-read the whole file into ExternalFileCache with nothing to consume it.
        if (savedInstanceState == null) {
            freshCrash = CrashLogStore.takePendingCrash(this)
            if (!freshCrash) handleIntent(intent)
        }
        // After the first frame, not before it. Loading the Chromium provider is main-thread work
        // and there is no reason for someone opening the app to their file list to wait for it.
        // After a crash, skip it: the crash screen must be able to open even when the previous
        // failure happened while the WebView provider was warming up.
        if (!freshCrash) {
            readerHost.warmUp()
            val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            Handler(Looper.getMainLooper()).postDelayed({
                if (!isFinishing && !isDestroyed) {
                    editorHostHolder.warmUp(
                        if (night) ReaderThemePreference.Dark else ReaderThemePreference.Light
                    )
                }
            }, EDITOR_WARM_UP_DELAY_MS)
        }

        setContent {
            val preferences by PreferencesRepository
                .getInstance(applicationContext)
                .preferences
                .collectAsStateWithLifecycle(initialValue = null)
            val current = preferences
            if (current == null) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
            val customReadingFontVersion = remember(current.customReadingFontName) {
                CustomFontStore.fontFile(applicationContext, CustomFontSlot.Reading).lastModified()
            }
            val readingFontFamily = remember(
                current.readingFont,
                current.customReadingFontName,
                customReadingFontVersion
            ) {
                resolveReadingFontFamily(applicationContext, current.readingFont)
            }
            val toursCompleted = current.onboardingCompleted &&
                current.homeTourCompleted &&
                current.editorTourCompleted
            MarkReaderTheme(
                // Onboarding and the coach marks are always drawn on the light scheme; the
                // user's real theme takes over once the tour is over.
                theme = if (toursCompleted) {
                    current.appThemeMode.toAppTheme()
                } else {
                    AppTheme.Light
                },
                readingFontFamily = readingFontFamily
            ) {
                CompositionLocalProvider(
                    LocalReaderHostHolder provides readerHost,
                    LocalEditorHostHolder provides editorHostHolder
                ) {
                    MarkReaderApp(
                        externalUri = externalUri,
                        launchedExternally = launchedExternally,
                        externalUriNonce = externalUriNonce,
                        onboardingCompleted = current.onboardingCompleted,
                        freshCrash = freshCrash
                    )
                }
            }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        ExternalFileCache.clear()
        // The WebView outlives its Activity if nobody says otherwise.
        readerHost.destroy()
        editorHostHolder.destroy()
    }

    private fun handleIntent(intent: Intent?) {
        val action = intent?.action ?: return
        val data: Uri? = resolveIncomingUri(intent)
        if (data == null) {
            if (action == Intent.ACTION_SEND) handleSharedText(intent)
            return
        }

        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_SEND) {
            if (intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
                contentResolver.tryTakePersistablePermission(
                    data,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val uriString = data.toString()
            externalUri = uriString
            externalUriNonce++
            launchedExternally = true

            // Eagerly read the file on a background thread while the Activity holds
            // the intent's URI grant. Downloads-provider URIs (and similar restricted
            // providers) reject reads from ViewModelScope but allow them here because
            // the Activity is the direct recipient of the FLAG_GRANT_READ_URI_PERMISSION
            // grant. The result (or null on failure) is published to ExternalFileCache
            // so ViewerViewModel can consume it instead of re-opening the URI. The
            // deferred is guaranteed to complete — even if this scope is cancelled —
            // so consumers can await it without a timeout.
            val deferred = ExternalFileCache.register(uriString)
            val job = lifecycleScope.launch(Dispatchers.IO) {
                val bytes = try {
                    contentResolver.openInputStream(data)?.use { DocumentSource.readBounded(it) }
                } catch (_: Exception) {
                    null
                }
                deferred.complete(bytes)
            }
            job.invokeOnCompletion {
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }
    }

    /**
     * ACTION_SEND of plain text usually carries EXTRA_TEXT rather than a stream.
     * Persist it to a cache file so the viewer can treat it like any other document.
     */
    private fun handleSharedText(intent: Intent) {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        lifecycleScope.launch(Dispatchers.IO) {
            val file = File(cacheDir, "shared-text.md")
            file.writeText(text)
            val uriString = Uri.fromFile(file).toString()
            ExternalFileCache.register(uriString).complete(text.toByteArray())
            withContext(Dispatchers.Main) {
                externalUri = uriString
                externalUriNonce++
                launchedExternally = true
            }
        }
    }

    private fun resolveIncomingUri(intent: Intent): Uri? {
        intent.data?.let { return it }
        intent.clipData?.let { clip ->
            if (clip.itemCount > 0) {
                return clip.getItemAt(0).uri
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }
}

private const val EDITOR_WARM_UP_DELAY_MS = 700L

private fun AppThemeModePreference.toAppTheme(): AppTheme = when (this) {
    AppThemeModePreference.System -> AppTheme.System
    AppThemeModePreference.Light -> AppTheme.Light
    AppThemeModePreference.Dark -> AppTheme.Dark
}
