//! Connect devices' names: hardware model codes (SM-F956N, 24129PN74G, XT2451-3, NT960XGL, 16Z90S…) to the products'
//! official names, in English or Korean.
//!
//! Ported from Prism's DeviceNames.java (Bundelldebug/prism-music-android 259c566a), MIT License, Copyright (c) the Prism
//! authors; see LICENSE.

use crate::spotify::is_siren_name;
use siren_text::regex::Regex;
use siren_text::{re, trim};
use std::sync::LazyLock;

/// A code's beginning, the name in English and in Korean.
#[rustfmt::skip]
const MODELS: &[(&str, &str, &str)] = &[
    // Samsung Galaxy S series
    ("SM-S948", "Galaxy S26 Ultra", "갤럭시 S26 울트라"),
    ("SM-S946", "Galaxy S26+", "갤럭시 S26+"),
    ("SM-S941", "Galaxy S26", "갤럭시 S26"),
    ("SM-S938", "Galaxy S25 Ultra", "갤럭시 S25 울트라"),
    ("SM-S937", "Galaxy S25 Edge", "갤럭시 S25 엣지"),
    ("SM-S936", "Galaxy S25+", "갤럭시 S25+"),
    ("SM-S931", "Galaxy S25", "갤럭시 S25"),
    ("SM-S928", "Galaxy S24 Ultra", "갤럭시 S24 울트라"),
    ("SM-S926", "Galaxy S24+", "갤럭시 S24+"),
    ("SM-S921", "Galaxy S24", "갤럭시 S24"),
    ("SM-S721", "Galaxy S24 FE", "갤럭시 S24 FE"),
    ("SM-S918", "Galaxy S23 Ultra", "갤럭시 S23 울트라"),
    ("SM-S916", "Galaxy S23+", "갤럭시 S23+"),
    ("SM-S911", "Galaxy S23", "갤럭시 S23"),
    ("SM-S711", "Galaxy S23 FE", "갤럭시 S23 FE"),
    ("SM-S908", "Galaxy S22 Ultra", "갤럭시 S22 울트라"),
    ("SM-S906", "Galaxy S22+", "갤럭시 S22+"),
    ("SM-S901", "Galaxy S22", "갤럭시 S22"),
    ("SM-G998", "Galaxy S21 Ultra", "갤럭시 S21 울트라"),
    ("SM-G996", "Galaxy S21+", "갤럭시 S21+"),
    ("SM-G991", "Galaxy S21", "갤럭시 S21"),
    ("SM-G990", "Galaxy S21 FE", "갤럭시 S21 FE"),
    ("SM-G988", "Galaxy S20 Ultra", "갤럭시 S20 울트라"),
    ("SM-G986", "Galaxy S20+", "갤럭시 S20+"),
    ("SM-G981", "Galaxy S20", "갤럭시 S20"),
    // Samsung Galaxy Z Fold / Flip / Note / A
    ("SM-F966", "Galaxy Z Fold7", "갤럭시 Z 폴드7"),
    ("SM-F958", "Galaxy Z Fold Special Edition", "갤럭시 Z 폴드 스페셜 에디션"),
    ("SM-F956", "Galaxy Z Fold6", "갤럭시 Z 폴드6"),
    ("SM-F946", "Galaxy Z Fold5", "갤럭시 Z 폴드5"),
    ("SM-F936", "Galaxy Z Fold4", "갤럭시 Z 폴드4"),
    ("SM-F926", "Galaxy Z Fold3", "갤럭시 Z 폴드3"),
    ("SM-F916", "Galaxy Z Fold2", "갤럭시 Z 폴드2"),
    ("SM-F766", "Galaxy Z Flip7", "갤럭시 Z 플립7"),
    ("SM-F741", "Galaxy Z Flip6", "갤럭시 Z 플립6"),
    ("SM-F731", "Galaxy Z Flip5", "갤럭시 Z 플립5"),
    ("SM-F721", "Galaxy Z Flip4", "갤럭시 Z 플립4"),
    ("SM-F711", "Galaxy Z Flip3", "갤럭시 Z 플립3"),
    ("SM-N986", "Galaxy Note20 Ultra", "갤럭시 노트20 울트라"),
    ("SM-N981", "Galaxy Note20", "갤럭시 노트20"),
    ("SM-A566", "Galaxy A56 5G", "갤럭시 A56 5G"),
    ("SM-A556", "Galaxy A55 5G", "갤럭시 A55 5G"),
    ("SM-A546", "Galaxy A54 5G", "갤럭시 A54 5G"),
    ("SM-A366", "Galaxy A36 5G", "갤럭시 A36 5G"),
    ("SM-A356", "Galaxy A35 5G", "갤럭시 A35 5G"),
    ("SM-A346", "Galaxy A34 5G", "갤럭시 A34 5G"),
    ("SM-A256", "Galaxy A25 5G", "갤럭시 A25 5G"),
    ("SM-A165", "Galaxy A16", "갤럭시 A16"),
    ("SM-A155", "Galaxy A15", "갤럭시 A15"),
    // Samsung Galaxy Tab
    ("SM-X93", "Galaxy Tab S11 Ultra", "갤럭시 탭 S11 울트라"),
    ("SM-X83", "Galaxy Tab S11+", "갤럭시 탭 S11+"),
    ("SM-X73", "Galaxy Tab S11", "갤럭시 탭 S11"),
    ("SM-X92", "Galaxy Tab S10 Ultra", "갤럭시 탭 S10 울트라"),
    ("SM-X82", "Galaxy Tab S10+", "갤럭시 탭 S10+"),
    ("SM-X62", "Galaxy Tab S10 FE+", "갤럭시 탭 S10 FE+"),
    ("SM-X52", "Galaxy Tab S10 FE", "갤럭시 탭 S10 FE"),
    ("SM-X91", "Galaxy Tab S9 Ultra", "갤럭시 탭 S9 울트라"),
    ("SM-X81", "Galaxy Tab S9+", "갤럭시 탭 S9+"),
    ("SM-X71", "Galaxy Tab S9", "갤럭시 탭 S9"),
    ("SM-X61", "Galaxy Tab S9 FE+", "갤럭시 탭 S9 FE+"),
    ("SM-X51", "Galaxy Tab S9 FE", "갤럭시 탭 S9 FE"),
    ("SM-X90", "Galaxy Tab S8 Ultra", "갤럭시 탭 S8 울트라"),
    ("SM-X80", "Galaxy Tab S8+", "갤럭시 탭 S8+"),
    ("SM-X70", "Galaxy Tab S8", "갤럭시 탭 S8"),
    ("SM-X21", "Galaxy Tab A9+", "갤럭시 탭 A9+"),
    ("SM-X11", "Galaxy Tab A9", "갤럭시 탭 A9"),
    // Samsung Galaxy Book
    ("NT960", "Galaxy Book Ultra/Pro 16", "갤럭시 북 울트라/프로 16"),
    ("NP960", "Galaxy Book Ultra/Pro 16", "갤럭시 북 울트라/프로 16"),
    ("960X", "Galaxy Book Ultra/Pro 16", "갤럭시 북 울트라/프로 16"),
    ("NT950", "Galaxy Book Pro 360", "갤럭시 북 프로 360"),
    ("NP950", "Galaxy Book Pro 360", "갤럭시 북 프로 360"),
    ("950X", "Galaxy Book Pro 360", "갤럭시 북 프로 360"),
    ("NT940", "Galaxy Book Pro 14", "갤럭시 북 프로 14"),
    ("NP940", "Galaxy Book Pro 14", "갤럭시 북 프로 14"),
    ("940X", "Galaxy Book Pro 14", "갤럭시 북 프로 14"),
    ("NT750", "Galaxy Book", "갤럭시 북"),
    ("NP750", "Galaxy Book", "갤럭시 북"),
    ("750X", "Galaxy Book", "갤럭시 북"),
    // Xiaomi / Redmi / POCO phones & tablets
    ("25010PN30", "Xiaomi 15 Ultra", "샤오미 15 울트라"),
    ("24129PN74", "Xiaomi 15", "샤오미 15"),
    ("24116PN5B", "Xiaomi 15 Pro", "샤오미 15 프로"),
    ("24030PN60", "Xiaomi 14 Ultra", "샤오미 14 울트라"),
    ("23116PN5B", "Xiaomi 14 Pro", "샤오미 14 프로"),
    ("23127PN0C", "Xiaomi 14", "샤오미 14"),
    ("2407FPN8E", "Xiaomi 14T Pro", "샤오미 14T 프로"),
    ("2406APNFAG", "Xiaomi 14T", "샤오미 14T"),
    ("2210132", "Xiaomi 13 Pro", "샤오미 13 프로"),
    ("2211133", "Xiaomi 13", "샤오미 13"),
    ("2405CPX3D", "Xiaomi MIX Flip", "샤오미 MIX 플립"),
    ("24072PX77C", "Xiaomi MIX Fold 4", "샤오미 MIX 폴드 4"),
    ("24090RA29", "Redmi Note 14 Pro+", "레드미 노트 14 프로+"),
    ("24115RA8E", "Redmi Note 14 Pro", "레드미 노트 14 프로"),
    ("2312DRA50", "Redmi Note 13 Pro", "레드미 노트 13 프로"),
    ("24069PC21", "POCO F6", "POCO F6"),
    ("2409FPCC4", "POCO X7", "POCO X7"),
    ("2410CRP4C", "Xiaomi Pad 7 Pro", "샤오미 패드 7 프로"),
    ("24091RPAD", "Xiaomi Pad 7", "샤오미 패드 7"),
    ("24018RPAC", "Xiaomi Pad 6S Pro", "샤오미 패드 6S 프로"),
    ("23043RP34", "Xiaomi Pad 6", "샤오미 패드 6"),
    ("2405CRPFD", "Redmi Pad Pro", "레드미 패드 프로"),
    // Lenovo phones & tablets
    ("TB321FU", "Lenovo Legion Tab (Y700)", "레노버 리전 탭 (Y700)"),
    ("TB320FC", "Lenovo Legion Y700", "레노버 리전 Y700"),
    ("TB373FU", "Lenovo Idea Tab Pro", "레노버 아이디어 탭 프로"),
    ("TB371FC", "Lenovo Xiaoxin Pad Pro 12.7", "레노버 샤오신 패드 프로 12.7"),
    ("TB351FU", "Lenovo Tab M11", "레노버 탭 M11"),
    ("TB350FU", "Lenovo Tab P12", "레노버 탭 P12"),
    ("TB570FU", "Lenovo Tab Extreme", "레노버 탭 익스트림"),
    // Motorola phones & tablets
    ("XT2551", "Motorola Razr 60 Ultra", "모토로라 레이저 60 울트라"),
    ("XT2553", "Motorola Razr 60", "모토로라 레이저 60"),
    ("XT2451", "Motorola Razr 50 Ultra", "모토로라 레이저 50 울트라"),
    ("XT2453", "Motorola Razr 50", "모토로라 레이저 50"),
    ("XT2321", "Motorola Razr 40 Ultra", "모토로라 레이저 40 울트라"),
    ("XT2401", "Motorola Edge 50 Ultra", "모토로라 엣지 50 울트라"),
    ("XT2403", "Motorola Edge 50 Pro", "모토로라 엣지 50 프로"),
    ("XT2427", "Motorola Edge 50 Neo", "모토로라 엣지 50 네오"),
    ("XT2405", "Motorola Edge 50 Fusion", "모토로라 엣지 50 퓨전"),
    ("XT2431", "Motorola Moto G85", "모토로라 모토 G85"),
    ("XT2417", "Motorola Moto G55", "모토로라 모토 G55"),
    ("XT2415", "Motorola Moto G35", "모토로라 모토 G35"),
    ("XT2175", "Motorola Moto Tab G70", "모토로라 모토 탭 G70"),
    // Honor phones & tablets
    ("PTP-N49", "HONOR Magic7 Pro", "아너 매직7 프로"),
    ("PTP-AN10", "HONOR Magic7 Pro", "아너 매직7 프로"),
    ("BVL-N49", "HONOR Magic6 Pro", "아너 매직6 프로"),
    ("BVL-AN16", "HONOR Magic6 Pro", "아너 매직6 프로"),
    ("FCP-N49", "HONOR Magic V3", "아너 매직 V3"),
    ("FCP-AN10", "HONOR Magic V3", "아너 매직 V3"),
    ("VER-N49", "HONOR Magic V2", "아너 매직 V2"),
    ("VER-AN10", "HONOR Magic V2", "아너 매직 V2"),
    ("FRI-AN00", "HONOR Magic Vs3", "아너 매직 Vs3"),
    ("ELP-NX9", "HONOR 200 Pro", "아너 200 프로"),
    ("ELI-NX9", "HONOR 200", "아너 200"),
    ("AMP-AN00", "HONOR 300 Pro", "아너 300 프로"),
    ("ROD2-W09", "HONOR MagicPad 2", "아너 매직패드 2"),
    ("HEY2-W09", "HONOR Pad 9", "아너 패드 9"),
    // Oppo phones & tablets
    ("PKC110", "OPPO Find X8 Pro", "오포 파인드 X8 프로"),
    ("CPH2659", "OPPO Find X8 Pro", "오포 파인드 X8 프로"),
    ("PKB110", "OPPO Find X8", "오포 파인드 X8"),
    ("CPH2651", "OPPO Find X8", "오포 파인드 X8"),
    ("PHY110", "OPPO Find X7 Ultra", "오포 파인드 X7 울트라"),
    ("PHZ110", "OPPO Find X7", "오포 파인드 X7"),
    ("PKH110", "OPPO Find N5", "오포 파인드 N5"),
    ("CPH2671", "OPPO Find N5", "오포 파인드 N5"),
    ("CPH2499", "OPPO Find N3", "오포 파인드 N3"),
    ("CPH2519", "OPPO Find N3 Flip", "오포 파인드 N3 플립"),
    ("CPH2639", "OPPO Reno12 Pro", "오포 리노12 프로"),
    ("CPH2625", "OPPO Reno12", "오포 리노12"),
    ("PKM110", "OPPO Reno13 Pro", "오포 리노13 프로"),
    ("OPD2404", "OPPO Pad 3 Pro", "오포 패드 3 프로"),
    ("OPD2401", "OPPO Pad 3", "오포 패드 3"),
    ("OPD2201", "OPPO Pad 2", "오포 패드 2"),
    // OnePlus phones & tablets
    ("CPH2653", "OnePlus 13", "원플러스 13"),
    ("CPH2655", "OnePlus 13", "원플러스 13"),
    ("PJZ110", "OnePlus 13", "원플러스 13"),
    ("CPH2645", "OnePlus 13R", "원플러스 13R"),
    ("CPH2691", "OnePlus 13R", "원플러스 13R"),
    ("CPH2581", "OnePlus 12", "원플러스 12"),
    ("CPH2583", "OnePlus 12", "원플러스 12"),
    ("PJD110", "OnePlus 12", "원플러스 12"),
    ("CPH2611", "OnePlus 12R", "원플러스 12R"),
    ("CPH2609", "OnePlus 12R", "원플러스 12R"),
    ("CPH2449", "OnePlus 11", "원플러스 11"),
    ("CPH2551", "OnePlus Open", "원플러스 오픈"),
    ("CPH2663", "OnePlus Nord 4", "원플러스 노드 4"),
    ("OPD2403", "OnePlus Pad 2", "원플러스 패드 2"),
    ("OPD2203", "OnePlus Pad", "원플러스 패드"),
    // Vivo & iQOO phones & tablets
    ("V2413", "vivo X200 Pro", "비보 X200 프로"),
    ("V2415", "vivo X200 Pro mini", "비보 X200 프로 미니"),
    ("V2405", "vivo X200", "비보 X200"),
    ("V2366", "vivo X100 Ultra", "비보 X100 울트라"),
    ("V2324", "vivo X100 Pro", "비보 X100 프로"),
    ("V2309", "vivo X100", "비보 X100"),
    ("V2337", "vivo X Fold3 Pro", "비보 X 폴드3 프로"),
    ("V2303", "vivo X Fold3", "비보 X 폴드3"),
    ("PA2473", "vivo Pad3 Pro", "비보 패드3 프로"),
    ("V2408", "iQOO 13", "iQOO 13"),
    ("I2401", "iQOO 13", "iQOO 13"),
    ("V2307", "iQOO 12", "iQOO 12"),
    ("I2220", "iQOO 12", "iQOO 12"),
    ("V2425", "iQOO Neo10", "iQOO Neo10"),
    ("V2338", "iQOO Neo9", "iQOO Neo9"),
    ("V2361", "iQOO Z9", "iQOO Z9"),
    ("PA2475", "iQOO Pad2 Pro", "iQOO 패드2 프로"),
];

/// A pattern of the names, whatever its case.
fn any_case(pattern: &str) -> Regex {
    re(&format!("(?i){pattern}"))
}

static CODE_ONLY: LazyLock<Regex> = LazyLock::new(|| {
    any_case(
        r"^\b(SM-[A-Z0-9-]+|NT[0-9]{3}[A-Z0-9-]*|NP[0-9]{3}[A-Z0-9-]*|XT[0-9]{4}[A-Z0-9-]*|CPH[0-9]{4}|OPD[0-9]{4}|TB[0-9]{3}[A-Z0-9]*|PA[0-9]{4}|V[0-9]{4}[A-Z0-9]*|PK[A-Z0-9]{4,}|PH[YZ][0-9]{3}|PJ[A-Z0-9]{4,}|I[0-9]{4}|(?:2[2-6][0-9]{3}[A-Z0-9]{3,})|(?:1[4-7][ZTU][0-9]{2}[A-Z0-9-]*))\b$",
    )
});
static LG_GRAM: LazyLock<Regex> =
    LazyLock::new(|| any_case(r"\b(14|15|16|17)(Z9[0-9][A-Z0-9-]*|T9[0-9][A-Z0-9-]*|U7[0-9][A-Z0-9-]*)\b"));
static ASUS_ROG: LazyLock<Regex> = LazyLock::new(|| {
    any_case(
        r"\b(GA40[0-9][A-Z0-9-]*|GU60[0-9][A-Z0-9-]*|G614[A-Z0-9-]*|G634[A-Z0-9-]*|G814[A-Z0-9-]*|GV[0-9]{3}[A-Z0-9-]*|GZ[0-9]{3}[A-Z0-9-]*)\b",
    )
});
static ASUS_ZEN: LazyLock<Regex> = LazyLock::new(|| {
    any_case(
        r"\b(UX[0-9]{4}[A-Z0-9-]*|UM[0-9]{4}[A-Z0-9-]*|S5[0-9]{3}[A-Z0-9-]*|M1[0-9]{3}[A-Z0-9-]*|X1[0-9]{3}[A-Z0-9-]*|FA[0-9]{3}[A-Z0-9-]*|FX[0-9]{3}[A-Z0-9-]*)\b",
    )
});
static ACER: LazyLock<Regex> = LazyLock::new(|| {
    any_case(r"\b(SFG[0-9-]+|SFX[0-9-]+|SFE[0-9-]+|PHN[0-9-]+|PH[0-9]{2,3}[A-Z0-9-]*|ANV?[0-9]{2,3}[A-Z0-9-]*)\b")
});
static BRAND: LazyLock<Regex> = LazyLock::new(|| {
    re(r"^(SAMSUNG|XIAOMI|REDMI|POCO|LENOVO|MOTOROLA|MOTO|HONOR|OPPO|ONEPLUS|VIVO|IQOO|LG|HP|ASUS|MSI|ACER)\s+")
});
static BREAKS: LazyLock<Regex> = LazyLock::new(|| re(r"[\r\n\t]+"));
static BUILD: LazyLock<Regex> = LazyLock::new(|| re(r"\s+-\s+(PVAL|EVT|DVT|PVT|MP).*$"));
/// What of a Galaxy Book's own name is said otherwise in Korean.
static BOOK_IN_KOREAN: LazyLock<[(Regex, &str); 4]> = LazyLock::new(|| {
    [
        (any_case(r"^Samsung\s+"), ""),
        (any_case("Galaxy Book"), "갤럭시 북"),
        (any_case(r"\bUltra\b"), "울트라"),
        (any_case(r"\bPro\b"), "프로"),
    ]
});
static LENOVO: LazyLock<Regex> = LazyLock::new(|| any_case(r"^Lenovo\s+"));

/// `raw` with a known model code replaced by its official name; "" for an empty or "unknown" name.
pub fn resolve(raw: &str, manufacturer: &str, korean: bool) -> String {
    let s = BREAKS.replace_all(raw, " ");
    let s = trim(&s);
    if s.is_empty() || s.eq_ignore_ascii_case("unknown") {
        return String::new();
    }
    let upper = s.to_uppercase();
    let maker = trim(manufacturer).to_lowercase();
    let either = |en: &str, ko: &str| if korean { ko } else { en }.to_owned();

    // the whole name (after an optional brand, "Samsung SM-S948N") or a code inside it is a known model
    let bare = BRAND.replace(&upper, "");
    let model = MODELS.iter().find(|m| bare.starts_with(m.0) || upper.contains(m.0));
    if let Some((_, en, ko)) = model {
        return either(en, ko);
    }
    if let Some(m) = LG_GRAM.captures(&upper) {
        return match &m[2][..1] {
            "U" => either("LG UltraPC ", "LG 울트라PC "),
            "T" => either("LG gram 360 ", "LG 그램 360 "),
            _ => either("LG gram ", "LG 그램 "),
        } + &m[1];
    }
    let series = |r: &Regex, named: &[(&str, &str)], other: &str| {
        let code = r.captures(&upper)?.get(1)?.as_str();
        let named = named.iter().find(|(start, _)| code.starts_with(start));
        Some(named.map_or(other, |n| n.1).to_owned())
    };
    let zephyrus = "ASUS ROG Zephyrus";
    let flow = "ASUS ROG Flow";
    let rog = [("GA", zephyrus), ("GU", zephyrus), ("GV", flow), ("GZ", flow)];
    let (zenbook, tuf) = ("ASUS Zenbook", "ASUS TUF Gaming");
    let zen = [("UX", zenbook), ("UM", zenbook), ("FA", tuf), ("FX", tuf)];
    let acer = [("SF", "Acer Swift"), ("PH", "Acer Predator Helios")];
    if let Some(name) = series(&ASUS_ROG, &rog, "ASUS ROG Strix")
        .or_else(|| series(&ASUS_ZEN, &zen, "ASUS Vivobook"))
        .or_else(|| series(&ACER, &acer, "Acer Nitro"))
    {
        return name;
    }

    // laptops that report raw internal strings ("Galaxy Book6 Ultra - PVAL")
    let s = BUILD.replace_all(s, "");
    let s = trim(&s);
    let has = |words: &[&str]| words.iter().any(|w| upper.contains(w));
    if has(&["GALAXY BOOK"]) {
        let start = s.to_owned();
        return if korean {
            BOOK_IN_KOREAN
                .iter()
                .fold(start, |s, (what, ko)| what.replace(&s, *ko).into_owned())
        } else {
            start
        };
    }
    let families = ["LEGION", "YOGA", "IDEAPAD"];
    if has(&["LENOVO", "THINKPAD"]) || has(&families) || maker.contains("lenovo") {
        if has(&["THINKPAD"]) {
            return trim(&LENOVO.replace(s, "Lenovo ")).to_owned();
        }
        if has(&families) {
            return s.to_owned();
        }
    }
    let hp = [
        "SPECTRE",
        "OMNIBOOK",
        "ENVY",
        "ELITEBOOK",
        "PROBOOK",
        "OMEN",
        "VICTUS",
        "PAVILION",
    ];
    let msi = [
        "STEALTH", "RAIDER", "TITAN", "VECTOR", "KATANA", "PRESTIGE", "SUMMIT", "MODERN", "CLAW",
    ];
    if (has(&["HP "]) || maker.contains("hp") || maker.contains("hewlett")) && has(&hp)
        || (has(&["MSI"]) || maker.contains("micro-star") || maker.contains("msi")) && has(&msi)
    {
        return s.to_owned();
    }

    // a code not listed yet, with a known manufacturer: "Samsung SM-X999"
    if let Some(first) = maker.chars().next()
        && CODE_ONLY.is_match(s)
        && !s.to_lowercase().starts_with(&maker)
    {
        let rest = &maker[first.len_utf8()..];
        return format!("{}{rest} {s}", first.to_uppercase());
    }
    s.to_owned()
}

/// A Connect device's name as shown: resolved, except Siren's own devices; the raw one when nothing is left.
pub fn connect_name(raw: &str, korean: bool) -> String {
    let name = if is_siren_name(raw) {
        String::new()
    } else {
        resolve(raw, "", korean)
    };
    if name.is_empty() { raw.to_owned() } else { name }
}
