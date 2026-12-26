package com.oneuibook.siren.next.output

import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.ui.Glyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 2.0.0 item 26 (user, Tab S10+: "태블릿인데 이 휴대폰 멘트인것, 폴드 아이콘이 PC인것"). */
class DeviceFormTest {
    @Test fun thisDeviceIsWhatItIs() {
        assertEquals(DeviceForm.Form.TABLET, DeviceForm.decide(hinge = false, model = "SM-X826N", smallestDp = 876))
        assertEquals(DeviceForm.Form.FOLDABLE, DeviceForm.decide(hinge = true, model = "SM-F956N", smallestDp = 673))
        assertEquals("a Fold without the hinge feature", DeviceForm.Form.FOLDABLE, DeviceForm.decide(false, "SM-F956N", 673))
        assertEquals(DeviceForm.Form.PHONE, DeviceForm.decide(false, "SM-S938N", 411))
        assertEquals(DeviceForm.Form.PHONE, DeviceForm.decide(false, "SM-F741N", 411))
        assertEquals(R.string.this_tablet, DeviceForm.labelRes(DeviceForm.Form.TABLET))
        assertEquals(R.string.this_phone, DeviceForm.labelRes(DeviceForm.Form.FOLDABLE))
    }

    @Test fun anotherSirensIconComesFromItsName() {
        // Spotify reports every Siren as "Computer"
        assertEquals(Glyph.DEVICE_FOLDABLE, Outputs.connectGlyph("Computer", "Siren Next (승원의 Z Fold6)"))
        assertEquals(Glyph.DEVICE_FOLDABLE, Outputs.connectGlyph("Computer", "Siren (갤럭시 Z 폴드6)"))
        assertEquals(Glyph.DEVICE_TABLET, Outputs.connectGlyph("Computer", "Siren Next (갤럭시 탭 S10+)"))
        assertEquals(Glyph.DEVICE_TABLET, Outputs.connectGlyph("Computer", "Siren Next (Galaxy Tab S10+)"))
        assertEquals(Glyph.DEVICE_PHONE, Outputs.connectGlyph("Computer", "Siren Next (Galaxy S25 Ultra)"))
        // (3.11.0: the test app's new name is no tablet's by itself)
        assertEquals(Glyph.DEVICE_TABLET, Outputs.connectGlyph("Computer", "Siren 테스트 (승원의 Tab S10+)"))
        assertEquals(Glyph.DEVICE_FOLDABLE, Outputs.connectGlyph("Computer", "Siren 테스트 (갤럭시 Z 폴드6)"))
        assertEquals(Glyph.DEVICE_PHONE, Outputs.connectGlyph("Computer", "Siren 테스트 (Galaxy S25 Ultra)"))
        // (12-26, the user's list: a PC's Siren was a phone, and so was a speaker with a name that only begins like a Siren's)
        for (n in listOf("Siren PC", "Siren PC (ABCD)", "Siren PC (MY-LAPTOP)", "Siren PC (Tab)")) for (t in listOf("Computer", "Speaker")) assertEquals(n, Glyph.DEVICE_PC, Outputs.connectGlyph(t, n))
        assertNull(DeviceForm.ofSirenName("Siren Test"))
        assertEquals(Glyph.SPEAKER, Outputs.connectGlyph("Speaker", "Siren Test"))
        assertEquals(DeviceForm.Form.PHONE, DeviceForm.ofSirenName("Siren"))
        // everything else by Spotify's type, as before
        assertEquals(Glyph.DEVICE_PC, Outputs.connectGlyph("Computer", "승원의ROGALLY"))
        assertEquals(Glyph.DEVICE_TABLET, Outputs.connectGlyph("Tablet", "Galaxy Tab S10+"))
        assertEquals(Glyph.SPEAKER, Outputs.connectGlyph("Speaker", "Living room"))
        assertNull(DeviceForm.ofSirenName("Desk PC"))
        // the plateau's label for a Siren playing elsewhere too
        val fold = OutputDevice("F", "Siren Next (승원의 Z Fold6)", OutputDevice.Kind.CONNECT, "Computer")
        assertEquals(Glyph.DEVICE_FOLDABLE, Outputs.label(fold, null).glyph)
    }
}
