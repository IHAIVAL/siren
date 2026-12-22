package com.oneuibook.siren.next.spotify

import android.content.Context
import android.os.Build
import android.provider.Settings
import java.util.Locale

/*
 * Ported from Prism's DeviceNames.java (Bundelldebug/prism-music-android 259c566a), MIT License,
 * Copyright (c) the Prism authors; see LICENSE. Kotlin port, same rules and order (C6, docs/CONNECT_PLAN.md).
 */

/**
 * C6: hardware model codes (SM-F956N, 24129PN74G, XT2451-3, CPH2653, NT960XGL, 16Z90S…) to the products' official names,
 * for Samsung, Xiaomi, Lenovo, Motorola, Honor, Oppo, OnePlus, Vivo, iQOO phones and tablets and LG/HP/ASUS/MSI/Acer
 * laptops, in English or Korean. Siren's own Connect devices ("Siren …") are left as they are.
 */
object DeviceNames {
    private class Rule(val prefix: String, val en: String, val ko: String)

    private val RULES = arrayOf(
        // ---- Samsung Galaxy S series ----
        Rule("SM-S948", "Galaxy S26 Ultra", "갤럭시 S26 울트라"),
        Rule("SM-S946", "Galaxy S26+", "갤럭시 S26+"),
        Rule("SM-S941", "Galaxy S26", "갤럭시 S26"),
        Rule("SM-S938", "Galaxy S25 Ultra", "갤럭시 S25 울트라"),
        Rule("SM-S937", "Galaxy S25 Edge", "갤럭시 S25 엣지"),
        Rule("SM-S936", "Galaxy S25+", "갤럭시 S25+"),
        Rule("SM-S931", "Galaxy S25", "갤럭시 S25"),
        Rule("SM-S928", "Galaxy S24 Ultra", "갤럭시 S24 울트라"),
        Rule("SM-S926", "Galaxy S24+", "갤럭시 S24+"),
        Rule("SM-S921", "Galaxy S24", "갤럭시 S24"),
        Rule("SM-S721", "Galaxy S24 FE", "갤럭시 S24 FE"),
        Rule("SM-S918", "Galaxy S23 Ultra", "갤럭시 S23 울트라"),
        Rule("SM-S916", "Galaxy S23+", "갤럭시 S23+"),
        Rule("SM-S911", "Galaxy S23", "갤럭시 S23"),
        Rule("SM-S711", "Galaxy S23 FE", "갤럭시 S23 FE"),
        Rule("SM-S908", "Galaxy S22 Ultra", "갤럭시 S22 울트라"),
        Rule("SM-S906", "Galaxy S22+", "갤럭시 S22+"),
        Rule("SM-S901", "Galaxy S22", "갤럭시 S22"),
        Rule("SM-G998", "Galaxy S21 Ultra", "갤럭시 S21 울트라"),
        Rule("SM-G996", "Galaxy S21+", "갤럭시 S21+"),
        Rule("SM-G991", "Galaxy S21", "갤럭시 S21"),
        Rule("SM-G990", "Galaxy S21 FE", "갤럭시 S21 FE"),
        Rule("SM-G988", "Galaxy S20 Ultra", "갤럭시 S20 울트라"),
        Rule("SM-G986", "Galaxy S20+", "갤럭시 S20+"),
        Rule("SM-G981", "Galaxy S20", "갤럭시 S20"),

        // ---- Samsung Galaxy Z Fold / Flip / Note / A ----
        Rule("SM-F966", "Galaxy Z Fold7", "갤럭시 Z 폴드7"),
        Rule("SM-F958", "Galaxy Z Fold Special Edition", "갤럭시 Z 폴드 스페셜 에디션"),
        Rule("SM-F956", "Galaxy Z Fold6", "갤럭시 Z 폴드6"),
        Rule("SM-F946", "Galaxy Z Fold5", "갤럭시 Z 폴드5"),
        Rule("SM-F936", "Galaxy Z Fold4", "갤럭시 Z 폴드4"),
        Rule("SM-F926", "Galaxy Z Fold3", "갤럭시 Z 폴드3"),
        Rule("SM-F916", "Galaxy Z Fold2", "갤럭시 Z 폴드2"),
        Rule("SM-F766", "Galaxy Z Flip7", "갤럭시 Z 플립7"),
        Rule("SM-F741", "Galaxy Z Flip6", "갤럭시 Z 플립6"),
        Rule("SM-F731", "Galaxy Z Flip5", "갤럭시 Z 플립5"),
        Rule("SM-F721", "Galaxy Z Flip4", "갤럭시 Z 플립4"),
        Rule("SM-F711", "Galaxy Z Flip3", "갤럭시 Z 플립3"),
        Rule("SM-N986", "Galaxy Note20 Ultra", "갤럭시 노트20 울트라"),
        Rule("SM-N981", "Galaxy Note20", "갤럭시 노트20"),
        Rule("SM-A566", "Galaxy A56 5G", "갤럭시 A56 5G"),
        Rule("SM-A556", "Galaxy A55 5G", "갤럭시 A55 5G"),
        Rule("SM-A546", "Galaxy A54 5G", "갤럭시 A54 5G"),
        Rule("SM-A366", "Galaxy A36 5G", "갤럭시 A36 5G"),
        Rule("SM-A356", "Galaxy A35 5G", "갤럭시 A35 5G"),
        Rule("SM-A346", "Galaxy A34 5G", "갤럭시 A34 5G"),
        Rule("SM-A256", "Galaxy A25 5G", "갤럭시 A25 5G"),
        Rule("SM-A165", "Galaxy A16", "갤럭시 A16"),
        Rule("SM-A155", "Galaxy A15", "갤럭시 A15"),

        // ---- Samsung Galaxy Tab ----
        Rule("SM-X93", "Galaxy Tab S11 Ultra", "갤럭시 탭 S11 울트라"),
        Rule("SM-X83", "Galaxy Tab S11+", "갤럭시 탭 S11+"),
        Rule("SM-X73", "Galaxy Tab S11", "갤럭시 탭 S11"),
        Rule("SM-X92", "Galaxy Tab S10 Ultra", "갤럭시 탭 S10 울트라"),
        Rule("SM-X82", "Galaxy Tab S10+", "갤럭시 탭 S10+"),
        Rule("SM-X62", "Galaxy Tab S10 FE+", "갤럭시 탭 S10 FE+"),
        Rule("SM-X52", "Galaxy Tab S10 FE", "갤럭시 탭 S10 FE"),
        Rule("SM-X91", "Galaxy Tab S9 Ultra", "갤럭시 탭 S9 울트라"),
        Rule("SM-X81", "Galaxy Tab S9+", "갤럭시 탭 S9+"),
        Rule("SM-X71", "Galaxy Tab S9", "갤럭시 탭 S9"),
        Rule("SM-X61", "Galaxy Tab S9 FE+", "갤럭시 탭 S9 FE+"),
        Rule("SM-X51", "Galaxy Tab S9 FE", "갤럭시 탭 S9 FE"),
        Rule("SM-X90", "Galaxy Tab S8 Ultra", "갤럭시 탭 S8 울트라"),
        Rule("SM-X80", "Galaxy Tab S8+", "갤럭시 탭 S8+"),
        Rule("SM-X70", "Galaxy Tab S8", "갤럭시 탭 S8"),
        Rule("SM-X21", "Galaxy Tab A9+", "갤럭시 탭 A9+"),
        Rule("SM-X11", "Galaxy Tab A9", "갤럭시 탭 A9"),

        // ---- Samsung Galaxy Book ----
        Rule("NT960", "Galaxy Book Ultra/Pro 16", "갤럭시 북 울트라/프로 16"),
        Rule("NP960", "Galaxy Book Ultra/Pro 16", "갤럭시 북 울트라/프로 16"),
        Rule("960X", "Galaxy Book Ultra/Pro 16", "갤럭시 북 울트라/프로 16"),
        Rule("NT950", "Galaxy Book Pro 360", "갤럭시 북 프로 360"),
        Rule("NP950", "Galaxy Book Pro 360", "갤럭시 북 프로 360"),
        Rule("950X", "Galaxy Book Pro 360", "갤럭시 북 프로 360"),
        Rule("NT940", "Galaxy Book Pro 14", "갤럭시 북 프로 14"),
        Rule("NP940", "Galaxy Book Pro 14", "갤럭시 북 프로 14"),
        Rule("940X", "Galaxy Book Pro 14", "갤럭시 북 프로 14"),
        Rule("NT750", "Galaxy Book", "갤럭시 북"),
        Rule("NP750", "Galaxy Book", "갤럭시 북"),
        Rule("750X", "Galaxy Book", "갤럭시 북"),

        // ---- Xiaomi / Redmi / POCO phones & tablets ----
        Rule("25010PN30", "Xiaomi 15 Ultra", "샤오미 15 울트라"),
        Rule("24129PN74", "Xiaomi 15", "샤오미 15"),
        Rule("24116PN5B", "Xiaomi 15 Pro", "샤오미 15 프로"),
        Rule("24030PN60", "Xiaomi 14 Ultra", "샤오미 14 울트라"),
        Rule("23116PN5B", "Xiaomi 14 Pro", "샤오미 14 프로"),
        Rule("23127PN0C", "Xiaomi 14", "샤오미 14"),
        Rule("2407FPN8E", "Xiaomi 14T Pro", "샤오미 14T 프로"),
        Rule("2406APNFAG", "Xiaomi 14T", "샤오미 14T"),
        Rule("2210132", "Xiaomi 13 Pro", "샤오미 13 프로"),
        Rule("2211133", "Xiaomi 13", "샤오미 13"),
        Rule("2405CPX3D", "Xiaomi MIX Flip", "샤오미 MIX 플립"),
        Rule("24072PX77C", "Xiaomi MIX Fold 4", "샤오미 MIX 폴드 4"),
        Rule("24090RA29", "Redmi Note 14 Pro+", "레드미 노트 14 프로+"),
        Rule("24115RA8E", "Redmi Note 14 Pro", "레드미 노트 14 프로"),
        Rule("2312DRA50", "Redmi Note 13 Pro", "레드미 노트 13 프로"),
        Rule("24069PC21", "POCO F6", "POCO F6"),
        Rule("2409FPCC4", "POCO X7", "POCO X7"),
        Rule("2410CRP4C", "Xiaomi Pad 7 Pro", "샤오미 패드 7 프로"),
        Rule("24091RPAD", "Xiaomi Pad 7", "샤오미 패드 7"),
        Rule("24018RPAC", "Xiaomi Pad 6S Pro", "샤오미 패드 6S 프로"),
        Rule("23043RP34", "Xiaomi Pad 6", "샤오미 패드 6"),
        Rule("2405CRPFD", "Redmi Pad Pro", "레드미 패드 프로"),

        // ---- Lenovo phones & tablets ----
        Rule("TB321FU", "Lenovo Legion Tab (Y700)", "레노버 리전 탭 (Y700)"),
        Rule("TB320FC", "Lenovo Legion Y700", "레노버 리전 Y700"),
        Rule("TB373FU", "Lenovo Idea Tab Pro", "레노버 아이디어 탭 프로"),
        Rule("TB371FC", "Lenovo Xiaoxin Pad Pro 12.7", "레노버 샤오신 패드 프로 12.7"),
        Rule("TB351FU", "Lenovo Tab M11", "레노버 탭 M11"),
        Rule("TB350FU", "Lenovo Tab P12", "레노버 탭 P12"),
        Rule("TB570FU", "Lenovo Tab Extreme", "레노버 탭 익스트림"),

        // ---- Motorola phones & tablets ----
        Rule("XT2551", "Motorola Razr 60 Ultra", "모토로라 레이저 60 울트라"),
        Rule("XT2553", "Motorola Razr 60", "모토로라 레이저 60"),
        Rule("XT2451", "Motorola Razr 50 Ultra", "모토로라 레이저 50 울트라"),
        Rule("XT2453", "Motorola Razr 50", "모토로라 레이저 50"),
        Rule("XT2321", "Motorola Razr 40 Ultra", "모토로라 레이저 40 울트라"),
        Rule("XT2401", "Motorola Edge 50 Ultra", "모토로라 엣지 50 울트라"),
        Rule("XT2403", "Motorola Edge 50 Pro", "모토로라 엣지 50 프로"),
        Rule("XT2427", "Motorola Edge 50 Neo", "모토로라 엣지 50 네오"),
        Rule("XT2405", "Motorola Edge 50 Fusion", "모토로라 엣지 50 퓨전"),
        Rule("XT2431", "Motorola Moto G85", "모토로라 모토 G85"),
        Rule("XT2417", "Motorola Moto G55", "모토로라 모토 G55"),
        Rule("XT2415", "Motorola Moto G35", "모토로라 모토 G35"),
        Rule("XT2175", "Motorola Moto Tab G70", "모토로라 모토 탭 G70"),

        // ---- Honor phones & tablets ----
        Rule("PTP-N49", "HONOR Magic7 Pro", "아너 매직7 프로"),
        Rule("PTP-AN10", "HONOR Magic7 Pro", "아너 매직7 프로"),
        Rule("BVL-N49", "HONOR Magic6 Pro", "아너 매직6 프로"),
        Rule("BVL-AN16", "HONOR Magic6 Pro", "아너 매직6 프로"),
        Rule("FCP-N49", "HONOR Magic V3", "아너 매직 V3"),
        Rule("FCP-AN10", "HONOR Magic V3", "아너 매직 V3"),
        Rule("VER-N49", "HONOR Magic V2", "아너 매직 V2"),
        Rule("VER-AN10", "HONOR Magic V2", "아너 매직 V2"),
        Rule("FRI-AN00", "HONOR Magic Vs3", "아너 매직 Vs3"),
        Rule("ELP-NX9", "HONOR 200 Pro", "아너 200 프로"),
        Rule("ELI-NX9", "HONOR 200", "아너 200"),
        Rule("AMP-AN00", "HONOR 300 Pro", "아너 300 프로"),
        Rule("ROD2-W09", "HONOR MagicPad 2", "아너 매직패드 2"),
        Rule("HEY2-W09", "HONOR Pad 9", "아너 패드 9"),

        // ---- Oppo phones & tablets ----
        Rule("PKC110", "OPPO Find X8 Pro", "오포 파인드 X8 프로"),
        Rule("CPH2659", "OPPO Find X8 Pro", "오포 파인드 X8 프로"),
        Rule("PKB110", "OPPO Find X8", "오포 파인드 X8"),
        Rule("CPH2651", "OPPO Find X8", "오포 파인드 X8"),
        Rule("PHY110", "OPPO Find X7 Ultra", "오포 파인드 X7 울트라"),
        Rule("PHZ110", "OPPO Find X7", "오포 파인드 X7"),
        Rule("PKH110", "OPPO Find N5", "오포 파인드 N5"),
        Rule("CPH2671", "OPPO Find N5", "오포 파인드 N5"),
        Rule("CPH2499", "OPPO Find N3", "오포 파인드 N3"),
        Rule("CPH2519", "OPPO Find N3 Flip", "오포 파인드 N3 플립"),
        Rule("CPH2639", "OPPO Reno12 Pro", "오포 리노12 프로"),
        Rule("CPH2625", "OPPO Reno12", "오포 리노12"),
        Rule("PKM110", "OPPO Reno13 Pro", "오포 리노13 프로"),
        Rule("OPD2404", "OPPO Pad 3 Pro", "오포 패드 3 프로"),
        Rule("OPD2401", "OPPO Pad 3", "오포 패드 3"),
        Rule("OPD2201", "OPPO Pad 2", "오포 패드 2"),

        // ---- OnePlus phones & tablets ----
        Rule("CPH2653", "OnePlus 13", "원플러스 13"),
        Rule("CPH2655", "OnePlus 13", "원플러스 13"),
        Rule("PJZ110", "OnePlus 13", "원플러스 13"),
        Rule("CPH2645", "OnePlus 13R", "원플러스 13R"),
        Rule("CPH2691", "OnePlus 13R", "원플러스 13R"),
        Rule("CPH2581", "OnePlus 12", "원플러스 12"),
        Rule("CPH2583", "OnePlus 12", "원플러스 12"),
        Rule("PJD110", "OnePlus 12", "원플러스 12"),
        Rule("CPH2611", "OnePlus 12R", "원플러스 12R"),
        Rule("CPH2609", "OnePlus 12R", "원플러스 12R"),
        Rule("CPH2449", "OnePlus 11", "원플러스 11"),
        Rule("CPH2551", "OnePlus Open", "원플러스 오픈"),
        Rule("CPH2663", "OnePlus Nord 4", "원플러스 노드 4"),
        Rule("OPD2403", "OnePlus Pad 2", "원플러스 패드 2"),
        Rule("OPD2203", "OnePlus Pad", "원플러스 패드"),

        // ---- Vivo & iQOO phones & tablets ----
        Rule("V2413", "vivo X200 Pro", "비보 X200 프로"),
        Rule("V2415", "vivo X200 Pro mini", "비보 X200 프로 미니"),
        Rule("V2405", "vivo X200", "비보 X200"),
        Rule("V2366", "vivo X100 Ultra", "비보 X100 울트라"),
        Rule("V2324", "vivo X100 Pro", "비보 X100 프로"),
        Rule("V2309", "vivo X100", "비보 X100"),
        Rule("V2337", "vivo X Fold3 Pro", "비보 X 폴드3 프로"),
        Rule("V2303", "vivo X Fold3", "비보 X 폴드3"),
        Rule("PA2473", "vivo Pad3 Pro", "비보 패드3 프로"),
        Rule("V2408", "iQOO 13", "iQOO 13"),
        Rule("I2401", "iQOO 13", "iQOO 13"),
        Rule("V2307", "iQOO 12", "iQOO 12"),
        Rule("I2220", "iQOO 12", "iQOO 12"),
        Rule("V2425", "iQOO Neo10", "iQOO Neo10"),
        Rule("V2338", "iQOO Neo9", "iQOO Neo9"),
        Rule("V2361", "iQOO Z9", "iQOO Z9"),
        Rule("PA2475", "iQOO Pad2 Pro", "iQOO 패드2 프로"),
    )

    private val CODE_ONLY = Regex("""\b(SM-[A-Z0-9-]+|NT[0-9]{3}[A-Z0-9-]*|NP[0-9]{3}[A-Z0-9-]*|XT[0-9]{4}[A-Z0-9-]*|CPH[0-9]{4}|OPD[0-9]{4}|TB[0-9]{3}[A-Z0-9]*|PA[0-9]{4}|V[0-9]{4}[A-Z0-9]*|PK[A-Z0-9]{4,}|PH[YZ][0-9]{3}|PJ[A-Z0-9]{4,}|I[0-9]{4}|(?:2[2-6][0-9]{3}[A-Z0-9]{3,})|(?:1[4-7][ZTU][0-9]{2}[A-Z0-9-]*))\b""", RegexOption.IGNORE_CASE)
    private val LG_GRAM = Regex("""\b(14|15|16|17)(Z9[0-9][A-Z0-9-]*|T9[0-9][A-Z0-9-]*|U7[0-9][A-Z0-9-]*)\b""", RegexOption.IGNORE_CASE)
    private val ASUS_ROG = Regex("""\b(GA40[0-9][A-Z0-9-]*|GU60[0-9][A-Z0-9-]*|G614[A-Z0-9-]*|G634[A-Z0-9-]*|G814[A-Z0-9-]*|GV[0-9]{3}[A-Z0-9-]*|GZ[0-9]{3}[A-Z0-9-]*)\b""", RegexOption.IGNORE_CASE)
    private val ASUS_ZEN = Regex("""\b(UX[0-9]{4}[A-Z0-9-]*|UM[0-9]{4}[A-Z0-9-]*|S5[0-9]{3}[A-Z0-9-]*|M1[0-9]{3}[A-Z0-9-]*|X1[0-9]{3}[A-Z0-9-]*|FA[0-9]{3}[A-Z0-9-]*|FX[0-9]{3}[A-Z0-9-]*)\b""", RegexOption.IGNORE_CASE)
    private val ACER_MODEL = Regex("""\b(SFG[0-9-]+|SFX[0-9-]+|SFE[0-9-]+|PHN[0-9-]+|PH[0-9]{2,3}[A-Z0-9-]*|ANV?[0-9]{2,3}[A-Z0-9-]*)\b""", RegexOption.IGNORE_CASE)
    private val BRAND = Regex("^(SAMSUNG|XIAOMI|REDMI|POCO|LENOVO|MOTOROLA|MOTO|HONOR|OPPO|ONEPLUS|VIVO|IQOO|LG|HP|ASUS|MSI|ACER)\\s+")

    private fun korean(): Boolean = Locale.getDefault().language.equals("ko", true)

    /** Siren's own in-app Connect device ("Siren", "Siren 테스트 (…)", "Siren Next (…)"): never renamed. */
    fun isSirenName(name: String?): Boolean = name?.trim()?.startsWith("Siren", ignoreCase = true) == true

    /**
     * The release app ("Siren") or the test build beside it (package ….next) by its application id. (3.11.0, user 12-23:
     * the test build is "Siren 테스트", as its icon says; test builds before it are still "Siren Next" on Connect.)
     */
    fun sirenPrefix(appId: String): String = if (appId.endsWith(".next")) "Siren 테스트" else "Siren"

    private val REGISTERED = Regex("^Siren( 테스트| Next)?( \\(.*\\))?$")

    /** A name a Siren app registers on Connect, of this version or an older one: "Siren (…)", "Siren 테스트 (…)", "Siren Next (…)". */
    fun isRegistered(name: String): Boolean = REGISTERED.matches(name.trim())

    /**
     * The other Siren app on this same phone (b84: the release app and the test build side by side): a Siren device that
     * is not this app's own ([ownId]) with the same phone name in brackets as this app's ([ownName], "Siren 테스트 (Galaxy
     * Z Fold6)" ↔ "Siren (Galaxy Z Fold6)"; until both are 2.6.1 they may even be called the same). Another phone's or
     * tablet's Siren has its own name.
     */
    fun isSibling(id: String, name: String, ownId: String?, ownName: String?): Boolean {
        if (ownName.isNullOrEmpty() || id == ownId || !isSirenName(name) || !isSirenName(ownName)) return false
        fun phone(n: String) = n.trim().substringAfter('(', "").substringBeforeLast(')').trim()
        val a = phone(name); val b = phone(ownName)
        return a.isNotEmpty() && a == b
    }

    /** [rawName] with a known model code replaced by its official name; "" for an empty or "unknown" name. */
    fun resolve(rawName: String?, manufacturer: String = "", ko: Boolean = korean()): String {
        if (rawName == null) return ""
        var s = rawName.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        if (s.isEmpty() || s.equals("unknown", true)) return ""
        val upper = s.uppercase(Locale.US)
        val mfr = manufacturer.trim().lowercase(Locale.US)

        // the whole name (after an optional brand, "Samsung SM-S948N") or a code inside it is a known model
        val stripped = upper.replaceFirst(BRAND, "")
        for (r in RULES) if (stripped.startsWith(r.prefix) || upper.contains(r.prefix)) return if (ko) r.ko else r.en

        LG_GRAM.find(upper)?.let { m ->
            val sz = m.groupValues[1]
            val series = m.groupValues[2]
            return when {
                series.startsWith("U") -> (if (ko) "LG 울트라PC " else "LG UltraPC ") + sz
                series.startsWith("T") -> (if (ko) "LG 그램 360 " else "LG gram 360 ") + sz
                else -> (if (ko) "LG 그램 " else "LG gram ") + sz
            }
        }
        ASUS_ROG.find(upper)?.let { m ->
            val code = m.groupValues[1]
            return when {
                code.startsWith("GA") || code.startsWith("GU") -> "ASUS ROG Zephyrus"
                code.startsWith("GV") || code.startsWith("GZ") -> "ASUS ROG Flow"
                else -> "ASUS ROG Strix"
            }
        }
        ASUS_ZEN.find(upper)?.let { m ->
            val code = m.groupValues[1]
            return when {
                code.startsWith("UX") || code.startsWith("UM") -> "ASUS Zenbook"
                code.startsWith("FA") || code.startsWith("FX") -> "ASUS TUF Gaming"
                else -> "ASUS Vivobook"
            }
        }
        ACER_MODEL.find(upper)?.let { m ->
            val code = m.groupValues[1]
            return when {
                code.startsWith("SF") -> "Acer Swift"
                code.startsWith("PH") -> "Acer Predator Helios"
                else -> "Acer Nitro"
            }
        }

        // laptops that report raw internal strings ("Galaxy Book6 Ultra - PVAL")
        s = s.replace(Regex("\\s+-\\s+(PVAL|EVT|DVT|PVT|MP).*$"), "").trim()
        if (upper.contains("GALAXY BOOK")) {
            return if (ko) s.replaceFirst(Regex("(?i)^Samsung\\s+"), "").replaceFirst(Regex("(?i)Galaxy Book"), "갤럭시 북")
                .replaceFirst(Regex("(?i)\\bUltra\\b"), "울트라").replaceFirst(Regex("(?i)\\bPro\\b"), "프로") else s
        }
        if (upper.contains("LENOVO") || mfr.contains("lenovo") || upper.contains("THINKPAD") || upper.contains("LEGION") || upper.contains("YOGA") || upper.contains("IDEAPAD")) {
            if (upper.contains("THINKPAD")) return s.replaceFirst(Regex("(?i)^Lenovo\\s+"), "Lenovo ").trim()
            if (upper.contains("LEGION") || upper.contains("YOGA") || upper.contains("IDEAPAD")) return s
        }
        if ((upper.contains("HP ") || mfr.contains("hp") || mfr.contains("hewlett")) &&
            listOf("SPECTRE", "OMNIBOOK", "ENVY", "ELITEBOOK", "PROBOOK", "OMEN", "VICTUS", "PAVILION").any { upper.contains(it) }) return s
        if ((upper.contains("MSI") || mfr.contains("micro-star") || mfr.contains("msi")) &&
            listOf("STEALTH", "RAIDER", "TITAN", "VECTOR", "KATANA", "PRESTIGE", "SUMMIT", "MODERN", "CLAW").any { upper.contains(it) }) return s

        // a code not listed yet, with a known manufacturer: "Samsung SM-X999"
        if (CODE_ONLY.matches(s) && mfr.isNotEmpty() && !s.lowercase(Locale.US).startsWith(mfr))
            return mfr.substring(0, 1).uppercase(Locale.US) + mfr.substring(1) + " " + s
        return s
    }

    /** A Connect device's name as shown: resolved, except Siren's own devices; the raw name when nothing is left. */
    fun connectName(raw: String): String = if (isSirenName(raw)) raw else resolve(raw).ifEmpty { raw }

    @Volatile private var cachedName: String? = null
    @Volatile private var cachedLang = ""

    /** This phone's official name (its own name in Settings, else the model), cached per language. */
    fun localDeviceName(c: Context?): String {
        val lang = Locale.getDefault().language
        cachedName?.let { if (lang == cachedLang) return it }
        var custom: String? = null
        if (c != null) {
            custom = runCatching { Settings.Global.getString(c.contentResolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            if (custom.isNullOrBlank()) custom = runCatching { Settings.Secure.getString(c.contentResolver, "bluetooth_name") }.getOrNull()
        }
        val mfr = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        var result = ""
        if (!custom.isNullOrBlank() && !custom.trim().equals("unknown", true)) result = resolve(custom, mfr)
        else if (model.isNotEmpty() && !model.equals("robolectric", true)) result = resolve(model, mfr)
        cachedLang = lang
        cachedName = result
        return result
    }
}
