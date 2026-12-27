package com.custom.athercompanion

import java.util.UUID

/**
 * Curated, rate-limited BLE packet probes for testing whether the scooter's
 * DeepView LCD responds to alternate states, official schemas, or undocumented `t` values.
 * Zero background work — only runs while the user watches the dash.
 */
object DashIconProbe {
    const val DEFAULT_INTERVAL_MS = 2800L

    data class ProbeStep(
        val label: String,
        val serviceUuid: UUID,
        val serviceTag: String,
        val t: Int,
        val data: Any
    ) {
        fun summary(): String = "t=$t [$serviceTag] — $label\ndata=$data"
    }

    /**
     * Tests official Ather schemas and proper state transitions (e.g., call 1->2->0,
     * full 5-field VoiceModel for t=8, official f/m/isG/ts WhatsApp schema for t=4).
     */
    fun audioAndVoiceSuite(nowMs: Long = System.currentTimeMillis()): List<ProbeStep> = listOf(
        ProbeStep(
            label = "Media playing w/ trackTime",
            serviceUuid = AtherBleProtocol.SERVICE_B,
            serviceTag = "SVC_B",
            t = 2,
            data = """{"t":"TEST VOL","st":"PILLION","state":1,"trackTime":180.0,"elapsedTime":10.0}"""
        ),
        ProbeStep(
            label = "Media alternate state=2",
            serviceUuid = AtherBleProtocol.SERVICE_B,
            serviceTag = "SVC_B",
            t = 2,
            data = """{"t":"TEST VOL","st":"STATE 2","state":2,"trackTime":180.0,"elapsedTime":10.0}"""
        ),
        ProbeStep(
            label = "Call ringing (state=1)",
            serviceUuid = AtherBleProtocol.SERVICE_A,
            serviceTag = "SVC_A",
            t = 1,
            data = """{"callerName":"TEST CALL","state":1,"isWhatsapp":false,"isVideoCall":false}"""
        ),
        ProbeStep(
            label = "Call active (1 -> 2)",
            serviceUuid = AtherBleProtocol.SERVICE_A,
            serviceTag = "SVC_A",
            t = 1,
            data = """{"callerName":"TEST CALL","state":2,"isWhatsapp":false,"isVideoCall":false}"""
        ),
        ProbeStep(
            label = "WhatsApp call active (state=2)",
            serviceUuid = AtherBleProtocol.SERVICE_A,
            serviceTag = "SVC_A",
            t = 1,
            data = """{"callerName":"WA CALL","state":2,"isWhatsapp":true,"isVideoCall":false}"""
        ),
        ProbeStep(
            label = "Clear call (state=0)",
            serviceUuid = AtherBleProtocol.SERVICE_A,
            serviceTag = "SVC_A",
            t = 1,
            data = """{"callerName":"","state":0,"isWhatsapp":false,"isVideoCall":false}"""
        ),
        ProbeStep(
            label = "Voice ACTIVATE_MIC (full schema)",
            serviceUuid = AtherBleProtocol.SERVICE_E,
            serviceTag = "SVC_E",
            t = 8,
            data = """{"s":1,"c":null,"p":null,"id":"pillion-1","st":null}"""
        ),
        ProbeStep(
            label = "Voice LISTENING (full schema)",
            serviceUuid = AtherBleProtocol.SERVICE_E,
            serviceTag = "SVC_E",
            t = 8,
            data = """{"s":2,"c":null,"p":null,"id":"pillion-1","st":null}"""
        ),
        ProbeStep(
            label = "Voice PROCESSING (full schema)",
            serviceUuid = AtherBleProtocol.SERVICE_E,
            serviceTag = "SVC_E",
            t = 8,
            data = """{"s":3,"c":null,"p":null,"id":"pillion-1","st":null}"""
        ),
        ProbeStep(
            label = "Voice IDLE (full schema)",
            serviceUuid = AtherBleProtocol.SERVICE_E,
            serviceTag = "SVC_E",
            t = 8,
            data = """{"s":0,"c":null,"p":null,"id":"pillion-1","st":null}"""
        ),
        ProbeStep(
            label = "Official toast message (t=9)",
            serviceUuid = AtherBleProtocol.SERVICE_A,
            serviceTag = "SVC_A",
            t = 9,
            data = """{"message":"TEST VOL"}"""
        ),
        ProbeStep(
            label = "Official WhatsApp schema (t=4)",
            serviceUuid = AtherBleProtocol.SERVICE_C,
            serviceTag = "SVC_C",
            t = 4,
            data = """{"f":"TEST WA","m":"OFFICIAL FMT","isG":false,"ts":$nowMs}"""
        ),
        ProbeStep(
            label = "End-call signal (t=5)",
            serviceUuid = AtherBleProtocol.SERVICE_A,
            serviceTag = "SVC_A",
            t = 5,
            data = 1
        )
    )

    /** Sweeps undocumented `t` values across a single GATT service UUID with a minimal JSON body. */
    fun sweepTypeSuite(
        serviceUuid: UUID,
        serviceTag: String,
        fromT: Int = 10,
        toT: Int = 20,
        data: Any = true
    ): List<ProbeStep> = (fromT..toT).map { t ->
        ProbeStep(
            label = "Undocumented t=$t",
            serviceUuid = serviceUuid,
            serviceTag = serviceTag,
            t = t,
            data = data
        )
    }

    /** Steps through Rizta DeepView TBT icon IDs (after sending t=6 session init). */
    fun tbtIconSuite(icons: List<Int> = listOf(9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 3, 2)): List<ProbeStep> {
        val init = ProbeStep(
            label = "TBT session init",
            serviceUuid = AtherBleProtocol.SERVICE_D,
            serviceTag = "SVC_D",
            t = 6,
            data = """{"i":0,"state":1}"""
        )
        val body = icons.map { icon ->
            ProbeStep(
                label = "TBT icon i=$icon",
                serviceUuid = AtherBleProtocol.SERVICE_D,
                serviceTag = "SVC_D",
                t = 6,
                data = """{"i":$icon,"d":200,"eta_t":5,"eta_d":1200,"e":${if (icon in 12..14) 2 else 0}}"""
            )
        }
        return listOf(init) + body
    }

    /** Cleanly returns voice, call, nav, and link heartbeat to idle after probing. */
    fun resetSteps(): List<ProbeStep> = listOf(
        ProbeStep("Reset voice", AtherBleProtocol.SERVICE_E, "SVC_E", 8, """{"s":0,"c":null,"p":null,"id":"pillion-1","st":null}"""),
        ProbeStep("Reset call", AtherBleProtocol.SERVICE_A, "SVC_A", 1, """{"callerName":"","state":0,"isWhatsapp":false,"isVideoCall":false}"""),
        ProbeStep("End call", AtherBleProtocol.SERVICE_A, "SVC_A", 5, 1),
        ProbeStep("Reset TBT", AtherBleProtocol.SERVICE_D, "SVC_D", 6, """{"i":0,"state":0}"""),
        ProbeStep("Heartbeat", AtherBleProtocol.SERVICE_A, "SVC_A", 7, true)
    )
}
