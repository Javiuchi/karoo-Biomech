package es.dinamicas.karoo.ant

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import com.dsi.ant.AntService
import com.dsi.ant.channel.AntChannel
import com.dsi.ant.channel.Capabilities
import com.dsi.ant.channel.IAntChannelEventHandler
import com.dsi.ant.channel.PredefinedNetwork
import com.dsi.ant.message.ChannelId
import com.dsi.ant.message.ChannelType
import com.dsi.ant.message.ExtendedAssignment
import com.dsi.ant.message.ExtendedData
import com.dsi.ant.message.LibConfig
import com.dsi.ant.message.fromant.BroadcastDataMessage
import com.dsi.ant.message.fromant.MessageFromAntType
import com.dsi.ant.message.ipc.AntMessageParcel
import es.dinamicas.karoo.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber

/** Medidor de potencia ANT+ visto durante la búsqueda. */
data class FoundMeter(
    val deviceNumber: Int,
    val manufacturerId: Int? = null,
    val batteryStatus: Int? = null,
    val sendsDynamics: Boolean = false,
) {
    fun label(spanish: Boolean = true): String {
        val brand = when (manufacturerId) {
            null -> if (spanish) "Medidor de potencia" else "Power meter"
            AntPages.MANUFACTURER_FAVERO -> "Favero Assioma"
            1 -> "Garmin"
            else -> if (spanish) "Fabricante $manufacturerId" else "Manufacturer $manufacturerId"
        }
        val numTag = if (spanish) "nº" else "#"
        return "$brand · $numTag $deviceNumber"
    }

    val label: String
        get() = label(spanish = true)
}

/**
 * Búsqueda de medidores de potencia ANT+: primero intenta escaneo en segundo plano y, si el stack
 * del dispositivo no entrega tramas extendidas, hace fallback a un canal esclavo comodín.
 */
class AntScanner(
    private val context: Context,
    private val onUpdate: (Map<Int, FoundMeter>) -> Unit,
    private val onError: (String) -> Unit,
) {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var antService: AntService? = null
    @Volatile private var channel: AntChannel? = null
    @Volatile private var stopped = false
    @Volatile private var sawAnyBroadcast = false
    @Volatile private var fallbackStarted = false
    private var fallbackJob: Job? = null
    private val found = LinkedHashMap<Int, FoundMeter>()

    private fun isSpanish(): Boolean =
        Prefs.wrapContext(context).resources.configuration.locales[0]?.language == "es"

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder == null || stopped) return
            val service = AntService(binder)
            antService = service
            scope.launch { openBackgroundScan(service) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            antService = null
            channel = null
        }
    }

    fun start() {
        stopped = false
        sawAnyBroadcast = false
        fallbackStarted = false
        val ok = runCatching { AntService.bindService(context, conn) }.getOrDefault(false)
        if (!ok) {
            onError(
                if (isSpanish()) "No se encuentra el servicio ANT del Karoo"
                else "Karoo ANT service not found",
            )
        }
    }

    private suspend fun openBackgroundScan(service: AntService) {
        val ch = try {
            service.channelProvider.acquireChannel(
                context,
                PredefinedNetwork.ANT_PLUS,
                Capabilities().apply { supportBackgroundScanning(true) },
            )
        } catch (e: Throwable) {
            Timber.w(e, "ANT scan: sin canal background, probando esclavo comodín")
            openFallbackSlave(service)
            return
        }
        try {
            ch.setChannelEventHandler(handlerFor(ch, isFallback = false))
            ch.assign(ChannelType.SLAVE_RECEIVE_ONLY, ExtendedAssignment().apply { enableBackgroundScanning() })
            ch.setRfFrequency(DynamicsAntChannel.ANT_PLUS_RF)
            runCatching { ch.setAdapterWideLibConfig(LibConfig(true, false, false)) }
            ch.setChannelId(ChannelId(0, 0, 0))
            if (stopped) {
                release(ch)
                return
            }
            ch.open()
            channel = ch
            scheduleFallbackIfEmpty()
        } catch (e: Throwable) {
            release(ch)
            Timber.w(e, "ANT scan: fallo al abrir background, probando esclavo comodín")
            openFallbackSlave(service)
        }
    }

    private fun scheduleFallbackIfEmpty() {
        fallbackJob?.cancel()
        fallbackJob = scope.launch {
            delay(4_500L)
            if (stopped || sawAnyBroadcast || fallbackStarted) return@launch
            val svc = antService ?: return@launch
            openFallbackSlave(svc)
        }
    }

    private suspend fun openFallbackSlave(service: AntService) {
        if (stopped || fallbackStarted) return
        fallbackStarted = true
        val prev = channel
        channel = null
        release(prev)

        val ch = try {
            service.channelProvider.acquireChannel(context, PredefinedNetwork.ANT_PLUS)
        } catch (e: Throwable) {
            Timber.w(e, "ANT scan fallback: sin canal")
            if (found.isEmpty()) {
                onError(
                    if (isSpanish()) "No hay canales ANT+ libres; inténtalo de nuevo en unos segundos"
                    else "No free ANT+ channels; try again in a few seconds",
                )
            }
            return
        }
        try {
            ch.setChannelEventHandler(handlerFor(ch, isFallback = true))
            ch.assign(ChannelType.SLAVE_RECEIVE_ONLY)
            ch.setRfFrequency(DynamicsAntChannel.ANT_PLUS_RF)
            ch.setPeriod(DynamicsAntChannel.BIKE_POWER_PERIOD)
            runCatching { ch.setAdapterWideLibConfig(LibConfig(true, false, false)) }
            ch.setChannelId(ChannelId(0, DynamicsAntChannel.BIKE_POWER_DEVICE_TYPE, 0))
            if (stopped) {
                release(ch)
                return
            }
            ch.open()
            channel = ch
        } catch (e: Throwable) {
            release(ch)
            Timber.w(e, "ANT scan fallback: fallo al abrir")
            if (found.isEmpty()) {
                onError(
                    if (isSpanish()) "No se pudo iniciar la búsqueda ANT+"
                    else "Could not start ANT+ scan",
                )
            }
        }
    }

    private fun handlerFor(ch: AntChannel, isFallback: Boolean) = object : IAntChannelEventHandler {
        override fun onReceiveMessage(type: MessageFromAntType?, msg: AntMessageParcel?) {
            if (msg == null || type != MessageFromAntType.BROADCAST_DATA || stopped) return
            runCatching {
                val bdm = BroadcastDataMessage(msg)
                val payload = bdm.payload
                val ed = runCatching { ExtendedData(bdm) }.getOrNull()

                val cid = when {
                    ed != null && ed.hasChannelId() -> ed.channelId
                    isFallback -> runCatching { ch.requestChannelId().channelId }.getOrNull()
                    else -> null
                } ?: return@runCatching

                if ((cid.deviceType and 0x7F) != DynamicsAntChannel.BIKE_POWER_DEVICE_TYPE) return@runCatching
                val dn = cid.deviceNumber
                if (dn == 0) return@runCatching

                sawAnyBroadcast = true
                fallbackJob?.cancel()

                synchronized(found) {
                    var m = found[dn] ?: FoundMeter(dn)
                    AntPages.parseManufacturer(payload)?.let { m = m.copy(manufacturerId = it.manufacturerId) }
                    val bat = AntPages.parseBatteryStatus(payload)
                    if (bat != null) {
                        val statusCode = (bat as? Int) ?: runCatching {
                            bat.javaClass.getMethod("getStatus").invoke(bat) as? Int
                        }.getOrNull()
                        if (statusCode != null) m = m.copy(batteryStatus = statusCode)
                    }
                    val page = AntPages.pageNumber(payload)
                    if (
                        page == AntPages.LEFT_FORCE_ANGLE ||
                        page == AntPages.RIGHT_FORCE_ANGLE ||
                        page == AntPages.PEDAL_POSITION ||
                        page == 0xE0 || page == 0xE1 || page == 0xE2
                    ) {
                        m = m.copy(sendsDynamics = true)
                    }
                    if (found[dn] != m) {
                        found[dn] = m
                        onUpdate(HashMap(found))
                    }
                }
            }
        }

        override fun onChannelDeath() {
            if (ch === channel) channel = null
        }
    }

    fun stop() {
        stopped = true
        fallbackJob?.cancel()
        fallbackJob = null
        val ch = channel
        channel = null
        scope.launch {
            release(ch)
            runCatching { context.unbindService(conn) }
        }.invokeOnCompletion { scope.cancel() }
    }

    private fun release(ch: AntChannel?) {
        if (ch == null) return
        runCatching { ch.close() }
        runCatching { ch.unassign() }
        runCatching { ch.clearChannelEventHandler() }
        runCatching { ch.release() }
    }
}