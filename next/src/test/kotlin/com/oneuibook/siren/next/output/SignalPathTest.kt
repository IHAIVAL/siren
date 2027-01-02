package com.oneuibook.siren.next.output

import android.media.AudioFormat
import com.oneuibook.siren.next.R
import com.oneuibook.siren.next.output.SignalFacts.Offer
import com.oneuibook.siren.next.output.SignalFacts.Opened
import com.oneuibook.siren.next.output.SignalFacts.Out
import com.oneuibook.siren.next.output.SignalFacts.Settings
import com.oneuibook.siren.next.output.SignalFacts.Song
import com.oneuibook.siren.next.output.SignalFacts.Volume
import com.oneuibook.siren.next.output.SignalFacts.Wired
import com.oneuibook.siren.next.output.SignalPath.Mark
import com.oneuibook.siren.next.state.OutputDevice.Kind
import com.oneuibook.siren.next.state.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** docs/WIRED_LOSSLESS_PLAN.md W1: the page says what was read of the sound's way out, and that the rest is not known. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ko")
class SignalPathTest {
    private val c = RuntimeEnvironment.getApplication()
    private fun s(res: Int, vararg a: Any) = c.getString(res, *a)
    private fun path(f: SignalFacts) = SignalPath.of(f) { res, a -> c.getString(res, *a) }

    private val cd = Quality("FLAC", 0, 16, 44.1f)
    private val hiRes = Quality("FLAC", 0, 24, 96f)
    private val dac = Wired(7, "Test DAC", usb = true, rates = listOf(44_100, 48_000, 96_000, 384_000),
        encodings = listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_32BIT), channels = listOf(2), offers = emptyList())
    /** A CD song through a USB DAC, nothing in the way. */
    private val clean = SignalFacts(Song.FILE, quality = cd, engine = SignalFacts.Engine.CORE, trackHz = 44_100, volume = Volume(15, 15, 0f), mixerHz = 48_000,
        opened = Opened(44_100, AudioFormat.ENCODING_PCM_32BIT, 2), out = Out(Kind.USB, "Test DAC", id = 7), wired = listOf(dac), sdk = 36, android = "16")

    private fun SignalPath.step(tag: Int, vararg a: Any) = steps.single { it.tag == s(tag, *a) }

    @Test fun theSameRateIsAsFarAsAnAppCanSee() {
        val p = path(clean)
        assertEquals(s(R.string.sig_same), p.head.value)
        assertEquals("blue, not green: the phone's inside is not seen", Mark.PART, p.head.mark)
        assertTrue(p.head.note, "44.1kHz" in p.head.note)
        assertEquals("FLAC · 44.1kHz / 16bit", p.step(R.string.sig_source).value)
        assertEquals(Mark.OK, p.step(R.string.sig_siren).mark)
        assertEquals("100% (0.0dB)", p.step(R.string.sig_volume).value)
        assertEquals("44.1kHz · 32bit로 열림", p.step(R.string.sig_android).value)
        assertEquals("the hop inside the phone is never said to be known", Mark.UNSEEN, p.step(R.string.sig_inside_usb, s(R.string.this_phone)).mark)
        assertEquals("Test DAC · 최대 384kHz / 32bit", p.step(R.string.bpa_step_output).value)
        assertEquals("nor the rate the DAC runs at", s(R.string.sig_device_usb_note), p.step(R.string.bpa_step_output).note)
    }

    @Test fun aSongAndroidConvertsIsSaidWithBothRates() {
        val p = path(clean.copy(opened = Opened(48_000, AudioFormat.ENCODING_PCM_32BIT, 2)))
        assertEquals(s(R.string.sig_converted), p.head.value)
        assertEquals("곡은 44.1kHz인데 나가면서 48kHz로 바뀝니다.", p.head.note)
        assertEquals(Mark.CHANGED, p.step(R.string.sig_android).mark)
        assertEquals("44.1kHz에서 48kHz로", p.step(R.string.sig_android).value)
    }

    /** 폴드 울트라 with a Rhodium DAC, 12-24: "Android's output: 48000 Hz" was the speaker's, and said of the DAC. */
    @Test fun thePhonesGeneralOutputSaysNothingOfAUsbDeviceOrBluetooth() {
        for (mixer in listOf(44_100, 48_000)) {
            val p = path(clean.copy(mixerHz = mixer, opened = null))
            assertEquals(s(R.string.sig_unknown), p.head.value)
            assertEquals(Mark.UNSEEN, p.step(R.string.sig_android).mark)
            assertEquals(s(R.string.sig_not_known), p.step(R.string.sig_android).value)
            assertEquals(Mark.UNSEEN, path(clean.copy(mixerHz = mixer, opened = null, out = Out(Kind.BLUETOOTH, "Buds"), wired = emptyList())).step(R.string.sig_android).mark)
        }
        for (kind in listOf(Kind.THIS_PHONE, Kind.WIRED)) {
            val p = path(clean.copy(mixerHz = 44_100, opened = null, out = Out(kind), wired = emptyList()))
            assertEquals("it is the speaker's and the 3.5 mm plug's", "44.1kHz 그대로", p.step(R.string.sig_android).value)
            assertEquals(s(R.string.sig_same), p.head.value)
            assertEquals("what was measured goes before it", "44.1kHz에서 48kHz로",
                path(clean.copy(mixerHz = 44_100, opened = Opened(48_000, AudioFormat.ENCODING_PCM_16BIT, 2), out = Out(kind), wired = emptyList())).step(R.string.sig_android).value)
        }
    }

    @Test fun whatAndroidOpenedIsToldWithItsBits() {
        fun step(q: Quality, o: Opened) = path(clean.copy(quality = q, trackHz = (q.khz * 1000).toInt(), opened = o)).step(R.string.sig_android)
        assertEquals("96kHz · 24bit로 열림", step(hiRes, Opened(96_000, AudioFormat.ENCODING_PCM_24BIT_PACKED, 2)).value)
        assertEquals("a format without a name here", "96kHz로 열림", step(hiRes, Opened(96_000, 0, 2)).value)
        val narrow = step(hiRes, Opened(96_000, AudioFormat.ENCODING_PCM_16BIT, 2))
        assertEquals("16 bits do not hold a 24-bit song", Mark.CHANGED, narrow.mark)
        assertEquals(s(R.string.sig_android_bits_note), narrow.note)
        assertEquals(Mark.OK, step(cd, Opened(44_100, AudioFormat.ENCODING_PCM_16BIT, 2)).mark)
        assertEquals("more than 24 bits are not asked for", Mark.OK, step(Quality("WAV", 0, 32, 96f), Opened(96_000, AudioFormat.ENCODING_PCM_FLOAT, 2)).mark)
        val r = SignalPath.report(clean)
        assertTrue(r, "Android opened: 44100 Hz 32, 2 ch\nphone's general output: 48000 Hz\n" in r)
        assertTrue("Android opened: not known\n" in SignalPath.report(clean.copy(opened = null)))
    }

    /** 폴드 울트라, 12-24: 0.044668354 at 7 of 15, shown as "0.0dB, not reduced". */
    @Test fun aVolumeToldAsAFactorIsMadeDb() {
        assertEquals(-27f, SignalPath.db(0.044668354f, 1f)!!, 0.01f)
        assertEquals("the loudest step", 0f, SignalPath.db(1f, 1f)!!, 0f)
        assertEquals("dB as Android means it", -12.5f, SignalPath.db(-12.5f, 0f)!!, 0f)
        assertEquals(0f, SignalPath.db(0f, 0f)!!, 0f)
        assertEquals("silence", Float.NEGATIVE_INFINITY, SignalPath.db(0f, 1f)!!, 0f)
        assertEquals("less than nothing is dB whatever the loudest is", -3f, SignalPath.db(-3f, 1f)!!, 0f)
        for (unclear in listOf(null to 1f, Float.NaN to 1f, 0.04f to null, 0.04f to Float.NaN, 0.04f to 0f)) assertEquals("$unclear", null, SignalPath.db(unclear.first, unclear.second))
        val v = Volume(7, 15, SignalPath.db(0.044668354f, 1f))
        assertFalse("it is turned down", v.full)
        assertEquals("47% (-27.0dB)", path(clean.copy(volume = v)).step(R.string.sig_volume).value)
        assertEquals(Mark.CHANGED, path(clean.copy(volume = v)).step(R.string.sig_volume).mark)
    }

    @Test fun aSongFittedToTheOneBeforeIsSirensOwnDoing() {
        val p = path(clean.copy(quality = hiRes, trackHz = 44_100))
        assertEquals("곡은 96kHz인데 나가면서 44.1kHz로 바뀝니다.", p.head.note)
        assertEquals("44.1kHz에 맞춤", p.step(R.string.sig_siren).value)
        assertEquals("Android passes on what it was given", Mark.OK, p.step(R.string.sig_android).mark)
    }

    @Test fun settingsThatChangeTheSoundAreNamed() {
        val p = path(clean.copy(set = Settings(crossfadeS = 5, gain = 0.5f, balance = -10, pauseFade = true), volume = Volume(7, 15, -12.34f)))
        assertEquals(s(R.string.sig_set), p.head.value)
        val siren = p.step(R.string.sig_siren)
        assertEquals("음량 평준화 -6.0dB · 밸런스 L 10% · 크로스페이드 5초 · 일시정지 페이드", siren.value)
        assertEquals(s(R.string.sig_siren_on_note), siren.note)
        assertEquals("47% (-12.3dB)", p.step(R.string.sig_volume).value)
        assertEquals(Mark.CHANGED, p.step(R.string.sig_volume).mark)
        assertEquals("only at the ends", s(R.string.sig_siren_ends_note), path(clean.copy(set = Settings(crossfadeS = 5))).step(R.string.sig_siren).note)
    }

    @Test fun lossyBluetoothSpotifyAwayAndNothing() {
        val aac = path(clean.copy(song = Song.YTM, quality = Quality("AAC", 256, 0, 44.1f)))
        assertEquals(s(R.string.sig_lossy), aac.head.value)
        assertEquals("AAC · 256kbps · 44.1kHz", aac.step(R.string.sig_source).value)

        val bt = path(clean.copy(out = Out(Kind.BLUETOOTH, "내 버즈", "SSC · 24bit / 48kHz"), wired = emptyList()))
        assertEquals(s(R.string.sig_bt), bt.head.value)
        assertEquals("내 버즈 · SSC · 24bit / 48kHz", bt.step(R.string.bpa_step_output).value)

        val spotify = path(SignalFacts(Song.SPOTIFY, engine = SignalFacts.Engine.WEB, mixerHz = 48_000, set = Settings(crossfadeS = 5)))
        assertEquals(Mark.UNSEEN, spotify.head.mark)
        assertEquals(Mark.UNSEEN, spotify.step(R.string.sig_source).mark)
        assertEquals("Siren's settings do not reach Spotify's player", s(R.string.sig_siren_past), spotify.step(R.string.sig_siren).value)
        assertEquals("48kHz", spotify.step(R.string.sig_android).value)

        val away = path(SignalFacts(Song.AWAY, away = "거실 TV"))
        assertTrue(away.head.note, "거실 TV" in away.head.note)
        assertTrue("nothing of this phone's is told for it", away.steps.isEmpty())
        assertEquals(s(R.string.sig_none), path(SignalFacts()).head.value)
        assertTrue(path(SignalFacts()).steps.isEmpty())
    }

    @Test fun whatWasNotReadIsNotGuessed() {
        val p = path(clean.copy(quality = null, mixerHz = 0, opened = null, volume = null, trackHz = 0))
        assertEquals(s(R.string.sig_unknown), p.head.value)
        for (tag in listOf(R.string.sig_source, R.string.sig_volume, R.string.sig_android)) assertEquals(s(tag), Mark.UNSEEN, p.step(tag).mark)
        assertEquals("Android's own player: Siren does not see its samples", Mark.UNSEEN, path(clean.copy(engine = SignalFacts.Engine.PHONE, trackHz = 0)).step(R.string.sig_siren).mark)
    }

    private fun offers(vararg o: Offer) = path(clean.copy(wired = listOf(dac.copy(offers = o.toList())))).wired.single()
    private fun SignalPath.Diagnosis.row(tag: Int) = rows.single { it.tag == s(tag) }

    @Test fun aPhoneThatOffersBitPerfect() {
        val d = offers(Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, true), Offer(96_000, AudioFormat.ENCODING_PCM_24BIT_PACKED, 2, true), Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, false))
        assertEquals("Test DAC", d.name)
        assertEquals(s(R.string.sig_wired_exact), d.head.value)
        assertEquals(Mark.OK, d.head.mark)
        assertEquals("44.1 · 96kHz / 16 · 24bit", d.row(R.string.sig_row_exact).value)
        assertEquals("48kHz / 16bit", d.row(R.string.sig_row_own).value)
        assertEquals(Mark.YES, d.row(R.string.sig_row_cd).mark)
    }

    @Test fun bitPerfectOnlyAtTheDacsTopRateIsNotForCdSongs() {
        val d = offers(Offer(384_000, AudioFormat.ENCODING_PCM_32BIT, 2, true), Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, false))
        assertEquals(Mark.PART, d.head.mark)
        assertEquals(s(R.string.sig_wired_exact_no_cd_note, s(R.string.this_phone)), d.head.note)
        assertEquals("384kHz / 32bit", d.row(R.string.sig_row_exact).value)
    }

    @Test fun aPhoneThatOffersOnlyMixedOutputs() {
        val with = offers(Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, false), Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, false))
        assertEquals(s(R.string.sig_wired_rates), with.head.value)
        assertEquals(Mark.PART, with.head.mark)
        assertEquals(Mark.NO, with.row(R.string.sig_row_exact).mark)
        assertEquals(s(R.string.sig_no), with.row(R.string.sig_row_exact).value)

        val without = offers(Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, false))
        assertEquals(s(R.string.sig_wired_nothing), without.head.value)
        assertEquals("no 44.1: a CD song is converted", s(R.string.sig_wired_no_cd_note, s(R.string.this_phone)), without.head.note)
        assertEquals(Mark.NO, without.row(R.string.sig_row_cd).mark)
    }

    @Test fun aPhoneThatOffersNothing() {
        val d = offers()
        assertEquals(s(R.string.sig_wired_nothing), d.head.value)
        assertEquals(listOf(Mark.NO, Mark.NO, Mark.OK, Mark.OK), d.rows.map { it.mark })
        assertEquals("what the DAC takes is told all the same", "44.1 · 48 · 96 · 384kHz / 16 · 32bit", d.row(R.string.sig_row_takes).value)
        assertEquals("Android 16", d.row(R.string.this_phone).value)
        assertTrue("a tablet is called one", s(R.string.this_tablet) in path(clean.copy(tablet = true)).wired.single().head.note)
    }

    @Test fun whenItCouldNotBeAsked() {
        fun head(w: Wired) = path(clean.copy(wired = listOf(w))).wired.single().head
        assertEquals(s(R.string.sig_wired_old), head(dac.copy(offers = null)).value)
        assertEquals("a refusal is not a no", Mark.UNSEEN, head(dac.copy(offers = null, trouble = "SecurityException")).mark)
        assertEquals(s(R.string.sig_wired_analog), head(dac.copy(usb = false, offers = null)).value)
        assertTrue("no wired gear, no diagnosis", path(clean.copy(wired = emptyList())).wired.isEmpty())
    }

    @Test fun theSongsOwnFormatIsLookedUpWithItsBits() {
        fun song(q: Quality, vararg o: Offer) = path(clean.copy(quality = q, trackHz = 96_000, wired = listOf(dac.copy(offers = o.toList())))).wired.single().rows.firstOrNull { it.tag == s(R.string.sig_row_song) }
        assertEquals("96kHz in 16 bits does not carry a 24-bit song", Mark.NO, song(hiRes, Offer(96_000, AudioFormat.ENCODING_PCM_16BIT, 2, true))!!.mark)
        assertEquals("a float carries 24 bits whole", Mark.YES, song(hiRes, Offer(96_000, AudioFormat.ENCODING_PCM_FLOAT, 2, false))!!.mark)
        assertEquals("a CD song has its own row already", null, song(cd, Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, true)))
    }

    @Test fun theLinesToSendHoldNothingPersonal() {
        val r = SignalPath.report(clean.copy(out = Out(Kind.BLUETOOTH, "맨하탄의 버즈", "SSC · 24bit / 48kHz"),
            wired = listOf(dac.copy(offers = listOf(Offer(44_100, AudioFormat.ENCODING_PCM_16BIT, 2, true), Offer(48_000, AudioFormat.ENCODING_PCM_16BIT, 2, true))))))
        assertFalse(r, "맨하탄" in r)
        assertTrue(r, "goes to: bluetooth, SSC · 24bit / 48kHz" in r)
        assertTrue(r, "USB: Test DAC\n  takes: [44100, 48000, 96000, 384000], [16, 32], channels [2]\n  44100 offered by the phone: yes\n  BIT_PERFECT offered by the phone: yes\n" +
            "  offered, bit-perfect: 16 2 ch [44100, 48000]\n  offered, own rate, mixed: none" in r)
        assertFalse("nor where a song plays instead", "거실" in SignalPath.report(SignalFacts(Song.AWAY, away = "거실 TV")))
        assertTrue("\"none\" and \"could not ask\" are told apart", SignalPath.report(clean.copy(wired = listOf(dac.copy(offers = null, trouble = "SecurityException")))).let { "BIT_PERFECT offered by the phone: not known" in it && "bit-perfect: asking failed, SecurityException" in it })
        assertTrue("bit-perfect: not asked" in SignalPath.report(clean.copy(wired = listOf(dac.copy(offers = null)))))
    }

    /** Another app told a DAC's top rate as the rate now, and called it bit-perfect. */
    @Test fun theDacsOwnRatesAreNeverTheRateNow() {
        val p = path(clean.copy(wired = listOf(dac.copy(rates = listOf(384_000)))))
        assertFalse("384" in p.head.note)
        assertEquals("44.1kHz · 32bit로 열림", p.step(R.string.sig_android).value)
        val r = SignalPath.report(clean.copy(wired = listOf(dac.copy(rates = listOf(44_100, 384_000), offers = listOf(Offer(384_000, AudioFormat.ENCODING_PCM_32BIT, 2, false)),
            profiles = listOf(SignalFacts.Profile(AudioFormat.ENCODING_PCM_32BIT, listOf(384_000, 44_100))))), usb = listOf("1234:abcd Maker, Test DAC")))
        assertTrue("what the DAC takes and what the phone offers for it are told apart: $r", "takes: [44100, 384000]" in r && "44100 offered by the phone: no" in r && "BIT_PERFECT offered by the phone: no" in r)
        assertTrue(r, "takes, by format: 32 [44100, 384000]" in r && "USB audio device: 1234:abcd Maker, Test DAC" in r)
    }

    /** Every name of the page in each language, filled in without an error, and none left in another one. */
    @Test fun allThreeLanguagesHaveEveryName() {
        val names = R.string::class.java.fields.filter { it.name.startsWith("sig_") }
        assertTrue("${names.size}", names.size > 75)
        fun of(lang: String) = c.createConfigurationContext(android.content.res.Configuration(c.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(lang)) })
        val (ko, en, ja) = listOf("ko", "en", "ja").map(::of)
        val digits = Regex("""%\d\$[sd]""")
        for (n in names) {
            val id = n.getInt(null)
            val (k, e, j) = listOf(ko, en, ja).map { it.resources.getText(id).toString() }
            assertEquals(n.name + " takes the same values", digits.findAll(k).map { it.value }.toSet(), digits.findAll(e).map { it.value }.toSet())
            assertEquals(n.name + " takes the same values", digits.findAll(k).map { it.value }.toSet(), digits.findAll(j).map { it.value }.toSet())
            assertTrue(n.name + ": " + e, e.none { it in '가'..'힣' || it in 'ぁ'..'ヿ' })
            assertTrue(n.name + ": " + j, j.none { it in '가'..'힣' })
            if (k.any { it in '가'..'힣' }) { assertFalse(n.name, k == e); assertFalse(n.name, k == j) }
        }
    }

    // ---------------------------------------------------------------- 유선 무손실 (13.3)

    private val want = WiredLossless.Want(7, Offer(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, false))
    private val acts = WiredLossless.State(on = true, usb = true, acting = true, want = want, opened = Opened(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, 7), there = true, plain = true)
    /** The same song with the switch on; the settings that change the sound are on too, and off for as long. */
    private val lossless = clean.copy(set = Settings(crossfadeS = 6, gain = 0.5f, balance = 20, pauseFade = true), untouched = true, lossless = acts, volume = Volume(7, 15, -27f))

    @Test fun wiredLosslessSaysWhatWasAskedAndMeasured() {
        val p = path(lossless)
        assertEquals("유선 무손실", p.head.value)
        assertEquals("blue: the volume and the phone's inside are not Siren's", Mark.PART, p.head.mark)
        assertTrue(p.head.note, "44.1kHz" in p.head.note)
        p.step(R.string.sig_siren).let { assertEquals(Mark.OK, it.mark); assertEquals("그대로 통과", it.value) }
        p.step(R.string.sig_android).let {
            assertEquals(Mark.OK, it.mark)
            assertEquals("44.1kHz · 32bit로 열림", it.value)
            assertTrue(it.note, it.note.startsWith("요청 44.1kHz · 32bit"))
        }
        assertEquals("the volume is said as it is", "47% (-27.0dB)", p.step(R.string.sig_volume).value)
        assertEquals(Mark.UNSEEN, p.step(R.string.sig_inside_usb, s(R.string.this_phone)).mark)
        val r = SignalPath.report(lossless)
        assertTrue(r, "wired lossless: on, acting\nasked: 44100 Hz 32, accepted\n" in r && "Siren: untouched\n" in r && "Android opened: 44100 Hz 32, 2 ch\n" in r)
    }

    @Test fun aSoftPauseIsNotSaidToBeUntouched() {
        val p = path(lossless.copy(untouched = false, lossless = acts.copy(plain = false)))
        assertEquals(Mark.CHANGED, p.step(R.string.sig_siren).mark)
        assertTrue(p.head.value != s(R.string.wired_lossless))
        assertTrue("Siren: changed" in SignalPath.report(lossless.copy(untouched = false)))
    }

    @Test fun whatWasNotOpenedAsAskedIsAFailure() {
        val out = Opened(384_000, AudioFormat.ENCODING_PCM_32BIT, 2, 7)
        val other = lossless.copy(opened = out, lossless = WiredLossless.State(on = true, usb = true, why = WiredLossless.Why.FAILED, want = want, failed = WiredLossless.Failed(want, out)))
        path(other).let { p ->
            assertEquals(Mark.FAIL, p.head.mark)
            p.step(R.string.sig_android).let {
                assertEquals(Mark.FAIL, it.mark)
                assertEquals("요청 44.1kHz · 32bit, 열린 것 384kHz · 32bit", it.value)
                assertEquals("일반 재생으로 나갑니다.", it.note)
            }
            assertEquals("the settings count again", Mark.CHANGED, p.step(R.string.sig_siren).mark)
        }
        SignalPath.report(other).let { assertTrue(it, "wired lossless: on, not acting: asked for and not opened so\nasked: 44100 Hz 32, accepted, but opened: 384000 Hz 32\n" in it) }
        val refused = other.copy(lossless = other.lossless.copy(failed = WiredLossless.Failed(want, null)))
        assertEquals("요청 44.1kHz · 32bit, 거절됨", path(refused).step(R.string.sig_android).value)
        assertTrue("asked: 44100 Hz 32, refused\n" in SignalPath.report(refused))
    }

    @Test fun askedAndNotReadIsNotSaidToBeOpened() {
        val p = path(lossless.copy(opened = null, lossless = acts.copy(opened = null)))
        assertEquals(Mark.UNSEEN, p.step(R.string.sig_android).mark)
        assertEquals(s(R.string.sig_unknown), p.head.value)
    }

    @Test fun theHeadSaysWhyItIsNotUsed() {
        fun note(why: WiredLossless.Why, f: SignalFacts = clean, taken: Boolean = false) = path(f.copy(lossless = WiredLossless.State(on = true, why = why, taken = taken))).head.note
        val slow = clean.copy(quality = Quality("FLAC", 0, 24, 88.2f), trackHz = 88_200)
        assertTrue(note(WiredLossless.Why.RATE, slow), "88.2kHz 출력이 없어" in note(WiredLossless.Why.RATE, slow))
        assertTrue(s(R.string.sig_wl_output) in note(WiredLossless.Why.OUTPUT))
        assertTrue(s(R.string.sig_wl_song) in note(WiredLossless.Why.SONG, clean.copy(song = Song.SPOTIFY, engine = SignalFacts.Engine.WEB)))
        assertTrue(s(R.string.sig_wl_taken) in path(lossless.copy(lossless = acts.copy(taken = true))).head.note)
        assertEquals("the switch is off: as ever", path(clean).head.note, path(clean.copy(lossless = WiredLossless.State(why = WiredLossless.Why.OUTPUT))).head.note)
        assertTrue("wired lossless: off\n" in SignalPath.report(clean))
    }

    @Test fun aLossyFileGoesTheSameWayWithoutTheName() {
        val p = path(lossless.copy(quality = Quality("MP3", 320, 0, 44.1f)))
        assertEquals(s(R.string.sig_lossy), p.head.value)
        assertEquals("그대로 통과", p.step(R.string.sig_siren).value)
    }

    // ---------------------------------------------------------------- Spotify's songs that Siren plays itself (docs/SOLOIST_PHONE_SIREN_PLAN.md 4.5)

    private val told = Quality("FLAC", 0, 24, 44.1f)
    private val piped = clean.copy(song = Song.SPOTIFY, quality = told, came = Opened(44_100, AudioFormat.ENCODING_PCM_FLOAT, 2))

    @Test fun spotifysSoundThatComesThroughSirenHasTheSameLines() {
        val p = path(piped)
        assertEquals(path(clean).steps.map { it.tag }, p.steps.map { it.tag })
        assertEquals(s(R.string.sig_same), p.head.value)
        p.step(R.string.sig_source).let {
            assertEquals(Mark.OK, it.mark)
            assertEquals("FLAC · 44.1kHz / 24bit", it.value)
            assertEquals("whose word it is, and what was seen", "Spotify가 알려 준 값 · 44.1kHz / 32bit float로 들어옴", it.note)
        }
        assertEquals(path(clean).step(R.string.sig_siren).value, p.step(R.string.sig_siren).value)
        assertEquals(path(clean).step(R.string.sig_android).value, p.step(R.string.sig_android).value)
        p.steps.plus(p.head).forEach { assertFalse("$it", "Soloist" in it.value + it.note || "비트 단위" in it.value + it.note) }

        val slow = path(piped.copy(quality = Quality("OGG", 320, 0, 44.1f)))
        assertEquals(s(R.string.sig_lossy), slow.head.value)
        assertEquals("OGG · 320kbps · 44.1kHz", slow.step(R.string.sig_source).value)
        val silent = path(piped.copy(quality = null))
        assertEquals("Spotify has not said yet: nothing is guessed", Mark.UNSEEN, silent.step(R.string.sig_source).mark)
        assertTrue("the rate that came is known", "44.1kHz" in silent.step(R.string.sig_source).note && silent.head.value == s(R.string.sig_same))
        val mixed = path(piped.copy(opened = Opened(48_000, AudioFormat.ENCODING_PCM_32BIT, 2)))
        assertEquals("곡은 44.1kHz인데 나가면서 48kHz로 바뀝니다.", mixed.head.note)
        assertTrue("came in: 44100 Hz float, 2 ch\n" in SignalPath.report(piped))
        assertFalse("came in" in SignalPath.report(clean))
    }

    @Test fun wiredLosslessHoldsForSpotifysToo() {
        val f = lossless.copy(song = Song.SPOTIFY, quality = told, came = piped.came)
        assertEquals("유선 무손실", path(f).head.value)
        assertEquals("그대로 통과", path(f).step(R.string.sig_siren).value)
        assertTrue("not what Spotify calls lossless", path(f.copy(quality = Quality("OGG", 320, 0, 44.1f))).head.value != "유선 무손실")
        // the volume bar in Spotify is the user's own hand: it counts, and is said
        val low = path(f.copy(set = f.set.copy(spotify = 0.5f), untouched = false, lossless = acts.copy(plain = false)))
        low.step(R.string.sig_siren).let { assertEquals(Mark.CHANGED, it.mark); assertEquals("Spotify에서 정한 음량 -6.0dB", it.value) }
        assertTrue(low.head.value != "유선 무손실")
        // what Spotify evens out is not as it was made, though Siren changed nothing
        val even = f.copy(set = f.set.copy(evened = true), lossless = f.lossless.copy(evened = true))
        path(even).let { p ->
            assertEquals(s(R.string.sig_set), p.head.value)
            p.step(R.string.sig_siren).let { assertEquals(Mark.CHANGED, it.mark); assertEquals("Spotify 음량 평준화", it.value) }
            p.steps.plus(p.head).forEach { assertFalse("$it", "그대로 통과" in it.value || "바뀐 샘플 없음" in it.note || "유선 무손실" in it.value) }
        }
        path(piped.copy(set = piped.set.copy(evened = true))).let { p -> assertEquals(s(R.string.sig_set), p.head.value); assertEquals("Spotify 음량 평준화", p.step(R.string.sig_siren).value) }
        assertTrue("loudness evened by Spotify" in SignalPath.report(even) && "evened" !in SignalPath.report(f))
        val out = Opened(384_000, AudioFormat.ENCODING_PCM_32BIT, 2, 7)
        assertEquals(Mark.FAIL, path(f.copy(opened = out, lossless = WiredLossless.State(on = true, usb = true, why = WiredLossless.Why.FAILED, want = want, failed = WiredLossless.Failed(want, out)))).head.mark)
    }

    @Test fun theWordsNameSpotifysLosslessOnlyWhereItIsSwitchedOn() {
        val ytm = clean.copy(song = Song.YTM, quality = Quality("AAC", 256, 0, 44.1f))
        fun note(spotify: Boolean) = path(ytm.copy(lossless = WiredLossless.State(on = true, why = WiredLossless.Why.SONG, spotify = spotify))).head.note
        assertTrue(note(false), s(R.string.sig_wl_song) in note(false) && "Spotify" !in note(false))
        assertTrue(note(true), s(R.string.sig_wl_song_spotify) in note(true) && "Spotify 무손실" in note(true))
        val w = dac.copy(offers = listOf(Offer(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, false)))
        fun wired(spotify: Boolean) = path(lossless.copy(wired = listOf(w), lossless = acts.copy(spotify = spotify))).wired.single().head.note
        assertTrue("Spotify" !in wired(false) && "Spotify 무손실" in wired(true))
    }

    @Test fun theDiagnosisPointsAtTheSwitch() {
        val w = dac.copy(offers = listOf(Offer(44_100, AudioFormat.ENCODING_PCM_32BIT, 2, false)))
        assertTrue("설정 > 소리의 유선 무손실을 켜면" in path(clean.copy(wired = listOf(w))).wired.single().head.note)
        assertTrue("유선 무손실이 켜져 있어" in path(lossless.copy(wired = listOf(w))).wired.single().head.note)
    }
}
