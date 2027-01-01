package dev.decryptic.ui

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.Settings
import android.widget.ImageView
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import dev.decryptic.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Longer than the animation: should its end never be reported, the app still opens. */
private const val LONGEST_MILLIS = 5_000L
private const val FADE_MILLIS = 250

/**
 * Whether the opening animation can play: animated GIFs need Android 9, and it's left out when animations
 * are turned off in the system settings. Otherwise the app opens from the still logo, as it's loaded.
 */
fun canPlayLaunchIntro(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

/**
 * The opening animation, over the whole window: אבא and אימא are written into the logo's grid, then it fades
 * to the app, which is ready underneath. It starts from the same picture, in the same place, as the window
 * background shown while the app loads (launch_background), since that one can't be animated. A tap, or
 * [skip], ends it early.
 */
@RequiresApi(Build.VERSION_CODES.P)
@Composable
fun LaunchIntro(skip: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    var animation by remember { mutableStateOf<AnimatedImageDrawable?>(null) }
    var over by remember { mutableStateOf(false) }
    val leaving = over || skip
    val opacity by animateFloatAsState(if (leaving) 0f else 1f, tween(FADE_MILLIS), label = "intro", finishedListener = { onDone() })

    LaunchedEffect(Unit) {
        val gif = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.resources, R.drawable.launch_intro)) }.getOrNull()
        } as? AnimatedImageDrawable
        if (gif != null) {
            gif.repeatCount = 0
            gif.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                override fun onAnimationEnd(drawable: Drawable?) { over = true }
            })
            animation = gif
            delay(LONGEST_MILLIS)
        }
        over = true
    }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = opacity }
            .background(colorResource(R.color.launch_background))
            .pointerInput(Unit) { detectTapGestures { over = true } }
            .testTag("launchIntro"),
        contentAlignment = Alignment.Center,
    ) {
        val size = Modifier.size(dimensionResource(R.dimen.launch_logo_width), dimensionResource(R.dimen.launch_logo_height))
        val gif = animation
        if (gif == null) {
            Image(painterResource(R.drawable.launch_logo), contentDescription = null, modifier = size)
        } else {
            AndroidView(
                factory = { ImageView(it).apply { setImageDrawable(gif); gif.start() } },
                modifier = size,
            )
        }
    }
}
