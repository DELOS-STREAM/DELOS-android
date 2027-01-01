package com.limelight.shadows

import com.limelight.ps.PsDiscovery
import com.limelight.ps.PsHost
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.net.InetAddress

/** The search for consoles without a network: [answers] is who answers, [woken] who was woken. */
@Implements(PsDiscovery::class, isInAndroidSdk = false)
class ShadowPsDiscovery {
    @Implementation fun search(target: InetAddress, timeoutMs: Int, stopWhen: (PsHost) -> Boolean): List<PsHost> = answers
    @Implementation fun wake(host: InetAddress, ps5: Boolean, registKey: ByteArray) { woken += host }

    companion object {
        @Volatile var answers = emptyList<PsHost>()
        val woken = java.util.concurrent.CopyOnWriteArrayList<InetAddress>()
    }
}

/** The measurement of the path to a console: nobody answers it here, which takes its time-outs; the session goes on with the usual values. */
@Implements(className = "com.limelight.ps.PsSenkusha", isInAndroidSdk = false)
class ShadowPsSenkusha {
    @Implementation(methodName = "run") fun run(): Any = Class.forName("com.limelight.ps.PsNetwork").getDeclaredConstructor(Int::class.java, Int::class.java, Int::class.java, Boolean::class.java)
        .newInstance(1454, 1454, 1, false)
}
