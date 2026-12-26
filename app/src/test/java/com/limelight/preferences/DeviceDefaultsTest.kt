package com.limelight.preferences

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.limelight.profiles.ProfilesManager
import com.limelight.shell.data.Profile
import com.limelight.shell.settings.SettingsCatalog
import com.limelight.shell.settings.StreamProfileStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import java.util.UUID

/** Snapdragon's low-latency decoding is on by default, also in profiles that are there already, and stays off for whoever turns it off. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DeviceDefaultsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val key = DeviceDefaults.ULTRA_LOW_LATENCY
    private val maker = Build.SOC_MANUFACTURER

    @After fun restore() {
        chip(maker)
        // A new profile copies the active one: none may stay for the next test
        ProfilesManager.getInstance().run { profiles.toList().forEach { delete(it.uuid) } }
    }

    private fun chip(maker: String) = ReflectionHelpers.setStaticField(Build::class.java, "SOC_MANUFACTURER", maker)

    @Test fun onlySnapdragonFromAndroid13On() {
        for ((sdk, maker, on) in listOf(Triple(33, "QTI", true), Triple(36, "Qualcomm", true), Triple(32, "QTI", false),
            Triple(34, "Mediatek", false), Triple(34, "Google", false), Triple(34, "unknown", false))) {
            assertEquals("$sdk $maker", on, DeviceDefaults.ultraLowLatency(sdk, maker))
        }
        assertNull(DeviceDefaults.toggle("checkbox_async_decode"))
    }

    private fun settings(name: String): SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    /** The profile's settings after the app has started with it. */
    private fun started(profile: Profile, prefs: SharedPreferences) = prefs.also {
        val store = StreamProfileStore(context, SettingsCatalog(context))
        store.activate(profile, prefs)
        store.close()
    }

    @Test fun anExistingProfileGetsItOnceAndKeepsTheChoiceAfterwards() {
        ProfilesManager.getInstance().load(context)
        val old = Profile(id = UUID.randomUUID().toString(), name = "Old", avatar = 0)
        val prefs = settings("old")
        // Made on a version whose default was off: every setting is stored
        chip("unknown")
        assertFalse(started(old, prefs).getBoolean(key, true))
        prefs.edit().remove("ui_ultra_low_latency_adopted").commit()

        chip("QTI")
        assertTrue(started(old, prefs).getBoolean(key, false))
        val linked = ProfilesManager.getInstance().profiles.first { it.uuid.toString() == old.id }
        assertEquals("the stream reads the linked profile", true, linked.options[key])

        val store = StreamProfileStore(context, SettingsCatalog(context))
        store.activate(old, prefs)
        prefs.edit().putBoolean(key, false).commit()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        store.close()
        assertFalse(started(old, prefs).getBoolean(key, true))
    }

    @Test fun aNewProfileStartsWithTheDevicesDefault() {
        ProfilesManager.getInstance().load(context)
        for ((maker, on) in listOf("Mediatek" to false, "QTI" to true)) {
            chip(maker)
            assertEquals(maker, on, started(Profile(id = UUID.randomUUID().toString(), name = maker, avatar = 0), settings("new-$maker")).getBoolean(key, !on))
        }
    }
}
