package io.github.theprismsystem.romnibus.core.jobs

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** Runs the job queue in the background, one pass at a time, for the Android service and the desktop app. */
class JobRunner(
    private val engine: JobEngine,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val running = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = running.asStateFlow()
    private var pass: Job? = null
    private var stopped: Job? = null
    private var onIdle: () -> Unit = {}
    private var startedDuringPass = false

    /**
     * Reconciles, then runs queued jobs until none are left, then calls [onIdle] once. A call
     * while a pass is running starts nothing: the pass runs whatever was queued, and calls this
     * [onIdle] in place of the earlier one.
     */
    @Synchronized
    fun start(onIdle: () -> Unit) {
        this.onIdle = onIdle
        if (pass != null) {
            startedDuringPass = true
            return
        }
        running.value = true
        // A stopped pass may still be inside a step it can't be interrupted in. Reconciling
        // before it ends would clean up and requeue work it's still doing.
        val previous = stopped
        val started =
            scope.launch(dispatcher) {
                previous?.join()
                engine.reconcile()
                do {
                    engine.runQueued()
                } while (goesAgain(coroutineContext.job))
            }
        pass = started
        // A pass that fails outside a step (a journal write on a full disk, say) ends like one
        // that ran out of work, so a later start can begin again. The error goes to the scope.
        started.invokeOnCompletion { cause ->
            if (cause != null && cause !is CancellationException) endAfterFailure(started)
        }
    }

    /**
     * Cancels the pass. It ends at its next suspension point, or after its current step, which
     * stays running in the journal for the next reconcile. A start after this waits for it to end.
     */
    @Synchronized
    fun stop() {
        pass?.let {
            it.cancel()
            stopped = it
        }
        pass = null
        startedDuringPass = false
        running.value = false
    }

    // A start during the pass may have queued a job after runQueued last looked, so the pass goes
    // round again. Otherwise it ends here, under the lock start takes, so a later start begins a
    // new pass. A pass that was stopped while it couldn't be interrupted ends without onIdle.
    private fun goesAgain(self: Job): Boolean {
        var idle: (() -> Unit)? = null
        val again =
            synchronized(this) {
                val again = pass === self && startedDuringPass
                if (again) startedDuringPass = false else idle = end(self)
                again
            }
        idle?.invoke()
        return again
    }

    private fun endAfterFailure(self: Job) {
        synchronized(this) { end(self) }?.invoke()
    }

    /** Ends [self] if it's still the current pass, and returns its onIdle. Call it holding the lock. */
    private fun end(self: Job): (() -> Unit)? {
        if (pass !== self) return null
        pass = null
        startedDuringPass = false
        running.value = false
        return onIdle
    }
}
