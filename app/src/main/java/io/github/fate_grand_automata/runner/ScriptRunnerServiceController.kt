package io.github.fate_grand_automata.runner

import android.app.Service
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ServiceScoped
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.di.service.ServiceCoroutineScope
import io.github.fate_grand_automata.prefs.core.PrefsCore
import io.github.fate_grand_automata.scripts.prefs.IPreferences
import io.github.fate_grand_automata.scripts.prefs.wantsMediaProjectionToken
import io.github.fate_grand_automata.shizuku.ShizukuConnection
import io.github.fate_grand_automata.util.DisplayHelper
import io.github.fate_grand_automata.util.ImageLoader
import io.github.fate_grand_automata.util.ScreenOffReceiver
import io.github.fate_grand_automata.util.ScriptMessages
import io.github.fate_grand_automata.util.ScriptState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

@ServiceScoped
class ScriptRunnerServiceController @Inject constructor(
    private val service: Service,
    @param:ApplicationContext private val context: Context,
    private val scriptManager: ScriptManager,
    private val screenshotServiceHolder: ScreenshotServiceHolder,
    private val imageLoader: ImageLoader,
    private val overlay: ScriptRunnerOverlay,
    private val prefs: IPreferences,
    private val prefsCore: PrefsCore,
    private val notification: ScriptRunnerNotification,
    private val displayHelper: DisplayHelper,
    private val messages: ScriptMessages,
    private val messageBox: ScriptRunnerMessageBox,
    private val shizukuConnection: ShizukuConnection,
    @param:ServiceCoroutineScope private val scope: CoroutineScope,
) {
    private val screenOffReceiver = ScreenOffReceiver()

    private val shutdown = RunnerShutdown()

    // Leaving the foreground before releasing the virtual display leaks it on Android 10–13.
    fun onStopRequested(stopService: () -> Unit = {}) {
        shutdown.request(
            serviceJob = scope.coroutineContext.job,
            worker = scriptManager.workerFinished,
            stopScript = scriptManager::stopScript,
            release = {
                // Cancellation may have skipped the normal delayed recording close.
                val stopping = scriptManager.scriptState as? ScriptState.Stopping
                runCatching { stopping?.start?.recording?.close() }
                    .onFailure { Timber.w(it, "Failed to close recording during shutdown") }
                scriptManager.releaseRunResources()
                runCatching { screenshotServiceHolder.close() }
                    .onFailure { Timber.w(it, "Failed to release screen capture") }
                shizukuConnection.disconnect()
                imageLoader.clearImageCache()
            },
            stopService = stopService,
        )
    }

    fun onDestroy() {
        Timber.i("Script runner service destroyed")
        onStopRequested()
        overlay.hide()
        screenOffReceiver.unregister(service)
    }

    fun onCreate() {
        Timber.i("Script runner service created")

        // Only claim the mediaProjection FGS type while we actually hold consent for it,
        // otherwise Android 14+ throws a SecurityException out of Service.onCreate().
        val hasMediaProjectionToken = ScriptRunnerService.mediaProjectionToken != null

        if (!notification.show(withMediaProjection = hasMediaProjectionToken)) {
            // We're not allowed to be a foreground service, and the system kills us within
            // 5s if we stay up without one. Go away quietly instead.
            Timber.e("Stopping the service because it couldn't be promoted to the foreground")
            service.stopSelf()
            return
        }

        screenOffReceiver.register(service) {
            Timber.v("SCREEN OFF")

            scriptManager.onScreenOff().let { success ->
                if (success) {
                    val title = context.getString(R.string.script_paused)
                    val msg = context.getString(R.string.screen_turned_off)
                    messages.notify(msg)

                    scope.launch {
                        messageBox.show(title, msg)
                    }
                }
            }
        }

        val willAskForToken = prefs.wantsMediaProjectionToken && !hasMediaProjectionToken

        if (!willAskForToken) {
            if (shouldDisplayPlayButton()) {
                overlay.show()
            }

            screenshotServiceHolder.prepareScreenshotService()
        }
    }

    fun onScreenConfigChanged() {
        if (shutdown.requested) return
        if (shouldDisplayPlayButton()) {
            overlay.show()
        } else {
            overlay.hide()

            scope.launch(Dispatchers.Main.immediate) {
                val paused = pauseAfterScreenChange(
                    current = { scriptManager.scriptState },
                    overlayVisible = ::shouldDisplayPlayButton,
                    pause = { scriptManager.pause(ScriptManager.PauseAction.Pause, it) },
                )
                if (paused) messages.toast(context.getString(R.string.script_paused))
            }
        }
    }

    private fun shouldDisplayPlayButton(): Boolean {
        val metrics = displayHelper.metrics
        Timber.v(if (metrics.widthPixels >= metrics.heightPixels) "LANDSCAPE" else "PORTRAIT")

        return runnerOrientationAllowed(metrics.widthPixels, metrics.heightPixels, prefsCore.gameAreaMode.get())
    }

    fun onNewMediaProjectionToken() {
        if (shutdown.requested) return
        // We came up without a token, so the service is only running as specialUse. Android 14+
        // wants the mediaProjection type active before getMediaProjection() is called, and now
        // that consent has been granted we're allowed to add it.
        if (!notification.show(withMediaProjection = true)) {
            Timber.e("Stopping the service because the mediaProjection type was rejected")
            service.stopSelf()
            return
        }

        screenshotServiceHolder.prepareScreenshotService()

        if (shouldDisplayPlayButton()) {
            overlay.show()
        }
    }
}

/** Give screen-off priority, without applying a delayed rotation event to a later run or user action. */
internal suspend fun pauseAfterScreenChange(
    current: () -> ScriptState,
    overlayVisible: () -> Boolean,
    pause: (ScriptState.Started) -> Boolean,
    waitForScreenOff: suspend () -> Unit = { delay(1.seconds) },
): Boolean {
    val run = current() as? ScriptState.Started ?: return false
    val exit = run.entryPoint.exitManager
    val epoch = exit.pauseEpoch
    if (!exit.mayTapNow) return false
    waitForScreenOff()
    return current() === run && !overlayVisible() && exit.pauseEpoch == epoch && exit.mayTapNow && pause(run)
}
