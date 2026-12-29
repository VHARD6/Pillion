package com.custom.athercompanion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DashIconProbeTest {
    @Test
    fun audioAndVoiceSuiteProducesValidBoundedPackets() {
        val steps = DashIconProbe.audioAndVoiceSuite(nowMs = 1_700_000_000_000L)
        assertEquals(13, steps.size)
        for (step in steps) {
            val payload = AtherBleProtocol.wrapPayload(step.t, step.data)
            assertTrue("Payload too large for ${step.label}: ${payload.size}", payload.size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES)
            val text = String(payload, Charsets.UTF_8)
            assertTrue("Missing t=${step.t} in $text", text.contains(""""t":${step.t}"""))
        }
        // Verify full 5-field official VoiceModel schema is sent for t=8
        val voiceStep = steps.first { it.t == 8 }
        val voiceText = String(AtherBleProtocol.wrapPayload(voiceStep.t, voiceStep.data), Charsets.UTF_8)
        assertTrue(voiceText.contains(""""id":"pillion-1""""))
        assertTrue(voiceText.contains(""""c":null"""))
        // Verify call ringing (1) precedes active (2)
        val callStates = steps.filter { it.t == 1 }.map { it.data.toString() }
        assertTrue(callStates[0].contains(""""state":1"""))
        assertTrue(callStates[1].contains(""""state":2"""))
        assertTrue(callStates.last().contains(""""state":0"""))
    }

    @Test
    fun tbtIconSuiteStartsWithSessionInitAndBoundsPayloads() {
        val steps = DashIconProbe.tbtIconSuite()
        assertEquals(20, steps.size)
        assertTrue(steps.first().data.toString().contains(""""state":1"""))
        assertTrue(steps.all { it.serviceUuid == AtherBleProtocol.SERVICE_D && it.t == 6 })
        for (step in steps) {
            val payload = AtherBleProtocol.wrapPayload(step.t, step.data)
            assertTrue(payload.size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES)
        }
    }

    @Test
    fun sweepSuiteCoversRangeOnTargetService() {
        val steps = DashIconProbe.sweepTypeSuite(AtherBleProtocol.SERVICE_E, "SVC_E", 10, 20, """{"s":1}""")
        assertEquals(11, steps.size)
        assertEquals(10, steps.first().t)
        assertEquals(20, steps.last().t)
        assertTrue(steps.all { it.serviceUuid == AtherBleProtocol.SERVICE_E })
        for (step in steps) {
            val text = String(AtherBleProtocol.wrapPayload(step.t, step.data), Charsets.UTF_8)
            assertTrue(text.contains(""""t":${step.t}"""))
            assertTrue(text.contains(""""data":{"s":1}"""))
        }
    }

    @Test
    fun resetStepsCoverVoiceCallNavAndHeartbeat() {
        val types = DashIconProbe.resetSteps().map { it.t }
        assertTrue(8 in types)
        assertTrue(1 in types)
        assertTrue(5 in types)
        assertTrue(6 in types)
        assertTrue(7 in types)
    }

    @Test
    fun proactiveAndToastSuiteMatchesV14EnumsAndByteBounds() {
        val steps = DashIconProbe.proactiveAndToastSuite()
        assertEquals(6, steps.size)
        for (step in steps) {
            val payload = AtherBleProtocol.wrapPayload(step.t, step.data)
            assertTrue(payload.size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES)
        }
        val firstVoice = String(AtherBleProtocol.wrapPayload(steps[0].t, steps[0].data), Charsets.UTF_8)
        assertTrue(firstVoice.contains(""""s":7"""))
        assertTrue(firstVoice.contains(""""p":5"""))
        assertTrue(DashIconProbe.isValidToastMessage("POTHOLE AHEAD"))
        assertTrue(!DashIconProbe.isValidToastMessage(""))
        assertTrue(!DashIconProbe.isValidToastMessage("A".repeat(400)))
    }
}
