package io.github.sparkcyf.voicesipagent.app

import io.github.sparkcyf.voicesipagent.privileged.IPrivilegedService
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector.State
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList

/** Connects the gateway to its own authorized call-audio process in the same Android user. */
internal class LocalVoiceConnector(private val log: (String) -> Unit) {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val listeners = CopyOnWriteArrayList<(State, IPrivilegedService?) -> Unit>()
    private var subscription: Job? = null

    @Volatile var state = State.SHIZUKU_NOT_RUNNING
        private set
    @Volatile var service: IPrivilegedService? = null
        private set
    @Volatile var detail = "Waiting for the built-in call access service"
        private set

    @Synchronized
    fun start() {
        if (subscription != null) return
        subscription = scope.launch {
            LocalVoiceServiceRegistry.service.collect { refresh() }
        }
        refresh()
    }

    @Synchronized
    fun refresh() {
        if (subscription == null) return
        val connected = LocalVoiceServiceRegistry.service.value
        if (connected == null) publish(State.SHIZUKU_NOT_RUNNING, null, "Waiting for the built-in call access service")
        else publish(State.CONNECTED, connected, "Built-in call access service connected")
    }

    fun stop() {
        synchronized(this) {
            subscription?.cancel()
            subscription = null
            publish(State.STOPPED, null, "Call access service stopped")
        }
        LocalVoiceServiceRegistry.stop()
    }

    fun addListener(listener: (State, IPrivilegedService?) -> Unit) {
        listeners.addIfAbsent(listener)
        listener(state, service)
    }

    private fun publish(next: State, connected: IPrivilegedService?, description: String) {
        if (state == next && service === connected) return
        state = next
        service = connected
        detail = description
        log(description)
        listeners.forEach { it(next, connected) }
    }
}
