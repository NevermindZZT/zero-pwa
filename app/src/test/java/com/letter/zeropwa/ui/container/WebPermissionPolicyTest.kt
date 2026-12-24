package com.letter.zeropwa.ui.container

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPermissionPolicyTest {

    @Test
    fun audioCaptureRequiresRecordAudioPermission() {
        val resources = listOf(WebPermissionPolicy.RESOURCE_AUDIO_CAPTURE)

        assertEquals(
            listOf(Manifest.permission.RECORD_AUDIO),
            WebPermissionPolicy.requiredCapturePermissions(resources)
        )
    }

    @Test
    fun videoCaptureRequiresCameraPermission() {
        val resources = listOf(WebPermissionPolicy.RESOURCE_VIDEO_CAPTURE)

        assertEquals(
            listOf(Manifest.permission.CAMERA),
            WebPermissionPolicy.requiredCapturePermissions(resources)
        )
    }

    @Test
    fun combinedCaptureRequestsBothPermissionsOnce() {
        val resources = listOf(
            WebPermissionPolicy.RESOURCE_VIDEO_CAPTURE,
            WebPermissionPolicy.RESOURCE_AUDIO_CAPTURE,
            WebPermissionPolicy.RESOURCE_AUDIO_CAPTURE
        )

        assertEquals(
            listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA),
            WebPermissionPolicy.requiredCapturePermissions(resources)
        )
    }

    @Test
    fun nonMediaResourcesRequireNoRuntimePermission() {
        val resources = listOf(
            "android.webkit.resource.PROTECTED_MEDIA_ID",
            "android.webkit.resource.MIDI_SYSEX"
        )

        assertTrue(WebPermissionPolicy.requiredCapturePermissions(resources).isEmpty())
    }

    @Test
    fun capturePermissionsMustAllBeGranted() {
        val resources = listOf(
            WebPermissionPolicy.RESOURCE_AUDIO_CAPTURE,
            WebPermissionPolicy.RESOURCE_VIDEO_CAPTURE
        )

        assertTrue(
            WebPermissionPolicy.hasCapturePermissions(resources) {
                it == Manifest.permission.RECORD_AUDIO || it == Manifest.permission.CAMERA
            }
        )
        assertFalse(
            WebPermissionPolicy.hasCapturePermissions(resources) {
                it == Manifest.permission.RECORD_AUDIO
            }
        )
    }

    @Test
    fun approximateLocationAloneIsSufficient() {
        assertTrue(WebPermissionPolicy.isLocationPermissionGranted(false, true))
        assertTrue(WebPermissionPolicy.isLocationPermissionGranted(true, false))
        assertFalse(WebPermissionPolicy.isLocationPermissionGranted(false, false))
    }
}
