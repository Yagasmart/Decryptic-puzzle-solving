package dev.decryptic

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.decryptic.data.Settings
import dev.decryptic.ui.AppRoot
import dev.decryptic.ui.AppViewModel
import dev.decryptic.ui.LaunchIntro
import dev.decryptic.ui.canPlayLaunchIntro
import dev.decryptic.ui.theme.DecrypticTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    /** The opening animation is on screen; [introSkipped] once a button was pressed to end it. */
    private var intro by mutableStateOf(false)
    private var introSkipped by mutableStateOf(false)
    private var introKey = KeyEvent.KEYCODE_UNKNOWN

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(vm::importUri)
    }
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::importUri)
    }

    /** The whole app runs in its own language (Hebrew by default), whatever the device language is. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Settings.localized(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The manifest's start-up theme shows the logo while the app starts; from here on, the app's own.
        setTheme(R.style.Theme_Decryptic)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        // Only when the app is opened afresh from its icon: not when it's rebuilt (a language change), and
        // not when a picture was shared to it.
        intro = savedInstanceState == null && intent?.action == Intent.ACTION_MAIN && canPlayLaunchIntro(this)
        val language = Settings.language(this)
        setContent {
            // Pin the direction too: a handled configuration change could otherwise bring the device's back.
            CompositionLocalProvider(LocalLayoutDirection provides if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            DecrypticTheme(isTv = vm.isTv) {
                AppRoot(
                    vm = vm,
                    onPickImage = {
                        launchOrExplain { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    },
                    onBrowseFiles = { launchOrExplain { openDocument.launch(arrayOf("image/*")) } },
                    onLanguage = { lang ->
                        if (lang != language) {
                            vm.setLanguage(lang)
                            recreate()
                        }
                    },
                )
                if (intro && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) LaunchIntro(introSkipped, onDone = { intro = false })
            }
            }
        }
    }

    /**
     * While the opening animation plays, pressing any button (Back too) ends it and does nothing else. Both
     * halves of the press are taken, so the app underneath never sees one. Volume and the like work as usual.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!intro || (event.isSystem && event.keyCode != KeyEvent.KEYCODE_BACK)) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) introKey = event.keyCode
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == introKey) introSkipped = true
        return true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        vm.onStop()
    }

    /** TVs often have no gallery or file picker; tell the user to send the picture from a phone instead. */
    private fun launchOrExplain(launch: () -> Unit) {
        try {
            launch()
        } catch (e: ActivityNotFoundException) {
            vm.showNoPicker()
        }
    }

    /** A picture shared to the app ("Share → Decryptic") or opened with it. */
    private fun handleIntent(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        uri?.let(vm::importUri)
    }
}
