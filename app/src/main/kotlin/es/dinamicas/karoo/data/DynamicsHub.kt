package es.dinamicas.karoo.data

import es.dinamicas.karoo.ant.AntLinkStatus
import es.dinamicas.karoo.ant.AntPages
import es.dinamicas.karoo.ant.RiderPosition

/**
 * Últimos valores recibidos de los pedales y del entorno de ruta, con su hora de llegada.
 * Thread-safe: las lecturas se hacen desde los campos, la grabación y el FIT.
 */
object DynamicsHub {
    private class Timed<T>(val value: T, val atMs: Long)

    private val lock = Any()
    private var power: Timed<Int>? = null
    private var cadence: Timed<Int>? = null
    private var balance: Timed<Int>? = null
    private var position: Timed<RiderPosition>? = null
    private var pcoL: Timed<Int>? = null
    private var pcoR: Timed<Int>? = null
    private var ppL: Timed<Angles>? = null
    private var pppL: Timed<Angles>? = null
    private var ppR: Timed<Angles>? = null
    private var pppR: Timed<Angles>? = null
    private var smoothL: Timed<Double>? = null
    private var smoothR: Timed<Double>? = null
    private var teL: Timed<Double>? = null
    private var teR: Timed<Double>? = null
    private var speedKmh: Timed<Double>? = null
    private var avgSpeedKmh: Timed<Double>? = null
    private var avgCadenceRpm: Timed<Int>? = null

    private var cnt10 = 0
    private var cntE0 = 0
    private var cntE1 = 0
    private var cntE2 = 0
    private var cntOther = 0

    @Volatile var status: AntLinkStatus = AntLinkStatus.STOPPED
    @Volatile var batteryStatus: Int? = null
    @Volatile var manufacturerId: Int? = null
    @Volatile var lastDynamicsPageMs: Long = 0L

    fun reset() {
        synchronized(lock) {
            power = null
            cadence = null
            balance = null
            position = null
            pcoL = null
            pcoR = null
            ppL = null
            pppL = null
            ppR = null
            pppR = null
            smoothL = null
            smoothR = null
            teL = null
            teR = null
            speedKmh = null
            avgSpeedKmh = null
            avgCadenceRpm = null
            cnt10 = 0
            cntE0 = 0
            cntE1 = 0
            cntE2 = 0
            cntOther = 0
            lastDynamicsPageMs = 0L
        }
    }

    /** Actualiza velocidad instantánea/media y cadencia media desde la extensión o el grabador. */
    fun updateRideTelemetry(
        currentSpeedKmh: Double? = null,
        averageSpeedKmh: Double? = null,
        averageCadenceRpm: Int? = null,
        now: Long = System.currentTimeMillis(),
    ) {
        synchronized(lock) {
            currentSpeedKmh?.let { speedKmh = Timed(it, now) }
            averageSpeedKmh?.let { avgSpeedKmh = Timed(it, now) }
            averageCadenceRpm?.let { avgCadenceRpm = Timed(it, now) }
        }
    }

    fun currentSpeedKmh(now: Long = System.currentTimeMillis()): Double? =
        synchronized(lock) { freshValue(speedKmh, SPEED_STALE_MS, now) }

    fun averageSpeedKmh(now: Long = System.currentTimeMillis()): Double? =
        synchronized(lock) { freshValue(avgSpeedKmh, SESSION_STALE_MS, now) }

    fun averageCadenceRpm(now: Long = System.currentTimeMillis()): Int? =
        synchronized(lock) { freshValue(avgCadenceRpm, SESSION_STALE_MS, now) }

    /** Procesa una página ANT+ de 8 bytes. */
    fun onPayload(p: ByteArray, now: Long = System.currentTimeMillis()) {
        val page = AntPages.pageNumber(p)
        synchronized(lock) {
            when (page) {
                AntPages.POWER_ONLY -> cnt10++
                AntPages.RIGHT_FORCE_ANGLE -> cntE0++
                AntPages.LEFT_FORCE_ANGLE -> cntE1++
                AntPages.PEDAL_POSITION -> cntE2++
                else -> if (page >= 0) cntOther++
            }
        }
        when (page) {
            AntPages.POWER_ONLY -> AntPages.parsePowerOnly(p)?.let { d ->
                synchronized(lock) {
                    d.powerW?.let { power = Timed(it, now) }
                    d.cadenceRpm?.let { cadence = Timed(it, now) }
                    d.balanceRightPct?.let { balance = Timed(it, now) }
                }
            }
            AntPages.TORQUE_SMOOTHNESS -> AntPages.parseTorqueSmoothness(p)?.let { d ->
                synchronized(lock) {
                    d.leftSmoothnessPct?.let { smoothL = Timed(it, now) }
                    d.rightSmoothnessPct?.let { smoothR = Timed(it, now) }
                    d.leftTorqueEfficiencyPct?.let { teL = Timed(it, now) }
                    d.rightTorqueEfficiencyPct?.let { teR = Timed(it, now) }
                }
            }
            AntPages.LEFT_FORCE_ANGLE, AntPages.RIGHT_FORCE_ANGLE -> AntPages.parseForceAngle(p)?.let { d ->
                lastDynamicsPageMs = now
                val pp = if (d.startDeg != null && d.endDeg != null) Angles(d.startDeg, d.endDeg) else null
                val ppp = if (d.peakStartDeg != null && d.peakEndDeg != null) Angles(d.peakStartDeg, d.peakEndDeg) else null
                synchronized(lock) {
                    if (d.isLeft) {
                        pp?.let { ppL = Timed(it, now) }
                        ppp?.let { pppL = Timed(it, now) }
                    } else {
                        pp?.let { ppR = Timed(it, now) }
                        ppp?.let { pppR = Timed(it, now) }
                    }
                }
            }
            AntPages.PEDAL_POSITION -> AntPages.parsePedalPosition(p)?.let { d ->
                lastDynamicsPageMs = now
                synchronized(lock) {
                    position = Timed(d.position, now)
                    d.leftPcoMm?.let { pcoL = Timed(it, now) }
                    d.rightPcoMm?.let { pcoR = Timed(it, now) }
                    d.cadenceRpm?.let {
                        val currentCad = cadence
                        if (currentCad == null || now - currentCad.atMs > STALE_MS) {
                            cadence = Timed(it, now)
                        }
                    }
                }
            }
            AntPages.MANUFACTURER -> AntPages.parseManufacturer(p)?.let { manufacturerId = it.manufacturerId }
            AntPages.BATTERY -> AntPages.parseBatteryStatus(p)?.let { batteryStatus = it }
        }
    }

    fun pageCountsSummary(): String {
        synchronized(lock) {
            return "p10:$cnt10 E0:$cntE0 E1:$cntE1 E2:$cntE2 otr:$cntOther"
        }
    }

    private fun <T> freshValue(item: Timed<T>?, maxAgeMs: Long, now: Long): T? {
        return item?.takeIf { now - it.atMs <= maxAgeMs }?.value
    }

    /** Valores vigentes ahora mismo (los que superan su margen de antigüedad se descartan). */
    fun snapshot(now: Long = System.currentTimeMillis()): Snapshot {
        synchronized(lock) {
            val curPower = freshValue(power, POWER_STALE_MS, now)
            val curCadence = freshValue(cadence, POWER_STALE_MS, now)
            val notPedaling = (curPower ?: 0) == 0 && (curCadence ?: 0) == 0
            val dynMaxAge = if (notPedaling) COAST_DYNAMICS_STALE_MS else DYNAMICS_STALE_MS
            val posMaxAge = if (notPedaling) COAST_DYNAMICS_STALE_MS else POSITION_STALE_MS

            return Snapshot(
                timeMs = now,
                powerW = curPower,
                cadenceRpm = curCadence,
                balanceRightPct = freshValue(balance, dynMaxAge, now),
                position = freshValue(position, posMaxAge, now),
                pcoLeftMm = freshValue(pcoL, dynMaxAge, now),
                pcoRightMm = freshValue(pcoR, dynMaxAge, now),
                ppLeft = freshValue(ppL, dynMaxAge, now),
                pppLeft = freshValue(pppL, dynMaxAge, now),
                ppRight = freshValue(ppR, dynMaxAge, now),
                pppRight = freshValue(pppR, dynMaxAge, now),
                smoothnessLeftPct = freshValue(smoothL, dynMaxAge, now),
                smoothnessRightPct = freshValue(smoothR, dynMaxAge, now),
                torqueEfficiencyLeftPct = freshValue(teL, dynMaxAge, now),
                torqueEfficiencyRightPct = freshValue(teR, dynMaxAge, now),
            )
        }
    }

    const val POWER_STALE_MS = 5_000L
    const val DYNAMICS_STALE_MS = 8_000L
    const val POSITION_STALE_MS = 10_000L
    const val COAST_DYNAMICS_STALE_MS = 3_000L
    const val SPEED_STALE_MS = 4_000L
    const val SESSION_STALE_MS = 3_600_000L
    const val STALE_MS = DYNAMICS_STALE_MS
}