package dev.decryptic.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.decryptic.R
import dev.decryptic.data.AppLanguage
import dev.decryptic.imaging.Images
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppRoot(vm: AppViewModel, onPickImage: () -> Unit, onBrowseFiles: () -> Unit, onLanguage: (AppLanguage) -> Unit = {}) {
    val stack by vm.stack.collectAsStateWithLifecycle()
    val puzzles by vm.puzzles.collectAsStateWithLifecycle()
    val apiKey by vm.settings.apiKey.collectAsStateWithLifecycle()
    val language by vm.settings.language.collectAsStateWithLifecycle()
    val guideShown by vm.settings.guideShown.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    val puzzle by vm.puzzle.collectAsStateWithLifecycle()
    val solve by vm.solve.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val receive by vm.receive.collectAsStateWithLifecycle()
    val readingClues by vm.readingClues.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current

    BackHandler(enabled = stack.size > 1) { vm.back() }

    LaunchedEffect(message) {
        val m = message ?: return@LaunchedEffect
        // The advice after reading the clues is longer: give it time to be read.
        val long = m == UserMessage.CluesMissing || m == UserMessage.CluesFailed
        snackbar.showSnackbar(context.getString(messageText(m)), duration = if (long) SnackbarDuration.Long else SnackbarDuration.Short)
        vm.dismissMessage()
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            when (stack.last()) {
                Screen.Home -> HomeScreen(
                    puzzles = puzzles,
                    actions = HomeActions(
                        onPickImage = onPickImage,
                        onBrowseFiles = onBrowseFiles,
                        onReceive = { vm.navigate(Screen.Receive) },
                        onSettings = { vm.navigate(Screen.Settings) },
                        onOpen = vm::openPuzzle,
                        onDelete = vm::deletePuzzle,
                        loadTitleImage = { p -> loadImage(vm.titleImageFile(p)) },
                    ),
                )
                Screen.Receive -> {
                    DisposableEffect(Unit) {
                        vm.startReceiving()
                        onDispose { }
                    }
                    ReceiveScreen(receive, onBack = { vm.back() })
                }
                Screen.Crop -> draft?.let { d ->
                    CropScreen(d, busy != null, vm::setCrop, vm::nextCandidate, vm::detectGrid, onBack = { vm.back() })
                }
                Screen.GridEdit -> draft?.let { d ->
                    GridEditScreen(d, vm::toggleBlock, vm::setGridSize, vm::setRightToLeft, vm::confirmGrid, onBack = { vm.back() })
                }
                Screen.Solve -> {
                    val p = puzzle
                    val s = solve
                    if (p != null && s != null) {
                        SolveScreen(
                            puzzle = p,
                            state = s,
                            showGuide = !guideShown,
                            onGuideDismissed = vm::markGuideShown,
                            readingClues = readingClues == p.id,
                            actions = SolveActions(
                                onBack = { vm.back() },
                                onTap = { vm.tapCell(it) },
                                onTapAt = vm::tapCell,
                                onSwitch = vm::switchDirection,
                                onLetter = vm::typeLetter,
                                onBackspace = vm::backspace,
                                onMove = vm::moveCursor,
                                onSelectEntry = vm::selectEntry,
                                onNextEntry = vm::nextEntry,
                                onEditClue = vm::setClue,
                                loadPicture = {
                                    vm.imageFile(p)?.let { f -> withContext(Dispatchers.IO) { Images.decode(f) } }
                                },
                                loadTitleImage = { q -> loadImage(vm.titleImageFile(q)) },
                            ),
                        )
                    }
                }
                Screen.Settings -> SettingsScreen(
                    apiKey = apiKey,
                    language = language,
                    onLanguage = onLanguage,
                    onSaveKey = vm::saveApiKey,
                    onReceive = { vm.navigate(Screen.Receive) },
                    onBack = { vm.back() },
                )
            }

            busy?.let { reason ->
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Surface(shape = MaterialTheme.shapes.large, tonalElevation = 6.dp) {
                        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Text(
                                context.getString(
                                    when (reason) {
                                        BusyReason.LOADING_IMAGE -> R.string.busy_loading
                                        BusyReason.DETECTING -> R.string.busy_detecting
                                        BusyReason.OPENING -> R.string.busy_opening
                                    },
                                ),
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

private suspend fun loadImage(file: File?): ImageBitmap? = file?.let { f ->
    withContext(Dispatchers.IO) { BitmapFactory.decodeFile(f.path)?.asImageBitmap() }
}

private fun messageText(m: UserMessage): Int = when (m) {
    UserMessage.CannotOpenImage -> R.string.msg_cannot_open
    UserMessage.GridUnclear -> R.string.msg_grid_unclear
    UserMessage.GridEmpty -> R.string.msg_grid_empty
    UserMessage.ServerFailed -> R.string.msg_server_failed
    UserMessage.KeySaved -> R.string.msg_key_saved
    UserMessage.NoPicker -> R.string.msg_no_picker
    UserMessage.CluesMissing -> R.string.msg_clues_missing
    UserMessage.CluesFailed -> R.string.msg_clues_failed
}
