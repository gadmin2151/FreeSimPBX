package io.github.sparkcyf.voicesipagent.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalVoiceStarterTest {
    @Test fun acceptsTheInstalledApkPathWithAndroidBase64Padding() {
        val androidPath = "/data/app/~~Ab-_01==/md.idomus.sipsimgateway-Z9aBc==/base.apk"
        assertTrue(LocalVoiceStarter.isSafeInstalledPath(androidPath))
        assertFalse(LocalVoiceStarter.isSafeInstalledPath("$androidPath'"))
        assertFalse(LocalVoiceStarter.isSafeInstalledPath("$androidPath\n"))
        assertFalse(LocalVoiceStarter.isSafeInstalledPath("/sdcard/Download/base.apk"))
    }
}
