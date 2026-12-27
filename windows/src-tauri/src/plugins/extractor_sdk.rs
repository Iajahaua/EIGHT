use regex::Regex;
use std::sync::OnceLock;

fn packer_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r#"(?s)eval\(function\(p,a,c,k,e,[rd]\)\{.*?\}\(\s*['"]((?:[^'"\\]|\\.)*)['"]\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*['"]((?:[^'"\\]|\\.)*)['"]\s*\.split\(\s*['"]\|['"]\s*\)"#,
        )
        .expect("valid packer regex")
    })
}

fn word_regex() -> &'static Regex {
    static WORD_RE: OnceLock<Regex> = OnceLock::new();
    WORD_RE.get_or_init(|| Regex::new(r"\b\w+\b").expect("word regex"))
}

fn unescape_js_literal(raw: &str) -> String {
    let mut out = String::with_capacity(raw.len());
    let mut chars = raw.chars();
    while let Some(ch) = chars.next() {
        if ch == '\\' {
            match chars.next() {
                Some('\\') => out.push('\\'),
                Some('\'') => out.push('\''),
                Some('"') => out.push('"'),
                Some('n') => out.push('\n'),
                Some('r') => out.push('\r'),
                Some('t') => out.push('\t'),
                Some(other) => {
                    out.push('\\');
                    out.push(other);
                }
                None => out.push('\\'),
            }
        } else {
            out.push(ch);
        }
    }
    out
}

/// Decodes Dean Edwards p.a.c.k.e.r obfuscated JavaScript blocks commonly used by video hosts.
pub fn unpack_packer(packed: &str) -> String {
    let re = packer_regex();
    let word_re = word_regex();
    let mut blocks = Vec::new();

    for caps in re.captures_iter(packed) {
        let raw_payload = caps.get(1).map(|m| m.as_str()).unwrap_or("");
        let payload = unescape_js_literal(raw_payload);
        let radix: u32 = caps.get(2).and_then(|m| m.as_str().parse().ok()).unwrap_or(36).clamp(2, 62);
        let count: usize = caps.get(3).and_then(|m| m.as_str().parse().ok()).unwrap_or(0);
        let symtab: Vec<&str> = caps.get(4).map(|m| m.as_str()).unwrap_or("").split('|').collect();

        let decoded = word_re
            .replace_all(&payload, |wcaps: &regex::Captures| {
                let word = &wcaps[0];
                if let Some(idx) = decode_base(word, radix) {
                    if let Some(&sym) = symtab.get(idx) {
                        if (count == 0 || idx < count.max(symtab.len())) && !sym.is_empty() {
                            return sym.to_string();
                        }
                    }
                }
                word.to_string()
            })
            .into_owned();
        blocks.push(decoded);
    }

    if blocks.is_empty() {
        packed.to_string()
    } else {
        blocks.join("\n")
    }
}

fn decode_base(token: &str, radix: u32) -> Option<usize> {
    const ALPHABET: &[u8] = b"0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    let mut val: usize = 0;
    for b in token.bytes() {
        let pos = ALPHABET.iter().position(|&c| c == b)?;
        if pos as u32 >= radix {
            return None;
        }
        val = val.checked_mul(radix as usize)?.checked_add(pos)?;
    }
    Some(val)
}
