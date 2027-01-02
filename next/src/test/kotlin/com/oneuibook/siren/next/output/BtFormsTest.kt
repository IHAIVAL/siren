package com.oneuibook.siren.next.output

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import com.oneuibook.siren.next.output.Outputs.Form
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.ui.Glyph
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBluetoothDevice
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** 01-02: what a paired Bluetooth device says it is reaches the output the player, its bar and both menus draw ([LocalRoutes.now]). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BtFormsTest {
    private val c: Application = RuntimeEnvironment.getApplication()
    private val adapter = (c.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    private val speaker = Outputs.Route(0, "", OutputDevice.Kind.THIS_PHONE, "s:SPEAKER")
    private var last = 0

    private fun paired(name: String, cod: Int, alias: String? = null): BluetoothDevice = ShadowBluetoothDevice.newInstance("00:11:22:33:44:5" + last++).also {
        shadowOf(it).setName(name)
        shadowOf(it).setAlias(alias ?: name)
        shadowOf(it).setBluetoothClass(ReflectionHelpers.callConstructor(BluetoothClass::class.java, ClassParameter.from(Int::class.javaPrimitiveType, cod)))
    }

    /** The system's routes: the speaker and one Bluetooth output called [name], which plays. */
    private fun plays(name: String): Outputs.Route {
        val bt = Outputs.Route(0, name, OutputDevice.Kind.BLUETOOTH, "s:BT")
        val system = object : SystemRoutes {
            override fun allowed() = true
            override fun start(changed: () -> Unit, refused: () -> Unit) {}
            override fun seen() = SystemRoutes.Seen(listOf(speaker, bt), bt)
            override fun transfer(sys: String) = true
        }
        val now = LocalRoutes(c, system).also { shadowOf(Looper.getMainLooper()).idle() }.now.value
        assertEquals("the list and the one playing are drawn the same", now.current, now.routes.last())
        // (the player's label is the list's icon)
        assertEquals(Outputs.routeGlyph(now.current!!), Outputs.label(OutputDevice.THIS_PHONE, now.current).glyph)
        return now.current!!
    }

    @Before fun start() {
        shadowOf(c).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setEnabled(true)
        shadowOf(c.getSystemService(AudioManager::class.java)).setOutputDevices(emptyList<AudioDeviceInfo>())
    }

    @Test fun whatItSaysItIsDrawsIt() {
        // (classes as devices send them, the service bits too)
        shadowOf(adapter).setBondedDevices(setOf(paired("Studio One", 0x240418), paired("Room", 0x240414), paired("My Ride", 0x240420), paired("Hands", 0x240408)))
        fun form(name: String) = plays(name).form
        assertEquals(Form.WORN, form("Studio One")); assertEquals(Glyph.HEADPHONES, Outputs.routeGlyph(plays("Studio One")))
        assertEquals(Form.SPEAKER, form("Room")); assertEquals(Glyph.SPEAKER, Outputs.routeGlyph(plays("Room")))
        assertEquals(Form.CAR, form("My Ride")); assertEquals(Glyph.CAR, Outputs.routeGlyph(plays("My Ride")))
        assertEquals(Form.UNSAID, form("Hands"))
        assertEquals("not among the paired", Form.UNSAID, form("Another"))
    }

    @Test fun aRenamedDeviceKeepsItsMakersName() {
        shadowOf(adapter).setBondedDevices(setOf(paired("Galaxy Buds4 Pro", 0x240404, alias = "산책용")))
        val r = plays("산책용")
        assertEquals("산책용", r.name)
        assertEquals(Glyph.BUDS4, Outputs.routeGlyph(r))
    }

    @Test fun twoOfOneNameThatDisagreeSayNothing() {
        shadowOf(adapter).setBondedDevices(setOf(paired("Mine", 0x240414), paired("Mine", 0x240404)))
        assertEquals(Form.UNSAID, plays("Mine").form)
    }

    /** Without the permission nothing is read, nothing is asked, and the name still tells. */
    @Test fun withoutThePermissionTheNameTells() {
        shadowOf(c).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        shadowOf(adapter).setBondedDevices(setOf(paired("Bowers & Wilkins Px8 S2", 0x240414)))
        val r = plays("Bowers & Wilkins Px8 S2")
        assertEquals(Form.UNSAID, r.form)
        assertEquals(Glyph.HEADPHONES, Outputs.routeGlyph(r))
    }
}
