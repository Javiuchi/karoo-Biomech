package es.dinamicas.karoo.ant

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.dsi.ant.AntService
import com.dsi.ant.channel.AntChannel
import com.dsi.ant.channel.AntChannelProvider
import com.dsi.ant.channel.ChannelNotAvailableException
import com.dsi.ant.channel.IAntChannelEventHandler
import com.dsi.ant.channel.PredefinedNetwork
import com.dsi.ant.message.ChannelId
import com.dsi.ant.message.ChannelType
import com.dsi.ant.message.EventCode
import com.dsi.ant.message.HighPrioritySearchTimeout
import com.dsi.ant.message.LibConfig
import com.dsi.ant.message.LowPrioritySearchTimeout
import com.dsi.ant.message.fromant.AcknowledgedDataMessage
import com.dsi.ant.message.fromant.BroadcastDataMessage
import com.dsi.ant.message.fromant.ChannelEventMessage
import com.dsi.ant.message.fromant.MessageFromAntType
import com.dsi.ant.message.ipc.AntMessageParcel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

enum class AntLinkStatus {
    STARTING,
    SEARCHING,
    TRACKING,
    NO_CHANNEL,
    NO_ANT_SERVICE,
    STOPPED,
}

/**
 * Canal ANT+ de potencia (perfil Bicycle Power, tipo 11) con activación autónoma de Cycling Dynamics.
 *
 *  - El canal se abre como esclavo BIDIRECCIONAL (antes era solo-recepción). Solo así se pueden enviar
 *    mensajes al pedal, que es lo que hace el Garmin cuando "despierta" las dinámicas.
 *  - Si el pedal no está enviando las páginas E0/E1/E2, la app se las pide siguiendo el procedimiento
 *    del perfil ANT+ (apartado 4.5.2): lee las capacidades del pedal (subpágina 0xFE de la página 0x02)
 *    y le manda activar potencia por fases, posición del ciclista y PCO (+ 8 Hz si lo admite).
 *  - Si una variante no funciona, prueba la siguiente; si funciona, deja de enviar nada.
 *  - Con DEBUG_TOASTS = true muestra en pantalla, cada pocos segundos, qué páginas llegan y qué
 *    responde el pedal. Sirve para ajustar la activación sin adivinar.
 */
class DynamicsAntChannel(
    private val context: Context,
    private val deviceNumber: Int,
    private val onPayload: (ByteArray) -> Unit,
    private val onStatus: (AntLinkStatus) -> Unit,
    private val onDeviceFound: (Int) -> Unit,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var antService: AntService? = null
    @Volatile private var channel: AntChannel? = null
    @Volatile private var stopped = false
    @Volatile private var lastPageMs = 0L
    @Volatile private var everTracked = false
    @Volatile private var failures = 0
    @Volatile private var searchRests = 0
    @Volatile private var deviceReported = false
    @Volatile private var status = AntLinkStatus.STARTING
    private val opening = AtomicBoolean(false)
    private var watchdog: Job? = null
    private var enabler: Job? = null
    private var receiverRegistered = false

    // --- Estado de la activación de dinámicas ---------------------------------------------------
    @Volatile private var capsMask = -1          // capacidades del pedal: bit a 0 = soportado (-1 = sin leer)
    @Volatile private var capsValue = -1         // capacidades del pedal: bit a 0 = activado
    @Volatile private var lastDynamicsMs = 0L    // última página E0/E1/E2 recibida
    @Volatile private var lastPedalingMs = 0L    // última vez que se vio pedaleo
    @Volatile private var pedalingSinceMs = 0L   // inicio del pedaleo actual
    @Volatile private var nextEnableMs = 0L      // no enviar nada antes de este instante
    @Volatile private var enableSteps = 0        // pasos dados desde que engancha el canal
    @Volatile private var askTries = 0           // peticiones de capacidades sin respuesta
    @Volatile private var attempt = 0            // variante de activación en curso (rota 0,1,2)
    @Volatile private var periodFast = false     // true = canal a 8 Hz (4091), false = 4 Hz (8182)
    @Volatile private var txOk = 0
    @Volatile private var txFail = 0

    // --- Diagnóstico ------------------------------------------------------------------------------
    private val pageCounts = IntArray(256)
    @Volatile private var lastCapsText = ""
    @Volatile private var lastPage02Hex = ""
    @Volatile private var lastCmdHex = ""
    @Volatile private var lastErr = ""
    @Volatile private var lastSummaryMs = 0L

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || stopped) return
            antService = AntService(binder)
            scope.launch { open() }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            antService = null
            channel = null
            setStatus(AntLinkStatus.STARTING)
            if (!stopped) scheduleRebind()
        }
    }

    private val providerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            if (intent?.action != AntChannelProvider.ACTION_CHANNEL_PROVIDER_STATE_CHANGED) return
            val free = intent.getIntExtra(AntChannelProvider.NUM_CHANNELS_AVAILABLE, 0)
            if (free > 0 && !stopped && channel == null && !opening.get()) scope.launch { open() }
        }
    }

    fun start() {
        stopped = false
        setStatus(AntLinkStatus.STARTING)
        debugToast("Dinámicas v2: diagnóstico activo")
        runCatching {
            ContextCompat.registerReceiver(
                context,
                providerReceiver,
                IntentFilter(AntChannelProvider.ACTION_CHANNEL_PROVIDER_STATE_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
            receiverRegistered = true
        }
        bindAnt()
        watchdog = scope.launch {
            while (isActive) {
                delay(WATCHDOG_PERIOD_MS)
                if (stopped) break
                val now = System.currentTimeMillis()
                val last = lastPageMs
                if (channel != null && last > 0 && now - last > SILENCE_TIMEOUT_MS) {
                    lastPageMs = 0L
                    recycle(TRACKED_SEARCH_REST_MS)
                }
                if (channel == null && !opening.get() && antService != null) open()
            }
        }
        enabler = scope.launch {
            while (isActive) {
                delay(ENABLE_TICK_MS)
                if (stopped) break
                try {
                    enableTick()
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Timber.w(e, "ANT: error en la activación de dinámicas")
                    lastErr = "tick: ${e.javaClass.simpleName}"
                }
            }
        }
    }

    fun stop() {
        stopped = true
        watchdog?.cancel()
        enabler?.cancel()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(providerReceiver) }
            receiverRegistered = false
        }
        val ch = channel
        channel = null
        scope.launch {
            release(ch)
            runCatching { context.unbindService(conn) }
        }.invokeOnCompletion { scope.cancel() }
        setStatus(AntLinkStatus.STOPPED)
    }

    private fun setStatus(s: AntLinkStatus) {
        if (status != s) {
            status = s
            runCatching { onStatus(s) }
        }
    }

    private fun bindAnt() {
        if (stopped) return
        val ok = runCatching { AntService.bindService(context, conn) }.getOrDefault(false)
        if (!ok) {
            setStatus(AntLinkStatus.NO_ANT_SERVICE)
            scheduleRebind()
        }
    }

    private fun scheduleRebind() {
        scope.launch {
            delay(REBIND_DELAY_MS)
            if (stopped || antService != null) return@launch
            runCatching { context.unbindService(conn) }
            bindAnt()
        }
    }

    private suspend fun open() {
        if (stopped || channel != null || !opening.compareAndSet(false, true)) return
        try {
            val provider = antService?.channelProvider ?: throw IllegalStateException("ANT no disponible")
            val ch = provider.acquireChannel(context, PredefinedNetwork.ANT_PLUS)
            if (stopped) {
                release(ch)
                return
            }
            channel = ch
            lastPageMs = 0L
            resetEnableState()
            ch.setChannelEventHandler(handlerFor(ch))
            // Bidireccional: imprescindible para poder enviar mensajes al pedal (activar dinámicas).
            ch.assign(ChannelType.BIDIRECTIONAL_SLAVE)
            delay(CONFIG_STEP_MS)
            ch.setChannelId(ChannelId(deviceNumber, BIKE_POWER_DEVICE_TYPE, 0))
            delay(CONFIG_STEP_MS)
            ch.setRfFrequency(ANT_PLUS_RF)
            delay(CONFIG_STEP_MS)
            ch.setPeriod(if (periodFast) BIKE_POWER_PERIOD_8HZ else BIKE_POWER_PERIOD)
            delay(CONFIG_STEP_MS)
            runCatching { ch.setAdapterWideLibConfig(LibConfig(true, false, false)) }
            runCatching {
                ch.setSearchTimeout(
                    LowPrioritySearchTimeout.TWENTY_FIVE_SECONDS,
                    HighPrioritySearchTimeout.FIVE_SECONDS,
                )
            }
            if (stopped) {
                channel = null
                release(ch)
                return
            }
            ch.open()
            setStatus(AntLinkStatus.SEARCHING)
        } catch (e: ChannelNotAvailableException) {
            val dead = channel
            channel = null
            release(dead)
            setStatus(AntLinkStatus.NO_CHANNEL)
            Timber.w(e, "ANT: sin canales libres")
            scope.launch {
                delay(NO_CHANNEL_RETRY_MS)
                if (!stopped && channel == null) open()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            val dead = channel
            channel = null
            release(dead)
            throw e
        } catch (e: Throwable) {
            val dead = channel
            channel = null
            release(dead)
            Timber.w(e, "ANT: fallo al abrir canal")
            lastErr = "abrir: ${e.javaClass.simpleName}"
            failures++
            val backoff = (1_000L * failures).coerceAtMost(MAX_BACKOFF_MS)
            scope.launch {
                delay(backoff)
                if (!stopped && channel == null) open()
            }
        } finally {
            opening.set(false)
        }
    }

    private fun handlerFor(ch: AntChannel) = object : IAntChannelEventHandler {
        override fun onReceiveMessage(type: MessageFromAntType?, msg: AntMessageParcel?) {
            if (msg == null || ch !== channel) return
            when (type) {
                MessageFromAntType.BROADCAST_DATA,
                MessageFromAntType.ACKNOWLEDGED_DATA,
                -> {
                    failures = 0
                    searchRests = 0
                    everTracked = true
                    lastPageMs = System.currentTimeMillis()
                    setStatus(AntLinkStatus.TRACKING)

                    val payload = runCatching {
                        if (type == MessageFromAntType.ACKNOWLEDGED_DATA) {
                            AcknowledgedDataMessage(msg).payload
                        } else {
                            BroadcastDataMessage(msg).payload
                        }
                    }.getOrNull() ?: return
                    runCatching { inspectPayload(payload) }
                    runCatching { onPayload(payload) }

                    if (deviceNumber == 0 && !deviceReported) {
                        deviceReported = true
                        scope.launch {
                            runCatching { ch.requestChannelId().channelId.deviceNumber }
                                .onSuccess { dn -> if (dn != 0) onDeviceFound(dn) else deviceReported = false }
                                .onFailure { deviceReported = false }
                        }
                    }
                }
                MessageFromAntType.CHANNEL_EVENT -> {
                    val code = runCatching { ChannelEventMessage(msg).eventCode }.getOrNull()
                    when (code) {
                        EventCode.RX_SEARCH_TIMEOUT -> {
                            setStatus(AntLinkStatus.SEARCHING)
                            val rest = if (everTracked) TRACKED_SEARCH_REST_MS
                            else (SEARCH_REST_MS + (searchRests * 500L)).coerceAtMost(MAX_SEARCH_REST_MS)
                            searchRests++
                            recycle(rest)
                        }
                        EventCode.TRANSFER_TX_COMPLETED -> {
                            txOk++
                            Timber.i("ANT: el pedal confirmó el mensaje enviado")
                            refreshNote("mensaje entregado")
                        }
                        EventCode.TRANSFER_TX_FAILED -> {
                            txFail++
                            Timber.w("ANT: el pedal NO confirmó el mensaje enviado")
                            nextEnableMs = minOf(nextEnableMs, System.currentTimeMillis() + RETRY_AFTER_FAIL_MS)
                            refreshNote("mensaje sin confirmar")
                        }
                        else -> Unit
                    }
                }
                else -> Unit
            }
        }

        override fun onChannelDeath() {
            if (ch !== channel) return
            failures++
            recycle((1_000L * failures).coerceAtMost(MAX_BACKOFF_MS))
        }
    }

    private fun recycle(restMs: Long) {
        if (stopped) return
        val dead = channel
        channel = null
        scope.launch {
            release(dead)
            delay(restMs)
            if (!stopped && channel == null) open()
        }
    }

    private fun release(ch: AntChannel?) {
        if (ch == null) return
        runCatching { ch.close() }
        runCatching { ch.unassign() }
        runCatching { ch.clearChannelEventHandler() }
        runCatching { ch.release() }
    }

    // ================================================================================================
    //  Activación autónoma de Cycling Dynamics (perfil ANT+ Bicycle Power, apartado 4.5.2)
    // ================================================================================================

    private fun resetEnableState() {
        capsMask = -1
        capsValue = -1
        lastDynamicsMs = 0L
        nextEnableMs = 0L
        enableSteps = 0
        askTries = 0
    }

    private fun markPedaling(now: Long) {
        if (pedalingSinceMs == 0L || now - lastPedalingMs > PEDALING_GAP_MS) pedalingSinceMs = now
        lastPedalingMs = now
    }

    /** Mira cada página recibida: pedaleo, páginas de dinámicas y respuesta de capacidades del pedal. */
    private fun inspectPayload(p: ByteArray) {
        if (p.size < 8) return
        val now = System.currentTimeMillis()
        val page = p[0].toInt() and 0xFF
        pageCounts[page]++
        when (page) {
            0x10 -> {
                val cadence = p[3].toInt() and 0xFF
                val power = (p[6].toInt() and 0xFF) or ((p[7].toInt() and 0xFF) shl 8)
                if (cadence in 1..254 || power > 0) markPedaling(now)
            }
            0x12 -> {
                val cadence = p[3].toInt() and 0xFF
                if (cadence in 1..254) markPedaling(now)
            }
            0xE0, 0xE1, 0xE2 -> lastDynamicsMs = now
            0x02 -> {
                lastPage02Hex = hex(p)
                if ((p[1].toInt() and 0xFF) == 0xFE) {
                    capsMask = p[4].toInt() and 0xFF
                    capsValue = p[6].toInt() and 0xFF
                    lastCapsText = String.format("m=%02X v=%02X", capsMask, capsValue)
                    Timber.i("ANT: capacidades del pedal %s", lastCapsText)
                    refreshNote("capacidades recibidas")
                }
            }
            else -> Unit
        }
    }

    private fun bit(v: Int, n: Int): Boolean = ((v shr n) and 1) == 1

    /** El pedal ya declara activadas todas las dinámicas que soporta. */
    private fun capsAlreadyOn(mask: Int, value: Int): Boolean {
        val supported = CD_BITS.filter { !bit(mask, it) }
        return supported.isNotEmpty() && supported.all { !bit(value, it) }
    }

    private fun refreshNote(extra: String) {
        val caps = if (capsMask >= 0) String.format("m=%02X v=%02X", capsMask, capsValue) else "caps ?"
        enableNote = "$extra · $caps · tx $txOk ok/$txFail fallo · ${if (periodFast) "8" else "4"} Hz · intento $attempt"
    }

    private fun hex(b: ByteArray): String = b.joinToString(" ") { String.format("%02X", it.toInt() and 0xFF) }

    private fun sendAcknowledged(ch: AntChannel, data: ByteArray, what: String) {
        lastCmdHex = hex(data)
        runCatching { ch.startSendAcknowledgedData(data) }
            .onSuccess {
                Timber.i("ANT TX %s: %s", what, hex(data))
                refreshNote(what)
            }
            .onFailure {
                Timber.w(it, "ANT TX fallo (%s)", what)
                lastErr = "envío: ${it.javaClass.simpleName}"
                nextEnableMs = minOf(nextEnableMs, System.currentTimeMillis() + RETRY_AFTER_FAIL_MS)
                refreshNote("no se pudo enviar: $what")
            }
    }

    // --- Diagnóstico en pantalla ------------------------------------------------------------------

    private fun debugToast(text: String) {
        if (!DEBUG_TOASTS) return
        mainHandler.post {
            runCatching { Toast.makeText(context.applicationContext, text, Toast.LENGTH_LONG).show() }
        }
    }

    private fun summaryText(): String {
        val sb = StringBuilder()
        sb.append("Dinámicas v2 · ").append(if (periodFast) "8" else "4").append(" Hz · intento ").append(attempt)
        sb.append("\npáginas: ")
        var shown = 0
        for (i in 0..255) {
            if (pageCounts[i] > 0 && shown < 12) {
                sb.append(String.format("%02X:%d ", i, pageCounts[i]))
                shown++
            }
        }
        sb.append("\ncaps: ").append(if (lastCapsText.isEmpty()) "sin respuesta del pedal" else lastCapsText)
        sb.append(" · tx ").append(txOk).append(" ok/").append(txFail).append(" fallo")
        if (lastPage02Hex.isNotEmpty()) sb.append("\n02: ").append(lastPage02Hex)
        if (lastCmdHex.isNotEmpty()) sb.append("\nenviado: ").append(lastCmdHex)
        if (lastErr.isNotEmpty()) sb.append("\nerror: ").append(lastErr)
        return sb.toString()
    }

    /**
     * Se ejecuta cada segundo. Si el canal está enganchado y no llegan páginas E0/E1/E2:
     *  1) pide al pedal sus capacidades;
     *  2) le manda activar las dinámicas (variante 0: estándar con 8 Hz si lo admite; variante 1: solo
     *     dinámicas sin tocar los 8 Hz; variante 2: cambia el periodo del canal 4 Hz <-> 8 Hz, o, si el
     *     pedal no admite 8 Hz, activa solo fases de potencia y posición sin PCO);
     *  3) vuelve a leer las capacidades para comprobar si las aceptó.
     * En cuanto llegan páginas de dinámicas deja de enviar nada.
     */
    private fun enableTick() {
        val ch = channel ?: return
        if (stopped || status != AntLinkStatus.TRACKING) return
        val now = System.currentTimeMillis()

        // Éxito: las dinámicas están llegando.
        if (lastDynamicsMs > 0 && now - lastDynamicsMs < FLOW_FRESH_MS) {
            if (attempt != 0 || enableSteps != 0) {
                refreshNote("dinámicas activas")
                debugToast("Dinámicas recibidas (E0/E1/E2)\n" + summaryText())
            }
            attempt = 0
            enableSteps = 0
            askTries = 0
            return
        }

        if (now - lastSummaryMs > SUMMARY_PERIOD_MS) {
            lastSummaryMs = now
            debugToast(summaryText())
        }

        if (now < nextEnableMs) return
        nextEnableMs = now + if (enableSteps < QUICK_STEPS) STEP_MS else SLOW_STEP_MS
        enableSteps++

        // Paso 1: leer capacidades del pedal.
        val known = capsMask >= 0
        if (!known && askTries < MAX_ASK_TRIES) {
            askTries++
            sendAcknowledged(ch, REQUEST_CAPS, "petición de capacidades")
            return
        }

        // Si el pedal dice que ya las tiene activadas, solo escalamos cuando se pedalea y siguen sin llegar.
        val pedaling = now - lastPedalingMs < PEDALING_FRESH_MS
        if (known && capsAlreadyOn(capsMask, capsValue)) {
            val stuck = pedaling && pedalingSinceMs > 0 && now - pedalingSinceMs > NO_FLOW_ESCALATE_MS
            if (!stuck) {
                refreshNote("pedal con dinámicas activadas, esperando pedaleo")
                return
            }
        }

        // Paso 2: enviar la orden de activación.
        val can8Hz = known && !bit(capsMask, CAP_8HZ)
        val supported = if (known) CD_BITS.filter { !bit(capsMask, it) } else emptyList()
        val variant = attempt % 3
        attempt++

        if (variant == 2 && can8Hz) {
            periodFast = !periodFast
            refreshNote("probando canal a ${if (periodFast) "8" else "4"} Hz")
            recycle(RECYCLE_REST_MS)
            return
        }

        val bits = when {
            variant == 2 && !can8Hz -> listOf(CAP_POWER_PHASE, CAP_RIDER_POSITION)
            supported.isNotEmpty() -> supported
            variant == 1 -> listOf(CAP_POWER_PHASE, CAP_RIDER_POSITION)
            else -> CD_BITS
        }
        val with8Hz = if (known) can8Hz && variant == 0 else variant != 1
        sendAcknowledged(ch, buildSetCommand(with8Hz, bits), "orden de activación v$variant")

        // Paso 3: olvidar lo leído para volver a preguntar y comprobar el resultado.
        capsMask = -1
        capsValue = -1
        askTries = 0
        nextEnableMs = now + VERIFY_DELAY_MS
    }

    companion object {
        const val BIKE_POWER_DEVICE_TYPE = 11
        const val ANT_PLUS_RF = 57
        const val BIKE_POWER_PERIOD = 8182
        const val BIKE_POWER_PERIOD_8HZ = 4091

        /** Pon esto en false cuando ya no quieras ver los avisos de diagnóstico en pantalla. */
        private const val DEBUG_TOASTS = true

        /** Último estado de la activación de dinámicas, por si se quiere mostrar en pantalla o en el log. */
        @Volatile var enableNote: String = ""

        private const val CONFIG_STEP_MS = 50L
        private const val REBIND_DELAY_MS = 2_000L
        private const val NO_CHANNEL_RETRY_MS = 8_000L
        private const val MAX_BACKOFF_MS = 4_000L
        private const val TRACKED_SEARCH_REST_MS = 4_000L
        private const val SEARCH_REST_MS = 1_500L
        private const val MAX_SEARCH_REST_MS = 4_000L
        private const val WATCHDOG_PERIOD_MS = 3_000L
        private const val SILENCE_TIMEOUT_MS = 25_000L

        // Activación de dinámicas
        private const val ENABLE_TICK_MS = 1_000L
        private const val STEP_MS = 2_500L
        private const val SLOW_STEP_MS = 20_000L
        private const val QUICK_STEPS = 12
        private const val MAX_ASK_TRIES = 3
        private const val VERIFY_DELAY_MS = 1_500L
        private const val RETRY_AFTER_FAIL_MS = 700L
        private const val RECYCLE_REST_MS = 500L
        private const val FLOW_FRESH_MS = 5_000L
        private const val PEDALING_FRESH_MS = 3_000L
        private const val PEDALING_GAP_MS = 3_000L
        private const val NO_FLOW_ESCALATE_MS = 10_000L
        private const val SUMMARY_PERIOD_MS = 12_000L

        // Bits de "Advanced Capabilities 2" (perfil Bicycle Power 5.1, tablas 15-14 y 15-15)
        private const val CAP_8HZ = 1
        private const val CAP_POWER_PHASE = 3
        private const val CAP_PCO = 4
        private const val CAP_RIDER_POSITION = 5
        private val CD_BITS = listOf(CAP_POWER_PHASE, CAP_PCO, CAP_RIDER_POSITION)

        private fun bytes(vararg v: Int): ByteArray = ByteArray(v.size) { v[it].toByte() }

        /** Petición (página común 0x46) de la página 0x02, subpágina 0xFE: capacidades avanzadas 2. */
        private val REQUEST_CAPS = bytes(0x46, 0xFF, 0xFF, 0xFE, 0xFF, 0x02, 0x02, 0x01)

        /**
         * Orden "Set Advanced Capabilities 2". Desde el receptor, un bit a 0 en la máscara significa
         * "aplica este bit del valor" y un bit a 0 en el valor significa "activado".
         */
        private fun buildSetCommand(with8Hz: Boolean, bits: List<Int>): ByteArray {
            var m = 0xFF
            if (with8Hz) m = m and (1 shl CAP_8HZ).inv()
            for (b in bits) m = m and (1 shl b).inv()
            m = m and 0xFF
            return bytes(0x02, 0xFE, 0xFF, 0xFF, m, 0xFF, m, 0xFF)
        }
    }
}
