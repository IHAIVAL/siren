//! Credit lines some providers time like lyrics ("作词 : なとり", "Composer: …"): never the sung line (user 12-02).

use regex::Regex;
use siren_text::{re, trim};
use std::sync::LazyLock;

static CREDIT: LazyLock<Regex> = LazyLock::new(|| {
    re(concat!(
        r"(?i)^\s*(作词|作詞|作曲|编曲|編曲|词|詞|曲|制作人|製作人|监制|監製|混音|母带|和声|和聲|录音|錄音|",
        r"吉他|贝斯|貝斯|鼓|弦乐|弦樂|出品|发行|發行|OP|SP|lyrics?|lyricist|composer|composed by|written by|words by|music by|",
        r"arranger|arranged by|producer|produced by|mixed by|mastered by|mixing|mastering)\s*[:：]"
    ))
});

pub fn is_credit_line(text: &str) -> bool {
    CREDIT.is_match(text) || text.contains("著作权") || text.contains("著作權")
}

/// What a credit line's label says, in Korean (b42, user "가사 시작할때 곡? 작곡? 이런거 한글로 나오게").
fn in_korean(label: &str) -> Option<&'static str> {
    Some(match label {
        "作词" | "作詞" | "词" | "詞" | "lyrics" | "lyric" | "lyricist" | "written by" | "words by" => "작사",
        "作曲" | "曲" | "composer" | "composed by" | "music by" => "작곡",
        "编曲" | "編曲" | "arranger" | "arranged by" => "편곡",
        "制作人" | "製作人" | "producer" | "produced by" => "프로듀서",
        "监制" | "監製" => "총괄 프로듀서",
        "混音" | "mixed by" | "mixing" => "믹싱",
        "母带" | "mastered by" | "mastering" => "마스터링",
        "和声" | "和聲" => "코러스",
        "录音" | "錄音" => "녹음",
        "吉他" => "기타",
        "贝斯" | "貝斯" => "베이스",
        "鼓" => "드럼",
        "弦乐" | "弦樂" => "현악",
        "出品" => "제작",
        "发行" | "發行" => "발매",
        _ => return None,
    })
}

/// A credit line with its label in Korean, the names as they are: "作词 : Vaundy" → "작사: Vaundy". A line whose label is
/// not known (OP, SP, the copyright notice) stays as it is.
pub fn credit_in_korean(text: &str) -> String {
    let known = CREDIT
        .captures(text)
        .and_then(|m| Some((in_korean(&m.get(1)?.as_str().to_lowercase())?, m.get(0)?.end())));
    known.map_or_else(|| text.into(), |(ko, end)| format!("{ko}: {}", trim(&text[end..])))
}
