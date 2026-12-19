package es.dinamicas.karoo.ant

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.os.IBinder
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
 *  - Canal esclavo BIDIRECCIONAL: permite enviar mensajes al pedal.
 *  - Si no llegan las páginas E0/E1/E2, lee las capacidades del pedal (página 0x02, subpágina 0xFE) y le
 *    manda la orden de activación: dinámicas + paso de 4 Hz a 8 Hz. Las dinámicas solo se transmiten con
 *    el pedal en modo 8 Hz, por eso la orden tiene que apagar el bit de 4 Hz y encender el de 8 Hz.
 *  - Si el pedal ya está configurado y aun así no llegan páginas, prueba (mientras pedaleas) a pedir las
 *    páginas E0/E1/E2 una a una y a cambiar el periodo de escucha del canal entre 4 Hz y 8 Hz.
 *  - En cuanto llegan páginas de dinámicas, deja de enviar nada.
 *  - DynamicsAntChannel.enableNote guarda el último estado (capacidades, RX 0x02, último TX).
 */
class DynamicsAntChannel(
    private val context: Context,
    private val deviceNumber: Int,
    private val onPayload: (ByteArray) -> Unit,
    private val onStatus: (AntLinkStatus) -> Unit,
    private val onDeviceFound: (Int) -> Unit,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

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

    // --- Estado de la activación y diagnóstico -------------------------------------------------
    @Volatile private var capsMask = -1          // bit a 0 = capacidad soportada (-1 = sin leer)
    @Volatile private var capsValue = -1         // bit a 0 = capacidad activada / transmitiendo a esa tasa
    @Volatile private var lastRx02Hex = ""
    @Volatile private var lastTxHex = ""
    @Volatile private var lastDynamicsMs = 0L    // última página E0/E1/E2 recibida
    @Volatile private var lastPedalingMs = 0L    // última vez que se vio pedaleo
    @Volatile private var pedalingSinceMs = 0L   // inicio del pedaleo actual
    @Volatile private var nextEnableMs = 0L      // no enviar nada antes de este instante
    @Volatile private var enableSteps = 0        // pasos dados desde que engancha el canal
    @Volatile private var askTries = 0           // peticiones de capacidades sin respuesta
    @Volatile private var attempt = 0            // variante de orden de activación (rota 0,1,2)
    @Volatile private var stuckStage = 0         // fase del escalado cuando el pedal ya está configurado
    @Volatile private var periodFast = false     // true = escucha a 8 Hz (4091), false = a 4 Hz (8182)
    @Volatile private var txOk = 0
    @Volatile private var txFail = 0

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
            // Bidireccional: imprescindible para poder enviar mensajes al pedal.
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
                            Timber.i("ANT: TX OK (%s)", lastTxHex)
                            refreshNote("tx ok")
                        }
                        EventCode.TRANSFER_TX_FAILED -> {
                            txFail++
                            Timber.w("ANT: TX FAIL (%s)", lastTxHex)
                            nextEnableMs = minOf(nextEnableMs, System.currentTimeMillis() + RETRY_AFTER_FAIL_MS)
                            refreshNote("tx fail")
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
        when (p[0].toInt() and 0xFF) {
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
                val hx = hex(p)
                lastRx02Hex = hx
                Timber.i("ANT RX 0x02: %s", hx)
                if ((p[1].toInt() and 0xFF) == 0xFE) {
                    capsMask = p[4].toInt() and 0xFF
                    capsValue = p[6].toInt() and 0xFF
                    refreshNote("rx02:$hx")
                }
            }
            else -> Unit
        }
    }

    private fun bit(v: Int, n: Int): Boolean = ((v shr n) and 1) == 1

    /**
     * El pedal ya está configurado del todo: transmite a 8 Hz (si lo admite) y tiene activadas todas las
     * dinámicas que soporta. Ojo: con el pedal a 4 Hz las páginas de dinámicas no se transmiten.
     */
    private fun capsAlreadyOn(mask: Int, value: Int): Boolean {
        val cd = CD_BITS.filter { !bit(mask, it) }
        val can8 = !bit(mask, CAP_8HZ)
        if (cd.isEmpty() && !can8) return false
        val cdOn = cd.all { !bit(value, it) }
        val rateOn = !can8 || !bit(value, CAP_8HZ)
        return cdOn && rateOn
    }

    private fun refreshNote(extra: String) {
        val caps = if (capsMask >= 0) String.format("m=%02X v=%02X", capsMask, capsValue) else "caps ?"
        val rx = if (lastRx02Hex.isNotEmpty()) " rx02=[$lastRx02Hex]" else ""
        val tx = if (lastTxHex.isNotEmpty()) " tx=[$lastTxHex]" else ""
        enableNote = "$extra · $caps · $txOk/$txFail · ${if (periodFast) "8" else "4"}Hz · v${attempt % 3}s$stuckStage$rx$tx"
    }

    private fun hex(b: ByteArray): String = b.joinToString(" ") { String.format("%02X", it.toInt() and 0xFF) }

    private fun sendAcknowledged(ch: AntChannel, data: ByteArray, what: String) {
        val hx = hex(data)
        lastTxHex = hx
        runCatching { ch.startSendAcknowledgedData(data) }
            .onSuccess {
                Timber.i("ANT TX %s: %s", what, hx)
                refreshNote(what)
            }
            .onFailure {
                Timber.w(it, "ANT TX fallo (%s)", what)
                nextEnableMs = minOf(nextEnableMs, System.currentTimeMillis() + RETRY_AFTER_FAIL_MS)
                refreshNote("err:$what")
            }
    }

    /**
     * Se ejecuta cada segundo. Con el canal enganchado y sin páginas E0/E1/E2:
     *  - pedal sin configurar -> le manda la orden de activación (4 Hz fuera, 8 Hz dentro, dinámicas dentro)
     *    y vuelve a leer sus capacidades para comprobarlo;
     *  - pedal ya configurado pero sin páginas, y pedaleando -> escalado (pedir E0/E1/E2, cambiar el
     *    periodo de escucha del canal).
     */
    private fun enableTick() {
        val ch = channel ?: return
        if (stopped || status != AntLinkStatus.TRACKING) return
        val now = System.currentTimeMillis()

        // Éxito: las dinámicas están llegando.
        if (lastDynamicsMs > 0 && now - lastDynamicsMs < FLOW_FRESH_MS) {
            if (attempt != 0 || enableSteps != 0 || stuckStage != 0) refreshNote("din ok")
            attempt = 0
            enableSteps = 0
            askTries = 0
            stuckStage = 0
            return
        }
        if (now < nextEnableMs) return
        nextEnableMs = now + if (enableSteps < QUICK_STEPS) STEP_MS else SLOW_STEP_MS
        enableSteps++

        // Paso 1: leer capacidades del pedal.
        val known = capsMask >= 0
        if (!known && askTries < MAX_ASK_TRIES) {
            askTries++
            sendAcknowledged(ch, REQUEST_CAPS, "req02FE")
            return
        }

        // Paso 2: si el pedal ya está configurado, esperar a pedalear y, si siguen sin llegar, escalar.
        if (known && capsAlreadyOn(capsMask, capsValue)) {
            val pedaling = now - lastPedalingMs < PEDALING_FRESH_MS
            val stuck = pedaling && pedalingSinceMs > 0 && now - pedalingSinceMs > NO_FLOW_ESCALATE_MS
            if (!stuck) {
                enableSteps-- // esperar no consume el tramo rápido
                nextEnableMs = now + STEP_MS
                refreshNote("caps ok, esp")
                return
            }
            escalate(ch)
            return
        }

        // Paso 3: enviar la orden de activación y volver a leer capacidades para comprobarla.
        sendActivation(ch, now, known)
    }

    private fun sendActivation(ch: AntChannel, now: Long, known: Boolean) {
        val can8Hz = known && !bit(capsMask, CAP_8HZ)
        val supported = if (known) CD_BITS.filter { !bit(capsMask, it) } else emptyList()
        val variant = attempt % 3
        attempt++

        val cmd = when {
            // El pedal admite 8 Hz.
            known && can8Hz -> when (variant) {
                0 -> buildSetCommand(rate8Hz = true, legacyRate = false, cdBits = supported)
                1 -> buildSetCommand(rate8Hz = true, legacyRate = false, cdBits = emptyList())
                else -> buildSetCommand(rate8Hz = true, legacyRate = true, cdBits = supported)
            }
            // El pedal no admite 8 Hz: solo se pueden activar las dinámicas.
            known -> when (variant) {
                1 -> buildSetCommand(rate8Hz = false, legacyRate = false, cdBits = supported.filter { it != CAP_PCO })
                else -> buildSetCommand(rate8Hz = false, legacyRate = false, cdBits = supported)
            }
            // El pedal no ha contestado a la petición de capacidades: orden a ciegas.
            else -> when (variant) {
                0 -> buildSetCommand(rate8Hz = true, legacyRate = false, cdBits = CD_BITS)
                1 -> buildSetCommand(rate8Hz = true, legacyRate = false, cdBits = emptyList())
                else -> buildSetCommand(
                    rate8Hz = true,
                    legacyRate = true,
                    cdBits = listOf(CAP_POWER_PHASE, CAP_RIDER_POSITION),
                )
            }
        }
        sendAcknowledged(ch, cmd, "set$variant")

        // Olvidar lo leído para volver a preguntar y ver si el pedal aceptó la orden.
        capsMask = -1
        capsValue = -1
        askTries = 0
        nextEnableMs = now + VERIFY_DELAY_MS
    }

    /** El pedal dice estar configurado, se pedalea y no llegan E0/E1/E2: probar otras vías. */
    private fun escalate(ch: AntChannel) {
        val s = stuckStage % 8
        stuckStage++
        when (s) {
            0, 1, 2 -> sendAcknowledged(ch, requestPage(0xE0 + s), "reqE$s")
            3, 7 -> {
                periodFast = !periodFast
                refreshNote("hz:${if (periodFast) "8" else "4"}")
                recycle(RECYCLE_REST_MS)
            }
            else -> sendAcknowledged(ch, requestPage(0xE0 + (s - 4)), "reqE${s - 4}")
        }
    }

    companion object {
        const val BIKE_POWER_DEVICE_TYPE = 11
        const val ANT_PLUS_RF = 57
        const val BIKE_POWER_PERIOD = 8182
        const val BIKE_POWER_PERIOD_8HZ = 4091

        /** Último estado de la activación de dinámicas (capacidades, RX 0x02, último TX). */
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

        // Bits de "Advanced Capabilities 2" (perfil Bicycle Power 5.1)
        private const val CAP_4HZ = 0
        private const val CAP_8HZ = 1
        private const val CAP_POWER_PHASE = 3
        private const val CAP_PCO = 4
        private const val CAP_RIDER_POSITION = 5
        private val CD_BITS = listOf(CAP_POWER_PHASE, CAP_PCO, CAP_RIDER_POSITION)

        private fun bytes(vararg v: Int): ByteArray = ByteArray(v.size) { v[it].toByte() }

        /** Petición (página común 0x46) de la página 0x02, subpágina 0xFE: capacidades avanzadas 2. */
        private val REQUEST_CAPS = bytes(0x46, 0xFF, 0xFF, 0xFE, 0xFF, 0x02, 0x02, 0x01)

        /** Petición (página común 0x46) de una página de datos concreta (E0, E1, E2), 4 repeticiones. */
        private fun requestPage(page: Int): ByteArray = bytes(0x46, 0xFF, 0xFF, 0xFF, 0xFF, 0x04, page, 0x01)

        /**
         * Orden "Set Advanced Capabilities 2" (bytes 4 = máscara, 6 = valor). Desde el receptor, un bit a 0
         * en la máscara significa "aplica este bit del valor", y un bit a 0 en el valor significa "activado".
         *
         *  - rate8Hz: pasa el pedal a 8 Hz. Con legacyRate = false se APLICA además el bit de 4 Hz con valor 1
         *    (4 Hz apagado), que es lo que faltaba: sin eso el pedal veía 4 Hz y 8 Hz a la vez y ignoraba la
         *    orden. Con legacyRate = true solo se toca el bit de 8 Hz (la orden anterior).
         *  - cdBits: dinámicas que se activan (fases de potencia, PCO, posición del ciclista).
         */
        private fun buildSetCommand(rate8Hz: Boolean, legacyRate: Boolean, cdBits: List<Int>): ByteArray {
            var mask = 0xFF
            var value = 0xFF
            if (rate8Hz) {
                mask = mask and (1 shl CAP_8HZ).inv()
                value = value and (1 shl CAP_8HZ).inv()
                if (!legacyRate) {
                    mask = mask and (1 shl CAP_4HZ).inv() // se aplica el bit de 4 Hz; su valor queda en 1 = apagado
                }
            }
            for (b in cdBits) {
                mask = mask and (1 shl b).inv()
                value = value and (1 shl b).inv()
            }
            return bytes(0x02, 0xFE, 0xFF, 0xFF, mask and 0xFF, 0xFF, value and 0xFF, 0xFF)
        }
    }
}
