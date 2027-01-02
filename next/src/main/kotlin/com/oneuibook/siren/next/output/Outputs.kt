package com.oneuibook.siren.next.output

import com.oneuibook.siren.next.core.ffi.Friend
import com.oneuibook.siren.next.core.ffi.Peer
import com.oneuibook.siren.next.spotify.Device
import com.oneuibook.siren.next.spotify.DeviceNames
import com.oneuibook.siren.next.state.OutputDevice
import com.oneuibook.siren.next.ui.Glyph
import com.oneuibook.siren.next.ui.OutputLabel
import java.util.Locale

/**
 * The output picker's model (§4), pure so it is tested without a phone: one list for every source, this phone and its
 * local routes on top, the Connect devices under them, "Bluetooth 기기 찾기" last; and what a pick does.
 */
object Outputs {
    /**
     * A local route as the system lists it: an AudioDeviceInfo ([id]) or, where the app may switch the phone's own output
     * ([SystemRoutes]), a system route ([sys], its id there; [id] 0). Of a Bluetooth device also what it says it is ([form]) and the
     * maker's name for it where the user gave it another ([maker]), as far as the phone tells them ([BtForms]): for its icon only.
     */
    data class Route(val id: Int, val name: String, val kind: OutputDevice.Kind, val sys: String = "", val form: Form = Form.UNSAID, val maker: String = "")

    /** What a Bluetooth device says it is ([CAR] of the phone's own output: Android Auto has its sound). Headphones and earbuds say the same ([WORN]): only a name tells them apart. */
    enum class Form { UNSAID, WORN, SPEAKER, CAR }

    sealed interface Row {
        /** The sound is there now. */
        val current: Boolean get() = false
        /** [route] null: this phone's own speaker. */
        data class Local(val route: Route?, override val current: Boolean) : Row
        /** [friend]: the user's Siren whose own player it is, one out of the link's reach (else it is a [Siren]). */
        data class Connect(val device: Device, override val current: Boolean, val friend: Friend? = null) : Row {
            val name: String get() = connectName(device.name, friend)
            val glyph: Glyph get() = friend?.let { sirenGlyph(it.form) } ?: connectGlyph(device.type, device.name)
        }
        /** No Connect device to show, or the list could not be loaded ([limited]: Spotify's request limit). */
        data class ConnectNote(val limited: Boolean) : Row
        data object FindBluetooth : Row
        /**
         * Siren 링크: one of the user's other Sirens on the same Wi-Fi. [player]: the sound comes from that Siren's own player on
         * Spotify Connect ([ownerOf]), not from Spotify's app on its device.
         */
        data class Siren(val peer: Peer, override val current: Boolean, val player: Boolean = false) : Row
    }

    /** What picking a row does, in order. */
    sealed interface Step {
        /** Moves Spotify playback to this app's own device (the sound then goes where the phone's route is). */
        data object TakeHere : Step
        data class Transfer(val device: Device) : Step
        /**
         * The phone's sound to [route] (null: its speaker): the platform's system route transfer where it is taken, for
         * every source (3.7.4), else a short word that Siren cannot (b84: never the system's output sheet).
         */
        data class SystemRoute(val route: Route? = null) : Step
        /** b83 item 12: an on-device song's own player sent to [route] (null: the speaker), where the phone's output can't be switched. */
        data class Prefer(val route: Route?) : Step
        data object BluetoothSettings : Step
        /** N4: a device Spotify lists as not controllable here (`is_restricted`): said, nothing sent. */
        data object Restricted : Step
        /** Siren 링크: what plays here goes on on [peer]; this device becomes its remote. */
        data class Hand(val peer: Peer) : Step
        /** Siren 링크: nothing plays here and [peer] plays: this device becomes its remote, nothing moves. */
        data class Attach(val peer: Peer) : Step
        /** Siren 링크: the Siren this device is the remote of hands its playback back here. */
        data object GiveBack : Step
    }

    /** N4: while the list is open it is read once more this much later, so a device just switched on shows up. */
    const val REFETCH_MS = 5000L

    /**
     * The list. [routes]: the phone's outputs (the speaker included or not; it is shown once, first); [systemRoute]: the
     * one the system plays to now; [connect]: Spotify's devices (null while loading or not Spotify), [inAppId] this
     * app's own Connect device (shown as this phone, never twice).
     */
    fun rows(
        output: OutputDevice,
        routes: List<Route>,
        systemRoute: Route?,
        connect: List<Device>?,
        inAppId: String?,
        connectLimited: Boolean = false,
        spotify: Boolean = true,
        /** Siren 링크: the user's other Sirens reachable now. */
        sirens: List<Peer> = emptyList(),
        /** The Siren [output] names went away: back in the list it is one to pick again, not the one playing. */
        sirenLost: Boolean = false,
        /** The user's Sirens ever heard of, in reach or not: only for names ([friendOf]). */
        friends: List<Friend> = emptyList(),
    ): List<Row> {
        val here = !output.remote
        val others = routes.filter { it.kind != OutputDevice.Kind.THIS_PHONE }
            .distinctBy { it.kind to it.name.trim().lowercase(Locale.ROOT) }
        val onSpeaker = systemRoute == null || systemRoute.kind == OutputDevice.Kind.THIS_PHONE
        val out = ArrayList<Row>()
        out += Row.Local(null, here && onSpeaker)
        others.forEach { r -> out += Row.Local(r, here && !onSpeaker && same(r, systemRoute)) }
        // (one device stands there once: where Spotify's own app is on a Siren's device under the same name, the Siren is it, and
        // it is the one playing while that app plays)
        fun on(p: Peer, name: String) = p.name.trim().equals(name.trim(), true)
        val owner = if (spotify) ownerOf(output, sirens) else null
        sirens.forEach { p ->
            out += when {
                output.kind == OutputDevice.Kind.SIREN -> Row.Siren(p, !sirenLost && output.id == p.id)
                owner != null -> Row.Siren(p, p == owner, player = p == owner)
                else -> Row.Siren(p, spotify && output.elsewhere && on(p, output.name))
            }
        }
        if (spotify) {
            // (2.11.1, user 12-15 "와이파이 없는데 저새끼가 왜 떠", the S20's "Siren Next (승원의 S20+)" listed on mobile data:
            // a Siren is reached through Siren 링크 only (2.11.0 dropped the Spotify transfer between Sirens), so another
            // Siren's own Connect device is never a row, unless it is the one playing now)
            // (12-26, user "이기기 아래에 저것들은 좀 정리해야할닷": a browser's web player is a tab left open somewhere, so it is
            // a row only while it is the one playing)
            val list = connect.orEmpty().filter { d -> d.id != inAppId && ownerOf(d.id, d.name, sirens) == null && sirens.none { on(it, d.name) } &&
                !((sirenDevice(d.name) || webPlayer(d.name)) && !(output.remote && d.id == output.id)) }
            // (2.10.3, user 12-14 screenshot: "다른 기기가 없어요" under the user's other Sirens listed just above it: said
            // only when there is no other device at all; Spotify's request limit is still said)
            if (list.isEmpty() && (connectLimited || sirens.isEmpty())) out += Row.ConnectNote(connectLimited)
            out += onePc(list.map { d -> Row.Connect(d, output.remote && d.id == output.id, friendOf(d.id, d.name, friends)) })
        }
        out += Row.FindBluetooth
        return out
    }

    /**
     * A PC out of the link's reach stands there once too: of its Siren's two players and Spotify's own app on it (which goes by the PC's name),
     * the one that plays, else the Siren's.
     */
    private fun onePc(rows: List<Row.Connect>): List<Row.Connect> {
        fun names(r: Row.Connect) = setOfNotNull(r.name, DeviceNames.pcOwnName(r.device.name)).map { it.trim().lowercase(Locale.ROOT) }
        val named = rows.filter { DeviceNames.isPcName(it.device.name) && (it.friend != null || DeviceNames.pcOwnName(it.device.name) != null) }
        fun same(a: Row.Connect, b: Row.Connect) =
            if (a in named && b in named) a.device.name == b.device.name && a.friend == b.friend
            else (a in named || b in named) && names(a).any { it in names(b) }
        val best = rows.sortedByDescending { (if (it.current) 2 else 0) + (if (it in named) 1 else 0) }
        val kept = ArrayList<Row.Connect>()
        best.forEach { r -> if (kept.none { same(it, r) }) kept += r }
        return rows.filter { it in kept }
    }

    /**
     * Whose own player the Connect device [id] called [name] is, of the user's Sirens in reach: it is no row of its own then, the
     * Siren is (12-26, user "ㅇㅇ 그쪽 정리" on a list with one PC in two rows). Only what is certain, or a device would be missing from the
     * list: the id a Siren told; else the Connect name it told, when just one told it (a PC has two players of one name, with an id each);
     * else, of the PCs that tell no name (up to 0.14.0), the one whose name makes it.
     */
    fun ownerOf(id: String, name: String, sirens: List<Peer>): Peer? {
        val n = name.trim()
        sirens.firstOrNull { it.spotifyDevice.isNotEmpty() && it.spotifyDevice == id }?.let { return it }
        if (n.isEmpty()) return null
        return sirens.singleOrNull { it.spotifyName.trim() == n }
            ?: if (sirens.any { it.spotifyName.trim() == n }) null
            else sirens.singleOrNull { it.spotifyName.isEmpty() && it.form == DeviceForm.Form.PC.name && DeviceNames.pcConnectName(it.name.trim()) == n }
    }

    /** The Siren whose row [output] is in the list ([rows]): its own player, or Spotify's app on its device under the same name; null: a row of its own. */
    fun sirenOf(output: OutputDevice, sirens: List<Peer>): Peer? = ownerOf(output, sirens)
        ?: sirens.firstOrNull { output.elsewhere && it.name.trim().equals(output.name.trim(), true) }

    /**
     * As [ownerOf], among all the user's Sirens ever heard of: what the device is called, though the link does not reach it. Null too where
     * two of different names go by that one.
     */
    fun friendOf(id: String, name: String, friends: List<Friend>): Friend? {
        friends.firstOrNull { it.spotifyDevice.isNotEmpty() && it.spotifyDevice == id }?.let { return it }
        val n = name.trim()
        // (one device may be known by two ids of its own, an older one and the one it has now)
        return if (n.isEmpty()) null else friends.filter { it.spotifyName.trim() == n }.takeIf { l -> l.distinctBy { it.name to it.form }.size == 1 }?.first()
    }

    private fun friendOf(output: OutputDevice, friends: List<Friend>): Friend? =
        if (output.elsewhere && output.kind != OutputDevice.Kind.SIREN) friendOf(output.id, output.name, friends) else null

    /** What the Connect device called [name] is shown as: [friend]'s name, the PC's own out of "Siren PC (…)", else [name]. */
    private fun connectName(name: String, friend: Friend?): String = friend?.name ?: DeviceNames.pcOwnName(name) ?: name

    /** The Siren whose own player [output] is; null: it is none's. */
    private fun ownerOf(output: OutputDevice, sirens: List<Peer>): Peer? =
        if (output.elsewhere && output.kind != OutputDevice.Kind.SIREN) ownerOf(output.id, output.name, sirens) else null

    /** A Siren app's own Connect device, by the name it registers ("Siren 테스트 (Galaxy S20+)", "Siren (…)"). */
    internal fun sirenDevice(name: String): Boolean = DeviceNames.isRegistered(name)

    private val WEB_PLAYER = Regex("^Web Player( \\(.*\\))?$", RegexOption.IGNORE_CASE)

    /** open.spotify.com in a browser, by the name it goes by on Connect: "Web Player (Microsoft Edge)". */
    internal fun webPlayer(name: String): Boolean = WEB_PLAYER.matches(name.trim())

    internal fun same(a: Route, b: Route?): Boolean = b != null && (
        (if (a.sys.isEmpty() && b.sys.isEmpty()) a.id == b.id else a.sys == b.sys) || (a.kind == b.kind && a.name.trim().equals(b.name.trim(), true)))

    /**
     * What a pick does. Old rule kept: playback moves between devices only when the user picks one. A local row while a
     * Connect device plays brings the sound back here; then, if another local route than the system's was picked, the
     * phone's output is switched there (3.7.4, [Step.SystemRoute]; where that can't be, b83 item 12: an on-device song's
     * own player is sent there directly, [Step.Prefer]).
     */
    fun pick(row: Row, output: OutputDevice, systemRoute: Route?,
             /** b83 item 12: an on-device song plays and the phone's output can't be switched: its player is sent there itself. */
             localSong: Boolean = false,
             /** Siren 링크: a song is loaded here (playing or paused) that could be handed over. */
             somethingHere: Boolean = true,
             /** Siren 링크: that song plays now, here or where this is the remote of; false: it is paused. */
             playing: Boolean = true): List<Step> = when (row) {
        is Row.Local -> {
            val steps = ArrayList<Step>()
            if (output.kind == OutputDevice.Kind.SIREN) steps += Step.GiveBack
            else if (output.remote) steps += Step.TakeHere
            val onSpeaker = systemRoute == null || systemRoute.kind == OutputDevice.Kind.THIS_PHONE
            val wantSpeaker = row.route == null
            val already = if (wantSpeaker) onSpeaker else same(row.route!!, systemRoute)
            if (!already) steps += if (localSong) Step.Prefer(row.route) else Step.SystemRoute(row.route)
            steps
        }
        is Row.Connect -> when {
            output.remote && row.device.id == output.id -> emptyList()
            row.device.restricted -> listOf(Step.Restricted)
            else -> listOf(Step.Transfer(row.device))
        }
        Row.FindBluetooth -> listOf(Step.BluetoothSettings)
        is Row.Siren -> when {
            // (one whose Spotify app plays is marked too: picked, its Siren takes the song over)
            row.player || row.current && output.kind == OutputDevice.Kind.SIREN -> emptyList()
            // (that Siren plays and nothing plays here: it is the one to control. The paused song here, maybe only the queue brought
            // back after a restart, would take the place of the music there)
            !playing && row.peer.playing && row.peer.title.isNotEmpty() && output.kind != OutputDevice.Kind.SIREN -> listOf(Step.Attach(row.peer))
            // (nothing here and that Siren has a song: its remote, nothing moved; else what is here (also another Siren's
            // song this one is the remote of) goes on there)
            !somethingHere -> if (row.peer.title.isNotEmpty()) listOf(Step.Attach(row.peer)) else emptyList()
            else -> listOf(Step.Hand(row.peer))
        }
        is Row.ConnectNote -> emptyList()
    }

    /**
     * The label of where the sound is now (§4): the Connect device, else the system's local route, else this phone. One of [sirens]
     * goes by the name and icon of its row in the list, its own Connect player too.
     */
    fun label(output: OutputDevice, systemRoute: Route?, phone: Glyph = Glyph.DEVICE_PHONE, sirens: List<Peer> = emptyList(),
              friends: List<Friend> = emptyList()): OutputLabel = when {
        output.kind == OutputDevice.Kind.SIREN -> OutputLabel(output.name, sirenGlyph(output.type))
        ownerOf(output, sirens) != null -> ownerOf(output, sirens)!!.let { OutputLabel(it.name, sirenGlyph(it.form)) }
        output.remote -> friendOf(output, friends).let { OutputLabel(connectName(output.name, it), it?.run { sirenGlyph(form) } ?: connectGlyph(output.type, output.name)) }
        systemRoute != null && systemRoute.kind != OutputDevice.Kind.THIS_PHONE -> OutputLabel(systemRoute.name, routeGlyph(systemRoute))
        // (Android Auto: the phone's own sound comes out of the car)
        else -> OutputLabel("", if (systemRoute?.form == Form.CAR) Glyph.CAR else phone)
    }

    /** What [output] is called wherever another device is named: as [label] names it; "" when it has no name. */
    fun nameOf(output: OutputDevice, sirens: List<Peer>, friends: List<Friend>): String = ownerOf(output, sirens)?.name
        ?: if (output.kind == OutputDevice.Kind.CONNECT) connectName(output.name, friendOf(output, friends)) else output.name

    /** Another Siren's icon by the form it says it is (a [DeviceForm.Form] name). */
    fun sirenGlyph(form: String): Glyph = DeviceForm.glyph(runCatching { DeviceForm.Form.valueOf(form) }.getOrDefault(DeviceForm.Form.PHONE))

    /**
     * A Connect device's icon by the type Spotify reports; another Siren (reported "Computer", as every web player) by
     * the form its name says (item 26, [DeviceForm.ofSirenName]).
     */
    fun connectGlyph(type: String, name: String = ""): Glyph = DeviceForm.ofSirenName(name)?.let(DeviceForm::glyph) ?: when (type.lowercase(Locale.ROOT)) {
        "smartphone" -> Glyph.DEVICE_PHONE
        "tablet" -> Glyph.DEVICE_TABLET
        "computer" -> Glyph.DEVICE_PC
        "automobile", "carthing" -> Glyph.CAR
        else -> Glyph.SPEAKER
    }

    /**
     * A local route's icon, the same wherever one is shown. A name that says what the thing is comes first: the Galaxy Buds by model
     * (b32, user "버즈 표시 아이콘 .20이랑 다름"), then earbuds, then headphones. Then how it is connected; a Bluetooth device by what it says it is
     * ([Form]), then by a maker's name that is headphones more often than not, then by the names of speakers and cars. One that nothing
     * is known of is headphones, the sign for all that is worn, as Android draws them (01-02, user "px8s2 쓰는대 이어폰으로 나오더라고":
     * it was earbuds, so every pair of headphones not in the list of names was, and every speaker and car).
     */
    fun routeGlyph(r: Route): Glyph {
        val n = (r.name + "\n" + r.maker).lowercase(Locale.US)
        BUDS.firstOrNull { (names, _) -> names.any { it in n } }?.let { return it.second }
        return when {
            EARBUDS.containsMatchIn(n) -> Glyph.EARBUDS
            HEADPHONES.containsMatchIn(n) -> Glyph.HEADPHONES
            r.kind == OutputDevice.Kind.BLUETOOTH -> when {
                r.form == Form.SPEAKER -> Glyph.SPEAKER
                r.form == Form.CAR -> Glyph.CAR
                r.form == Form.WORN || HEADPHONE_MAKERS.containsMatchIn(n) -> Glyph.HEADPHONES
                SPEAKERS.containsMatchIn(n) -> Glyph.SPEAKER
                CARS.containsMatchIn(n) -> Glyph.CAR
                else -> Glyph.HEADPHONES
            }
            r.kind == OutputDevice.Kind.USB -> if (HEADPHONE_MAKERS.containsMatchIn(n)) Glyph.HEADPHONES else Glyph.DAC
            r.kind == OutputDevice.Kind.WIRED -> Glyph.HEADPHONES
            else -> if (r.form == Form.CAR) Glyph.CAR else Glyph.DEVICE_PHONE
        }
    }

    /** The Galaxy Buds by model, the first that fits (old AudioInfo.deviceIconForName, the same names in the same order). */
    private val BUDS = listOf(
        listOf("buds on", "budson", "buds able", "budsable", "버즈 온", "버즈온", "버즈 에이블", "버즈에이블") to Glyph.BUDS_ON,
        listOf("buds4", "buds 4", "버즈4", "버즈 4", "sm-r640", "sm-r540") to Glyph.BUDS4,
        listOf("buds3", "buds 3", "버즈3", "버즈 3", "sm-r630", "sm-r530") to Glyph.BUDS3,
        listOf("buds live", "budslive", "버즈 라이브", "버즈라이브", "sm-r180") to Glyph.BUDS_LIVE,
        listOf("buds2", "buds 2", "버즈2", "버즈 2", "buds pro", "버즈 프로", "buds fe", "버즈 fe", "buds+", "buds plus", "버즈+",
            "버즈 플러스", "buds core", "버즈 코어", "galaxy buds", "갤럭시 버즈", "sm-r", "버즈") to Glyph.BUDS2,
    )

    /** One of [names] (each a regex) in a lower-case name, at the start of a word of Latin letters. */
    private fun words(vararg names: String) = Regex("(?<![a-z])(?:" + names.joinToString("|") + ")")

    // (before the headphones: "WF-1000XM5", "Beats Studio Buds" and "Bose QuietComfort Earbuds" have a pair of headphones' name in them)
    private val EARBUDS = Regex("buds|airpods(?! ?max)|에어팟(?! ?맥스)|(?<!air)pods|earphone|이어폰|이어버드|" + words(
        "wf-", "tws", "true wireless", "iems?(?![a-z])", "nothing ear(?![a-z])", "ear \\(", "beats fit", "powerbeats", "linkbuds", "liberty", "tour pro",
        "az[468]0", "eah-az", "momentum tw", "accentum open", "jabra (?!evolve|elite ?\\d\\dh)", "lg[- ]tone", "tone[- ]free", "pi[5-8](?![0-9])",
        "ath-(?:c|tw|sq)", "qcy[- ]?h?t").pattern)
    private val HEADPHONES = Regex("headphone|헤드폰|헤드셋|airpods ?max|에어팟 ?맥스|" + words(
        "wh-", "ult wear", "xm[3-6](?![0-9])", "quietcomfort", "qc ?[34]5", "bose (?:nc|700|qc)", "px[5-8](?![0-9])", "momentum", "accentum",
        "hd ?[2-8]\\d", "hdb ?6", "dt ?(?:7|9|19)", "ath-", "beats (?:studio|solo)", "beoplay h(?:[46-9]|x)", "space (?:one|q)", "life q", "q[34][05](?![0-9])",
        "jbl (?:tune|live) ?[4-7]\\d\\d", "tour one", "jabra (?:evolve|elite ?\\d\\dh)", "sonos ace", "bathys", "sundara", "eah-a[68]").pattern)
    /** Makers known for headphones who make speakers too. */
    private val HEADPHONE_MAKERS = words("marshall", "akg", "meze", "focal", "hifiman")
    private val SPEAKERS = Regex("speaker|스피커|sound ?bar|사운드바|" + words("soundlink", "homepod", "boombox", "jbl (?:flip|charge|xtreme|clip|go|pulse|partybox)").pattern)
    private val CARS = Regex("자동차|차량|" + words("(?:car|carplay|hyundai|kia|genesis|bmw|mercedes|benz|mb bluetooth|audi|volkswagen|vw|toyota|lexus|honda|nissan|" +
        "chevrolet|ford|renault|volvo|porsche|tesla|peugeot)(?![a-z])").pattern)
}
