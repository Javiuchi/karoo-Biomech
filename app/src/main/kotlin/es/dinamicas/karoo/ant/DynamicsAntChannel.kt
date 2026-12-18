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
    /** Arrancando o esperando al servicio ANT del Karoo. */
    STARTING,

    /** Canal abierto, buscando el medidor. */
    SEARCHING,

    /** Recibiendo páginas del medidor. */
    TRACKING,

    /** Todos los canales ANT+ del Karoo están ocupados. */
    NO_CHANNEL,

    /** No hay servicio ANT en este dispositivo. */
    NO_ANT_SERVICE,

    STOPPED,
}

/**
 * Canal ANT+ de solo recepción, propio de la extensión, para un medidor de potencia (tipo 11, 57 RF,
 * periodo 8182). Entrega cada página de difusión a [onPayload].
 *
 * [deviceNumber] 0 = el primer medidor de potencia que se encuentre; al encontrarlo se informa por
 * [onDeviceFound] para que se recuerde.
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
    @Volatile private var trackingSinceMs = 0L
    @Volatile private var lastDynamicsPageMs = 0L
    @Volatile private var lastPageRequestMs = 0L
    @Volatile private var pageRequestIndex = 0
    @Volatile private var everTracked = false
    @Volatile private var failures = 0
    @Volatile private var searchRests = 0
    @Volatile private var deviceReported = false
    @Volatile private var status = AntLinkStatus.STARTING
    private val opening = AtomicBoolean(false)
    private var watchdog: Job? = null
    private var receiverRegistered = false

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || stopped) return
            antService = AntService(binder)
            scope.launch { open() }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            antService = null
            channel = null
            trackingSinceMs = 0L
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
                    Timber.i("ANT: %d ms sin páginas, se recicla el canal", now - last)
                    lastPageMs = 0L
                    trackingSinceMs = 0L
                    recycle(TRACKED_SEARCH_REST_MS)
                }
                if (channel == null && !opening.get() && antService != null) open()
            }
        }
    }

    fun stop() {
        stopped = true
        watchdog?.cancel()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(providerReceiver) }
            receiverRegistered = false
        }
        val ch = channel
        channel = null
        trackingSinceMs = 0L
        scope.launch {
            release(ch)
            runCatching { context.unbindService(conn) }
        }.invokeOnCompletion { scope.cancel() }
        setStatus(AntLinkStatus.STOPPED)
    }

    private fun setStatus(s: AntLinkStatus) {
        if (status != s) {
            status = s
            if (s == AntLinkStatus.TRACKING) {
                trackingSinceMs = System.currentTimeMillis()
            } else {
                trackingSinceMs = 0L
            }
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
            val provider = antService?.channelProvider ?: throw IllegalStateException("ANT no disponible todavía")
            val ch = provider.acquireChannel(context, PredefinedNetwork.ANT_PLUS)
            if (stopped) {
                release(ch)
                return
            }
            channel = ch
            lastPageMs = 0L
            trackingSinceMs = 0L
            ch.setChannelEventHandler(handlerFor(ch))
            ch.assign(ChannelType.SLAVE_RECEIVE_ONLY)
            delay(CONFIG_STEP_MS)
            ch.setChannelId(ChannelId(deviceNumber, BIKE_POWER_DEVICE_TYPE, 0))
            delay(CONFIG_STEP_MS)
            ch.setRfFrequency(ANT_PLUS_RF)
            delay(CONFIG_STEP_MS)
            ch.setPeriod(BIKE_POWER_PERIOD)
            delay(CONFIG_STEP_MS)
            runCatching { ch.setAdapterWideLibConfig(LibConfig(true, false, false)) }
                .onFailure { Timber.d(it, "ANT: setAdapterWideLibConfig no soportado en este canal") }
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
            Timber.d("ANT: canal abierto para el medidor %d", deviceNumber)
        } catch (e: ChannelNotAvailableException) {
            val dead = channel
            channel = null
            release(dead)
            setStatus(AntLinkStatus.NO_CHANNEL)
            Timber.w("ANT: no hay canales libres")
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
            Timber.w(e, "ANT: fallo al abrir el canal")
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
                MessageFromAntType.BURST_DATA,
                -> {
                    if (type != MessageFromAntType.BROADCAST_DATA) {
                        Timber.d("ANT: mensaje %s recibido", type.name)
                    }
                    failures = 0
                    searchRests = 0
                    everTracked = true
                    val now = System.currentTimeMillis()
                    lastPageMs = now
                    setStatus(AntLinkStatus.TRACKING)

                    val payload = runCatching { BroadcastDataMessage(msg).payload }.getOrNull() ?: return
                    val page = AntPages.pageNumber(payload)
                    if (page == AntPages.RIGHT_FORCE_ANGLE ||
                        page == AntPages.LEFT_FORCE_ANGLE ||
                        page == AntPages.PEDAL_POSITION
                    ) {
                        lastDynamicsPageMs = now
                    }

                    runCatching { onPayload(payload) }.onFailure { Timber.w(it, "ANT: error al procesar página") }

                    if (deviceNumber == 0 && !deviceReported) {
                        deviceReported = true
                        scope.launch {
                            runCatching { ch.requestChannelId().channelId.deviceNumber }
                                .onSuccess { dn -> if (dn != 0) onDeviceFound(dn) else deviceReported = false }
                                .onFailure { deviceReported = false }
                        }
                    }

                    maybeRequestDynamicsPages(ch, now)
                }
                MessageFromAntType.CHANNEL_EVENT -> {
                    val code = runCatching { ChannelEventMessage(msg).eventCode }.getOrNull()
                    if (code == EventCode.RX_SEARCH_TIMEOUT) {
                        setStatus(AntLinkStatus.SEARCHING)
                        val rest = if (everTracked) TRACKED_SEARCH_REST_MS
                        else (SEARCH_REST_MS + (searchRests * 500L)).coerceAtMost(MAX_SEARCH_REST_MS)
                        searchRests++
                        recycle(rest)
                    } else if (code != null && code != EventCode.RX_FAIL) {
                        Timber.d("ANT: evento de canal %s", code.name)
                    }
                }
                else -> {
                    if (type != null) Timber.d("ANT: tipo de mensaje %s", type.name)
                }
            }
        }

        override fun onChannelDeath() {
            if (ch !== channel) return
            Timber.w("ANT: el canal ha muerto")
            failures++
            recycle((1_000L * failures).coerceAtMost(MAX_BACKOFF_MS))
        }
    }

    private fun maybeRequestDynamicsPages(ch: AntChannel, now: Long) {
        val sinceTrack = if (trackingSinceMs > 0L) now - trackingSinceMs else 0L
        val sinceDyn = if (lastDynamicsPageMs > 0L) now - lastDynamicsPageMs else Long.MAX_VALUE
        if (sinceTrack < REQUEST_AFTER_TRACKING_MS || sinceDyn < DYNAMICS_FRESH_MS) return
        if (now - lastPageRequestMs < REQUEST_COOLDOWN_MS) return

        lastPageRequestMs = now
        val targetPage = DYNAMIC_REQUEST_PAGES[pageRequestIndex % DYNAMIC_REQUEST_PAGES.size]
        pageRequestIndex++

        val req = byteArrayOf(
            PAGE_REQUEST_DATA_PAGE.toByte(),
            0xFF.toByte(),
            0xFF.toByte(),
            0xFF.toByte(),
            0xFF.toByte(),
            0x80.toByte(),
            targetPage.toByte(),
            0x01.toByte(),
        )
        scope.launch {
            val sent = trySendPageRequest(ch, req)
            Timber.d("ANT: solicitud página 0x%02X -> %b", targetPage, sent)
        }
    }

    private fun trySendPageRequest(ch: AntChannel, payload: ByteArray): Boolean {
        val methods = listOf("sendAcknowledgedData", "sendBroadcastData")
        for (name in methods) {
            val ok = runCatching {
                val method = ch.javaClass.getMethod(name, ByteArray::class.java)
                method.invoke(ch, payload)
                true
            }.getOrDefault(false)
            if (ok) return true
        }
        return false
    }

    private fun recycle(restMs: Long) {
        if (stopped) return
        val dead = channel
        channel = null
        trackingSinceMs = 0L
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

    companion object {
        const val BIKE_POWER_DEVICE_TYPE = 11
        const val ANT_PLUS_RF = 57
        const val BIKE_POWER_PERIOD = 8182
        private const val PAGE_REQUEST_DATA_PAGE = 0x46
        private val DYNAMIC_REQUEST_PAGES = intArrayOf(
            AntPages.RIGHT_FORCE_ANGLE,
            AntPages.LEFT_FORCE_ANGLE,
            AntPages.PEDAL_POSITION,
            AntPages.TORQUE_SMOOTHNESS,
        )
        private const val CONFIG_STEP_MS = 50L
        private const val REBIND_DELAY_MS = 2_000L
        private const val NO_CHANNEL_RETRY_MS = 8_000L
        private const val MAX_BACKOFF_MS = 4_000L
        private const val TRACKED_SEARCH_REST_MS = 4_000L
        private const val SEARCH_REST_MS = 1_500L
        private const val MAX_SEARCH_REST_MS = 4_000L
        private const val WATCHDOG_PERIOD_MS = 3_000L
        private const val SILENCE_TIMEOUT_MS = 25_000L
        private const val REQUEST_AFTER_TRACKING_MS = 4_000L
        private const val DYNAMICS_FRESH_MS = 8_000L
        private const val REQUEST_COOLDOWN_MS = 5_000L
    }
}