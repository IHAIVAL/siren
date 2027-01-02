package com.oneuibook.siren.next.output

import com.oneuibook.siren.next.output.Outputs.Row
import com.oneuibook.siren.next.output.Outputs.Step
import com.oneuibook.siren.next.core.ffi.Friend
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.state.OutputDevice.Kind
import com.oneuibook.siren.next.ui.Glyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** N4 (§4): the one output list and what each pick does. */
class OutputsTest {
    private val speaker = Outputs.Route(1, "", Kind.THIS_PHONE)
    private val buds = Outputs.Route(7, "Galaxy Buds3 Pro", Kind.BLUETOOTH)
    private val budsLe = Outputs.Route(8, "Galaxy Buds3 Pro", Kind.BLUETOOTH)   // the same buds over LE audio
    private val dac = Outputs.Route(9, "", Kind.USB)
    private val tv = Device("tv1", "Living room TV", "TV")
    private val mine = Device("me", "Siren Next (폴드 울트라)", "Smartphone")
    private val connectTv = OutputDevice("tv1", "Living room TV", Kind.CONNECT, "TV")

    @Test fun orderIsPhoneRoutesConnectThenBluetooth() {
        val rows = Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker, buds, budsLe, dac), buds, listOf(mine, tv), inAppId = "me")
        assertEquals(listOf(
            Row.Local(null, false), Row.Local(buds, true), Row.Local(dac, false),
            Row.Connect(tv, false), Row.FindBluetooth,
        ), rows)
    }

    @Test fun connectDeviceIsCurrentWhenItPlays() {
        val rows = Outputs.rows(connectTv, listOf(speaker, buds), buds, listOf(tv), inAppId = "me")
        assertTrue(rows.filterIsInstance<Row.Local>().none { it.current })
        assertEquals(Row.Connect(tv, true), rows.first { it is Row.Connect })
    }

    @Test fun emptyOrLimitedConnectListSaysSo() {
        assertTrue(Row.ConnectNote(false) in Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, emptyList(), "me"))
        assertTrue(Row.ConnectNote(true) in Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, null, "me", connectLimited = true))
        // not Spotify: no Connect part at all
        assertTrue(Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, null, "me", spotify = false).none { it is Row.Connect || it is Row.ConnectNote })
    }

    /** Old rule: playback moves only when the user picks; picking where it already is does nothing. */
    @Test fun picks() {
        // here on the buds: the buds again → nothing; the speaker → the system switcher
        assertEquals(emptyList<Step>(), Outputs.pick(Row.Local(buds, true), OutputDevice.THIS_PHONE, buds))
        assertEquals(listOf(Step.SystemRoute(null)), Outputs.pick(Row.Local(null, false), OutputDevice.THIS_PHONE, buds))
        // on the TV: this phone → back here (the phone's route already the speaker)
        assertEquals(listOf(Step.TakeHere), Outputs.pick(Row.Local(null, false), connectTv, speaker))
        // on the TV: the buds while the phone's route is the speaker → back here, then the switcher
        assertEquals(listOf(Step.TakeHere, Step.SystemRoute(buds)), Outputs.pick(Row.Local(buds, false), connectTv, speaker))
        assertEquals(listOf(Step.Transfer(tv)), Outputs.pick(Row.Connect(tv, false), OutputDevice.THIS_PHONE, speaker))
        assertEquals(emptyList<Step>(), Outputs.pick(Row.Connect(tv, true), connectTv, speaker))
        assertEquals(listOf(Step.BluetoothSettings), Outputs.pick(Row.FindBluetooth, OutputDevice.THIS_PHONE, speaker))
    }

    /** b83 item 12: an on-device song's player is sent to the output itself, no system window. */
    @Test fun anOnDeviceSongIsSentDirectly() {
        assertEquals(listOf(Step.Prefer(null)), Outputs.pick(Row.Local(null, false), OutputDevice.THIS_PHONE, buds, localSong = true))
        assertEquals(listOf(Step.Prefer(buds)), Outputs.pick(Row.Local(buds, false), OutputDevice.THIS_PHONE, speaker, localSong = true))
        assertEquals(emptyList<Step>(), Outputs.pick(Row.Local(buds, true), OutputDevice.THIS_PHONE, buds, localSong = true))
    }

    /** 3.7.4: two system routes are the same by their system id (both have no AudioDeviceInfo id). */
    @Test fun systemRoutesAreToldApart() {
        val a = Outputs.Route(0, "Buds", Kind.BLUETOOTH, "a"); val b = Outputs.Route(0, "JBL", Kind.BLUETOOTH, "b")
        val rows = Outputs.rows(OutputDevice.THIS_PHONE, listOf(a, b), b, null, "me", spotify = false)
        assertEquals(listOf(Row.Local(null, false), Row.Local(a, false), Row.Local(b, true), Row.FindBluetooth), rows)
        assertEquals(listOf(Step.SystemRoute(a)), Outputs.pick(Row.Local(a, false), OutputDevice.THIS_PHONE, b))
    }

    @Test fun labelFollowsWhereTheSoundIs() {
        assertEquals("Living room TV", Outputs.label(connectTv, buds).name)
        assertEquals(Glyph.SPEAKER, Outputs.label(connectTv, buds).glyph)
        assertEquals("Galaxy Buds3 Pro", Outputs.label(OutputDevice.THIS_PHONE, buds).name)
        // (b32, user "버즈 표시 아이콘 .20이랑 다름": the Buds by model, as old AudioInfo.deviceIconForName)
        assertEquals(Glyph.BUDS3, Outputs.label(OutputDevice.THIS_PHONE, buds).glyph)
        // the phone's speaker: the label says "이 휴대폰" (empty name → the string)
        assertEquals("", Outputs.label(OutputDevice.THIS_PHONE, speaker).name)
        assertEquals(Glyph.HEADPHONES, Outputs.routeGlyph(Outputs.Route(3, "WH-1000XM5", Kind.BLUETOOTH)))
        assertEquals(Glyph.DEVICE_PC, Outputs.connectGlyph("Computer"))
    }

    @Test fun theBudsAreDrawnByModelAsTheOldApp() {
        fun bt(name: String) = Outputs.routeGlyph(Outputs.Route(3, name, Kind.BLUETOOTH))
        assertEquals(Glyph.BUDS4, bt("승원의 Buds4 Pro"))
        assertEquals(Glyph.BUDS3, bt("Galaxy Buds3"))
        assertEquals(Glyph.BUDS2, bt("Galaxy Buds2 Pro"))
        assertEquals(Glyph.BUDS2, bt("Galaxy Buds FE"))
        assertEquals(Glyph.BUDS_LIVE, bt("Galaxy Buds Live"))
        assertEquals(Glyph.BUDS_ON, bt("Galaxy Buds On"))
        assertEquals(Glyph.EARBUDS, bt("AirPods Pro"))
        assertEquals(Glyph.HEADPHONES, bt("AirPods Max"))
        assertEquals(Glyph.DAC, Outputs.routeGlyph(Outputs.Route(4, "USB-C Audio", Kind.USB)))
        assertEquals(Glyph.HEADPHONES, Outputs.routeGlyph(Outputs.Route(5, "Wired", Kind.WIRED)))
    }

    /**
     * 01-02, user "px8s2 쓰는대 이어폰으로 나오더라고": the Bowers & Wilkins Px8 S2, worn over the ears, was drawn as earbuds, as was every
     * Bluetooth device whose name was not in the list.
     */
    @Test fun headphonesAreNotDrawnAsEarbuds() {
        fun bt(name: String, form: Outputs.Form = Outputs.Form.UNSAID, maker: String = "") = Outputs.routeGlyph(Outputs.Route(3, name, Kind.BLUETOOTH, form = form, maker = maker))
        val worn = Outputs.Form.WORN; val speaker = Outputs.Form.SPEAKER
        for (n in listOf("Bowers & Wilkins Px8 S2", "Px8 S2", "PX8", "Px7 S2e", "WH-1000XM6", "WH-CH720N", "Bose QC Ultra Headphones", "Bose QC45", "MOMENTUM 4",
            "HD 450BT", "JBL TUNE 720BT", "Beats Studio Pro", "AirPods Max", "Beoplay H95", "Jabra Elite 85h", "soundcore Space One", "ATH-M50xBT2"))
            assertEquals(n, Glyph.HEADPHONES, bt(n))
        // (earbuds stay earbuds, whatever they say they are: many makers give both the same class)
        for (n in listOf("AirPods Pro", "승원의 AirPods", "WF-1000XM5", "Bose QC Ultra Earbuds", "Beats Studio Buds", "MOMENTUM True Wireless 3", "MOMENTUM TW 4", "Pi8",
            "JBL TUNE 130NC TWS", "Jabra Elite 8 Active", "LG TONE Free T90", "Nothing Ear", "ATH-TWX9", "내 이어폰"))
            for (f in listOf(Outputs.Form.UNSAID, worn)) assertEquals(n, Glyph.EARBUDS, bt(n, f))
        assertEquals(Glyph.BUDS3, bt("Galaxy Buds3 Pro", worn))
        // by what it says alone, and with nothing known at all
        assertEquals(Glyph.HEADPHONES, bt("My Music", worn))
        assertEquals(Glyph.HEADPHONES, bt("My Music"))
        // renamed by the user: the maker's name still tells
        assertEquals(Glyph.EARBUDS, bt("산책용", worn, "AirPods Pro"))
        assertEquals(Glyph.BUDS4, bt("산책용", worn, "Galaxy Buds4 Pro"))
        // a speaker and a car: by what they say, else by name
        assertEquals(Glyph.SPEAKER, bt("My Music", speaker))
        assertEquals("a maker of both", Glyph.SPEAKER, bt("Marshall Emberton", speaker))
        assertEquals(Glyph.HEADPHONES, bt("Marshall Major IV", worn))
        for (n in listOf("Some Speaker", "JBL Flip 6", "거실 사운드바")) assertEquals(n, Glyph.SPEAKER, bt(n))
        val car = Glyph.CAR
        assertEquals(car, Outputs.connectGlyph("Automobile"))
        assertEquals(car, bt("My Music", Outputs.Form.CAR))
        for (n in listOf("GENESIS", "Hyundai", "MB Bluetooth", "My Car")) assertEquals(n, car, bt(n))
        assertEquals("no car", Glyph.HEADPHONES, bt("Carol"))
    }

    /** N4: a device Spotify marks restricted is listed (drawn faint) but a pick sends nothing and says why. */
    @Test fun connectN4RestrictedDeviceIsNotTransferredTo() {
        val locked = Device("spk", "Office speaker", "Speaker", restricted = true)
        val rows = Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(tv, locked), "me")
        assertTrue(rows.toString(), rows.any { it is Row.Connect && it.device == locked })
        assertEquals(listOf(Step.Restricted), Outputs.pick(Row.Connect(locked, false), OutputDevice.THIS_PHONE, speaker))
        assertEquals(5000L, Outputs.REFETCH_MS)
    }
    // ---- Siren 링크 (docs/SIREN_LINK_PLAN.md §5)

    private val tab = com.oneuibook.siren.next.core.ffi.Peer("bbbbbbbb2", "탭 S10+", "TABLET", spotifyDevice = "tabweb", title = "Idol", playing = true)
    private val tabConnect = Device("tabweb", "Siren Next (갤럭시 탭 S10+)", "Computer")
    private val remoteOfTab = OutputDevice("bbbbbbbb2", "탭 S10+", Kind.SIREN, "TABLET")

    @Test fun mySirensComeAfterThisPhonesRoutesAndAreNotListedTwice() {
        val rows = Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(tabConnect, tv), "me", sirens = listOf(tab))
        assertEquals(listOf(Row.Local(null, true), Row.Siren(tab, false), Row.Connect(tv, false), Row.FindBluetooth), rows)
        assertTrue(Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(tv), "me").none { it is Row.Siren })
    }

    /**
     * 2.11.1 (user 12-15 "와이파이 없는데 저새끼가 왜 떠", the 폴드 울트라 on mobile data): the S20's Siren is not in reach
     * of the link, and its own Connect device is not listed either; one playing now still is, checked.
     */
    @Test fun anotherSirensConnectDeviceIsNotListedOutOfTheLinksReach() {
        val s20 = Device("s20web", "Siren Next (승원의 S20+)", "Smartphone")
        val release = Device("relweb", "Siren (갤럭시 탭 S10+)", "Computer")
        val rows = Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(s20, release, tv), "me")
        assertEquals(listOf(Row.Connect(tv, false)), rows.filterIsInstance<Row.Connect>())
        val onS20 = OutputDevice("s20web", s20.name, Kind.CONNECT, "Smartphone")
        assertEquals(listOf(Row.Connect(s20, true), Row.Connect(tv, false)),
            Outputs.rows(onS20, listOf(speaker), speaker, listOf(s20, tv), "me").filterIsInstance<Row.Connect>())
        assertFalse(Outputs.sirenDevice("Sirens of Titan"))
        assertTrue(Outputs.sirenDevice("Siren Next") && Outputs.sirenDevice("Siren (Galaxy Z Fold6)"))
        // (3.11.0: the test app's new name; what this very build registers is known too)
        val test = Device("s20web", "Siren 테스트 (승원의 S20+)", "Smartphone")
        assertEquals(listOf(Row.Connect(tv, false)),
            Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(test, tv), "me").filterIsInstance<Row.Connect>())
        assertTrue(Outputs.sirenDevice(com.oneuibook.siren.next.spotify.DeviceNames.sirenPrefix(com.oneuibook.siren.next.BuildConfig.APPLICATION_ID) + " (Galaxy Tab S10+)"))
    }

    /** 12-26 (user, the PC's list): a browser's web player is a row only while it plays. */
    @Test fun aBrowserLeftOpenIsNotListed() {
        val web = Device("web", "Web Player (Microsoft Edge)", "Computer")
        fun connect(output: OutputDevice) = Outputs.rows(output, listOf(speaker), speaker, listOf(web, tv), "me").filterIsInstance<Row.Connect>()
        assertEquals(listOf(Row.Connect(tv, false)), connect(OutputDevice.THIS_PHONE))
        assertEquals(listOf(Row.Connect(web, true), Row.Connect(tv, false)), connect(OutputDevice("web", web.name, Kind.CONNECT, "Computer")))
        assertTrue(Outputs.webPlayer("Web Player") && !Outputs.webPlayer("Web Players"))
    }

    /** 12-26: Spotify's own app on a Siren's device has that device's name: it stands there once, marked while that app plays. */
    @Test fun aDeviceStandsThereOnceThoughSpotifysAppIsOnItToo() {
        val its = Device("tabapp", "탭 s10+ ", "Tablet")
        fun rows(output: OutputDevice) = Outputs.rows(output, listOf(speaker), speaker, listOf(its, tv), "me", sirens = listOf(tab))
            .filter { it is Row.Siren || it is Row.Connect }
        assertEquals(listOf(Row.Siren(tab, false), Row.Connect(tv, false)), rows(OutputDevice.THIS_PHONE))
        val playing = OutputDevice("tabapp", its.name, Kind.CONNECT, "Tablet")
        assertEquals(listOf(Row.Siren(tab, true), Row.Connect(tv, false)), rows(playing))
        // (its Siren can still be given the song; the one this phone is already the remote of is not asked again)
        assertEquals(listOf(Step.Hand(tab)), Outputs.pick(Row.Siren(tab, true), playing, speaker))
        assertEquals(emptyList<Step>(), Outputs.pick(Row.Siren(tab, true), remoteOfTab, speaker))
    }

    /** 2.10.3 (user 12-14 screenshot): "다른 기기가 없어요" is not said under the user's other Sirens; the request limit still is. */
    @Test fun noOtherDevicesIsNotSaidUnderMySirens() {
        val rows = Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(tabConnect), "me", sirens = listOf(tab))
        assertTrue(rows.toString(), rows.none { it is Row.ConnectNote })
        assertTrue(Row.ConnectNote(true) in Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, emptyList(), "me", connectLimited = true, sirens = listOf(tab)))
        assertTrue(Row.ConnectNote(false) in Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, emptyList(), "me"))
    }

    @Test fun theSirenThisIsTheRemoteOfIsChecked() {
        val rows = Outputs.rows(remoteOfTab, listOf(speaker), speaker, null, "me", spotify = false, sirens = listOf(tab))
        assertEquals(Row.Siren(tab, true), rows.first { it is Row.Siren })
        assertTrue(rows.filterIsInstance<Row.Local>().none { it.current })
        assertEquals("탭 S10+", Outputs.label(remoteOfTab, speaker).name)
        assertEquals(Glyph.DEVICE_TABLET, Outputs.label(remoteOfTab, speaker).glyph)
    }

    /** 12-23: the Siren that left the Wi-Fi and came back stood checked in the list, so a tap on it did nothing. */
    @Test fun aSirenThatWentAwayIsOneToPickAgain() {
        val rows = Outputs.rows(remoteOfTab, listOf(speaker), speaker, null, "me", spotify = false, sirens = listOf(tab), sirenLost = true)
        val row = rows.first { it is Row.Siren }
        assertEquals(Row.Siren(tab, false), row)
        assertEquals(listOf(Step.Hand(tab)), Outputs.pick(row, remoteOfTab, speaker))
    }

    @Test fun sirenPicks() {
        // something here: it goes there; nothing here: that Siren's remote; nothing anywhere: nothing
        assertEquals(listOf(Step.Hand(tab)), Outputs.pick(Row.Siren(tab, false), OutputDevice.THIS_PHONE, speaker))
        assertEquals(listOf(Step.Attach(tab)), Outputs.pick(Row.Siren(tab, false), OutputDevice.THIS_PHONE, speaker, somethingHere = false))
        assertEquals(emptyList<Step>(), Outputs.pick(Row.Siren(tab.copy(title = "", playing = false), false), OutputDevice.THIS_PHONE, speaker, somethingHere = false))
        // it plays and the song here is paused (a queue brought back after a restart): that Siren's remote, its music stays
        assertEquals(listOf(Step.Attach(tab)), Outputs.pick(Row.Siren(tab, false), OutputDevice.THIS_PHONE, speaker, playing = false))
        // paused on both, or a song shown there that does not play: the one here goes there, as ever
        assertEquals(listOf(Step.Hand(tab.copy(playing = false))), Outputs.pick(Row.Siren(tab.copy(playing = false), false), OutputDevice.THIS_PHONE, speaker, playing = false))
        // a remote, its song paused over there: that song goes to the one picked, as ever
        assertEquals(listOf(Step.Hand(tab)), Outputs.pick(Row.Siren(tab, false), remoteOfTab.copy(id = "another"), speaker, playing = false))
        // the one already playing: nothing; this phone while the tab's remote: it comes back (never Spotify's take-here)
        assertEquals(emptyList<Step>(), Outputs.pick(Row.Siren(tab, true), remoteOfTab, speaker))
        assertEquals(listOf(Step.GiveBack), Outputs.pick(Row.Local(null, false), remoteOfTab, speaker))
        assertEquals(listOf(Step.GiveBack, Step.SystemRoute(buds)), Outputs.pick(Row.Local(buds, false), remoteOfTab, speaker))
    }

    // ---- one row for a device (docs/DEVICE_LIST_PLAN.md; user 12-26, a list with one PC in two rows: "ㅇㅇ 그쪽 정리", "아 갤북은 따로네")

    private fun pc(name: String = "거실PC", device: String = "", told: String = "", id: String = "0000pcpc1") =
        com.oneuibook.siren.next.core.ffi.Peer(id, name, "PC", spotifyDevice = device, spotifyName = told)
    // (its two players: one name, an id and a kind each)
    private val web = Device("pcweb", "Siren PC (6167)", "Computer")
    private val hifi = Device("pchifi", "Siren PC (6167)", "Speaker")
    private val laptop = Device("lap", "MY-LAPTOP", "Computer")
    private fun Device.plays() = OutputDevice(id, name, Kind.CONNECT, type)
    private fun list(output: OutputDevice, sirens: List<com.oneuibook.siren.next.core.ffi.Peer>, vararg connect: Device) =
        Outputs.rows(output, listOf(speaker), speaker, connect.toList(), "me", sirens = sirens)
    private fun others(rows: List<Row>) = rows.filter { it is Row.Siren || it is Row.Connect }

    @Test fun aPcWithBothItsPlayersIsOneRow() {
        for (p in listOf(pc(told = "Siren PC (6167)"), pc(device = "pchifi", told = "Siren PC (6167)"), pc(device = "pcweb", told = "Siren PC (6167)"), pc())) {
            assertEquals(listOf(Row.Siren(p, false), Row.Connect(laptop, false)), others(list(OutputDevice.THIS_PHONE, listOf(p), web, hifi, laptop)))
            // (whichever of them plays, that one row is checked, and only it; picked again it does nothing, for the song is there)
            for (d in listOf(web, hifi)) {
                val rows = list(d.plays(), listOf(p), web, hifi, laptop)
                assertEquals(listOf(Row.Siren(p, true, player = true), Row.Connect(laptop, false)), others(rows))
                assertEquals(1, rows.count { it.current })
                assertEquals(emptyList<Step>(), Outputs.pick(rows.first { it is Row.Siren }, d.plays(), speaker))
                assertEquals(emptyList<Step>(), Outputs.pick(rows.first { it is Row.Siren }, d.plays(), speaker, somethingHere = false))
            }
        }
        // (told by its id alone, whatever it is called)
        val named = Device("x1", "Siren PC (ABCD)", "Speaker")
        assertEquals(listOf(Row.Siren(pc(device = "x1"), true, player = true)), others(list(named.plays(), listOf(pc(device = "x1")), named)))
    }

    /** A device must never be missing: of two that go by one name neither is taken for it. */
    @Test fun aNameTwoSirensHaveTellsNothing() {
        val a = pc(told = "Siren PC (6167)"); val b = pc(told = "Siren PC (6167)", device = "pcweb", id = "0000pcpc2")
        assertEquals(listOf(Row.Siren(a, false), Row.Siren(b, false), Row.Connect(hifi, false)), others(list(OutputDevice.THIS_PHONE, listOf(a, b), web, hifi)))
        val rows = list(hifi.plays(), listOf(a, b), web, hifi)
        assertEquals(listOf(Row.Siren(a, false), Row.Siren(b, false), Row.Connect(hifi, true)), others(rows))
        assertEquals(1, rows.count { it.current })
        assertEquals(listOf(Row.Siren(a, false), Row.Siren(b, true, player = true), Row.Connect(hifi, false)), others(list(web.plays(), listOf(a, b), web, hifi)))
        // (two older ones too)
        assertEquals(1, others(list(OutputDevice.THIS_PHONE, listOf(pc(), pc(id = "0000pcpc2")), web)).count { it is Row.Connect })
    }

    /** PCs up to 0.14.0 do not tell the name: it follows from the PC's own. */
    @Test fun anOlderPcIsKnownByItsWindowsName() {
        val plain = Device("d", "Siren PC (ROOM-PC)", "Speaker")
        assertEquals(listOf(Row.Siren(pc("ROOM-PC"), true, player = true)), others(list(plain.plays(), listOf(pc("ROOM-PC")), plain)))
        // (the user gave it another name in Siren: two rows, as before, and none missing)
        val renamed = pc("책상")
        assertEquals(listOf(Row.Siren(renamed, false), Row.Connect(hifi, true)), others(list(hifi.plays(), listOf(renamed), hifi)))
        // (no phone is a PC, and one that tells its name is asked nothing else)
        assertEquals(1, others(list(OutputDevice.THIS_PHONE, listOf(pc().copy(form = "PHONE")), web)).count { it is Row.Connect })
        assertEquals(1, others(list(OutputDevice.THIS_PHONE, listOf(pc(told = "Siren PC (OTHER)")), web)).count { it is Row.Connect })
    }

    @Test fun aSirenPcOutOfTheLinksReachAndAnotherPcKeepTheirRows() {
        val rows = list(OutputDevice.THIS_PHONE, emptyList(), web, Device("s20web", "Siren 테스트 (승원의 S20+)", "Computer"), laptop)
        assertEquals(listOf(Row.Connect(web, false), Row.Connect(laptop, false)), others(rows))
        assertEquals(Glyph.DEVICE_PC, Outputs.connectGlyph(hifi.type, hifi.name))
        assertEquals(listOf(Step.Transfer(web)), Outputs.pick(Row.Connect(web, false), OutputDevice.THIS_PHONE, speaker))
        assertTrue(Row.Connect(laptop, true) in list(laptop.plays(), listOf(pc(told = "Siren PC (6167)")), web, laptop))
    }

    /** User 12-27, "Siren PC (…)" in one place of the player and the PC's own name in another: every place asks for the one name. */
    @Test fun aDeviceHasOneNameEverywhere() {
        for ((sirens, name) in listOf(listOf(pc(told = "Siren PC (6167)")) to pc().name, emptyList<com.oneuibook.siren.next.core.ffi.Peer>() to "Siren PC (6167)"))
            for (d in listOf(web, hifi)) {
                assertEquals(name, Outputs.nameOf(d.plays(), sirens, emptyList()))
                assertEquals(name, Outputs.label(d.plays(), speaker, sirens = sirens).name)
                assertEquals(name, RemoteRoute.spot(d.plays(), sirens)!!.name)
            }
        assertEquals("", Outputs.nameOf(OutputDevice.THIS_PHONE, listOf(pc()), emptyList()))
    }

    // ---- a PC the link does not reach (user 12-27, two screenshots: each of two PCs is "Siren PC (…)" in the other's list)

    private fun friend(name: String, connect: String, device: String = "", id: String = "0000pcpc1") = Friend(id, name, "PC", device, connect)
    private fun near(output: OutputDevice, friends: List<Friend>, vararg connect: Device) =
        others(Outputs.rows(output, listOf(speaker), speaker, connect.toList(), "me", friends = friends)).map { it as Row.Connect }

    /** It goes by its own name in its row and under the player, once, and Spotify moves the song there. */
    @Test fun aPcOnlyHeardOfHasItsOwnName() {
        val f = friend("거실PC", "Siren PC (6167)")
        for (known in listOf(f, f.copy(spotifyName = "", spotifyDevice = "pcweb"))) {
            val r = near(OutputDevice.THIS_PHONE, listOf(known), web, laptop)
            assertEquals(listOf("거실PC", "MY-LAPTOP"), r.map { it.name })
            assertEquals(Glyph.DEVICE_PC, r[0].glyph)
            assertEquals(listOf(Step.Transfer(web)), Outputs.pick(r[0], OutputDevice.THIS_PHONE, speaker))
        }
        for (d in listOf(web, hifi)) {
            assertEquals(listOf("거실PC" to true), near(d.plays(), listOf(f), web, hifi).map { it.name to it.current })
            assertEquals("거실PC", Outputs.nameOf(d.plays(), emptyList(), listOf(f)))
            Outputs.label(d.plays(), speaker, friends = listOf(f)).let { assertEquals("거실PC" to Glyph.DEVICE_PC, it.name to it.glyph) }
        }
        // (in reach, it is the Siren's row as before)
        assertEquals(listOf(Row.Siren(pc(told = "Siren PC (6167)"), false)),
            others(Outputs.rows(OutputDevice.THIS_PHONE, listOf(speaker), speaker, listOf(web), "me", sirens = listOf(pc(told = "Siren PC (6167)")), friends = listOf(f))))
    }

    /** Its Siren's player and Spotify's own app there, which goes by the PC's name: one row, the one that plays before the Siren's. */
    @Test fun aPcOnlyHeardOfIsOneRow() {
        val siren = Device("lapweb", "Siren PC (MY-LAPTOP)", "Computer")
        for (friends in listOf(emptyList<Friend>(), listOf(friend("MY-LAPTOP", siren.name)), listOf(friend("노트북", siren.name)))) {
            assertEquals(listOf(siren), near(OutputDevice.THIS_PHONE, friends, laptop, siren).map { it.device })
            assertEquals(listOf(siren), near(siren.plays(), friends, laptop, siren).map { it.device })
            assertEquals(listOf(laptop), near(laptop.plays(), friends, laptop, siren).map { it.device })
        }
        // (two TVs of one name are two)
        assertEquals(2, near(OutputDevice.THIS_PHONE, emptyList(), Device("t1", "TV", "TV"), Device("t2", "TV", "TV")).size)
    }

    /** Never on a guess: a code says nothing, and neither does a name two of them have. */
    @Test fun aPcNobodyToldOfKeepsItsCode() {
        val a = friend("거실PC", web.name); val b = friend("서재PC", web.name, id = "0000pcpc2")
        for (friends in listOf(emptyList<Friend>(), listOf(a, b))) assertEquals(listOf("Siren PC (6167)"), near(OutputDevice.THIS_PHONE, friends, web).map { it.name })
        // (one device under an older id of its own and its new one is one)
        assertEquals("거실PC", near(OutputDevice.THIS_PHONE, listOf(a, a.copy(id = "0000pcpc3")), web).single().name)
        assertEquals("MY-LAPTOP", Outputs.nameOf(Device("l", "Siren PC (MY-LAPTOP)", "Speaker").plays(), emptyList(), emptyList()))
    }

    /** The name under the player is the row's, and so is the icon. */
    @Test fun theLabelIsTheRowOfTheListThatPlays() {
        for (d in listOf(web, hifi)) for (p in listOf(pc(), pc(told = "Siren PC (6167)")))
            Outputs.label(d.plays(), speaker, sirens = listOf(p, tab)).let { assertEquals("거실PC" to Glyph.DEVICE_PC, it.name to it.glyph) }
        Outputs.label(hifi.plays(), speaker, sirens = listOf(tab)).let { assertEquals("Siren PC (6167)" to Glyph.DEVICE_PC, it.name to it.glyph) }
        assertEquals("Living room TV", Outputs.label(connectTv, buds, sirens = listOf(pc(), tab)).name)
        assertEquals("탭 S10+", Outputs.label(remoteOfTab, speaker, sirens = listOf(pc(), tab)).name)
    }
}
