package io.github.sparkcyf.voicesipagent.app

import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import android.util.Base64
import io.github.sparkcyf.voicesipagent.privileged.IPrivilegedService
import org.junit.Assert.*
import org.junit.Test
import org.mockito.Mockito.*

class LocalVoiceServiceRegistryTest {
    @Test fun handoffNeedsAnExplicitCurrentStartRequest() {
        val registry = LocalVoiceServiceRegistry
        registry.stop()
        val binder = mock(IBinder::class.java)
        val helper = mock(IPrivilegedService::class.java)
        `when`(binder.queryLocalInterface(anyString())).thenReturn(helper)
        `when`(helper.uid).thenReturn(2000)

        mockStatic(SystemClock::class.java).use { clock ->
            mockStatic(Base64::class.java).use { base64 ->
                mockConstruction(Binder::class.java).use {
                    val flags = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
                    base64.`when`<String> { Base64.encodeToString(any(ByteArray::class.java), eq(flags)) }
                        .thenAnswer { java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(it.getArgument(0)) }
                    try {
                        assertThrows(SecurityException::class.java) { registry.attach("A".repeat(43), binder) }
                        val displaced = registry.prepareStart()
                        val current = registry.prepareStart()
                        assertThrows(SecurityException::class.java) { registry.attach(displaced, binder) }
                        clock.`when`<Long> { SystemClock.elapsedRealtime() }.thenReturn(90_000)
                        assertThrows(SecurityException::class.java) { registry.attach(current, binder) }

                        val fresh = registry.prepareStart()
                        registry.attach(fresh, binder)
                        assertSame(helper, registry.service.value)
                        assertThrows(SecurityException::class.java) { registry.attach(fresh, binder) }
                    } finally {
                        registry.stop()
                    }
                }
            }
        }
        verify(helper).destroy()
        assertNull(registry.service.value)
    }
}
