use scraper::{ElementRef, Html, Selector};
use serde::Serialize;
use std::collections::HashMap;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DomNodeMatch {
    pub html: String,
    pub inner_html: String,
    pub text: String,
    pub attrs: HashMap<String, String>,
    pub path: Vec<usize>,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum Combinator {
    Descendant,
    Child,
    NextAdjacent,
    NextSibling,
}

struct SelectorStep {
    combinator: Combinator,
    base_selector: String,
    contains_needles: Vec<String>,
}

fn split_top_level_commas(raw: &str) -> Vec<&str> {
    let mut parts = Vec::new();
    let mut start = 0;
    let mut paren_depth: usize = 0;
    let mut quote: Option<char> = None;
    let mut escaped = false;
    for (idx, ch) in raw.char_indices() {
        if escaped {
            escaped = false;
            continue;
        }
        if let Some(q) = quote {
            if ch == '\\' {
                escaped = true;
            } else if ch == q {
                quote = None;
            }
            continue;
        }
        match ch {
            '"' | '\'' => quote = Some(ch),
            '(' | '[' => paren_depth += 1,
            ')' | ']' => paren_depth = paren_depth.saturating_sub(1),
            ',' if paren_depth == 0 => {
                let slice = raw[start..idx].trim();
                if !slice.is_empty() {
                    parts.push(slice);
                }
                start = idx + 1;
            }
            _ => {}
        }
    }
    let tail = raw[start..].trim();
    if !tail.is_empty() {
        parts.push(tail);
    }
    parts
}

fn extract_contains_filters(segment: &str) -> (String, Vec<String>) {
    let mut out = String::with_capacity(segment.len());
    let mut needles = Vec::new();
    let mut rest = segment.trim();
    while let Some(pos) = rest.find(":contains(") {
        out.push_str(&rest[..pos]);
        let after = &rest[pos + 10..];
        let mut quote: Option<char> = None;
        let mut escaped = false;
        let mut close_idx: Option<usize> = None;
        for (idx, ch) in after.char_indices() {
            if escaped {
                escaped = false;
                continue;
            }
            if let Some(q) = quote {
                if ch == '\\' {
                    escaped = true;
                } else if ch == q {
                    quote = None;
                }
                continue;
            }
            match ch {
                '"' | '\'' => quote = Some(ch),
                ')' => {
                    close_idx = Some(idx);
                    break;
                }
                _ => {}
            }
        }
        let Some(end) = close_idx else {
            out.push_str(&rest[pos..]);
            rest = "";
            break;
        };
        let needle = after[..end]
            .trim()
            .trim_matches('"')
            .trim_matches('\'')
            .to_lowercase();
        if !needle.is_empty() {
            needles.push(needle);
        }
        rest = &after[end + 1..];
    }
    out.push_str(rest);
    let trimmed = out.trim();
    let base = if trimmed.is_empty() {
        "*".to_string()
    } else {
        trimmed.to_string()
    };
    (base, needles)
}

fn parse_selector_steps(raw: &str) -> Vec<SelectorStep> {
    let mut steps = Vec::new();
    let mut cur = String::new();
    let mut next_comb = Combinator::Descendant;
    let mut paren_depth: usize = 0;
    let mut quote: Option<char> = None;
    let mut escaped = false;

    let push_step = |buf: &mut String, comb: Combinator, out: &mut Vec<SelectorStep>| {
        let trimmed = buf.trim();
        if !trimmed.is_empty() {
            let (base_selector, contains_needles) = extract_contains_filters(trimmed);
            out.push(SelectorStep {
                combinator: comb,
                base_selector,
                contains_needles,
            });
        }
        buf.clear();
    };

    for ch in raw.chars() {
        if escaped {
            cur.push(ch);
            escaped = false;
            continue;
        }
        if let Some(q) = quote {
            cur.push(ch);
            if ch == '\\' {
                escaped = true;
            } else if ch == q {
                quote = None;
            }
            continue;
        }
        match ch {
            '"' | '\'' => {
                quote = Some(ch);
                cur.push(ch);
            }
            '(' | '[' => {
                paren_depth += 1;
                cur.push(ch);
            }
            ')' | ']' => {
                paren_depth = paren_depth.saturating_sub(1);
                cur.push(ch);
            }
            '>' | '+' | '~' if paren_depth == 0 => {
                push_step(&mut cur, next_comb, &mut steps);
                next_comb = match ch {
                    '>' => Combinator::Child,
                    '+' => Combinator::NextAdjacent,
                    _ => Combinator::NextSibling,
                };
            }
            c if c.is_whitespace() && paren_depth == 0 => {
                if !cur.trim().is_empty() {
                    push_step(&mut cur, next_comb, &mut steps);
                    next_comb = Combinator::Descendant;
                }
            }
            _ => cur.push(ch),
        }
    }
    push_step(&mut cur, next_comb, &mut steps);
    steps
}

fn matches_all_contains(el: &ElementRef<'_>, needles: &[String]) -> bool {
    if needles.is_empty() {
        return true;
    }
    let hay = el.text().collect::<String>().to_lowercase();
    needles.iter().all(|n| hay.contains(n))
}

fn select_with_contains<'a>(
    roots: Vec<ElementRef<'a>>,
    selector_str: &str,
) -> Vec<ElementRef<'a>> {
    let mut results: Vec<ElementRef<'a>> = Vec::new();
    let mut seen: std::collections::HashSet<Vec<usize>> = std::collections::HashSet::new();

    for branch in split_top_level_commas(selector_str) {
        if !branch.contains(":contains(") {
            if let Ok(sel) = Selector::parse(branch) {
                for root in &roots {
                    for found in root.select(&sel) {
                        let path = path_of_element(found);
                        if seen.insert(path) {
                            results.push(found);
                        }
                    }
                }
            }
            continue;
        }
        let steps = parse_selector_steps(branch);
        if steps.is_empty() {
            continue;
        }
        let mut current = roots.clone();
        let mut valid = true;
        for step in &steps {
            let Ok(sel) = Selector::parse(&step.base_selector) else {
                valid = false;
                break;
            };
            let mut next_nodes = Vec::new();
            let mut step_seen = std::collections::HashSet::new();
            for node in &current {
                match step.combinator {
                    Combinator::Descendant => {
                        for cand in node.select(&sel) {
                            if cand.id() == node.id() {
                                continue;
                            }
                            if matches_all_contains(&cand, &step.contains_needles)
                                && step_seen.insert(path_of_element(cand))
                            {
                                next_nodes.push(cand);
                            }
                        }
                    }
                    Combinator::Child => {
                        for cand in node.child_elements() {
                            if sel.matches(&cand)
                                && matches_all_contains(&cand, &step.contains_needles)
                                && step_seen.insert(path_of_element(cand))
                            {
                                next_nodes.push(cand);
                            }
                        }
                    }
                    Combinator::NextAdjacent => {
                        if let Some(cand) = node.next_siblings().filter_map(ElementRef::wrap).next() {
                            if sel.matches(&cand)
                                && matches_all_contains(&cand, &step.contains_needles)
                                && step_seen.insert(path_of_element(cand))
                            {
                                next_nodes.push(cand);
                            }
                        }
                    }
                    Combinator::NextSibling => {
                        for cand in node.next_siblings().filter_map(ElementRef::wrap) {
                            if sel.matches(&cand)
                                && matches_all_contains(&cand, &step.contains_needles)
                                && step_seen.insert(path_of_element(cand))
                            {
                                next_nodes.push(cand);
                            }
                        }
                    }
                }
            }
            current = next_nodes;
            if current.is_empty() {
                break;
            }
        }
        if valid {
            for node in current {
                if seen.insert(path_of_element(node)) {
                    results.push(node);
                }
            }
        }
    }
    results
}

fn single_matches_with_contains(el: &ElementRef<'_>, selector_str: &str) -> bool {
    let trimmed = selector_str.trim();
    if trimmed.is_empty() {
        return true;
    }
    for branch in split_top_level_commas(trimmed) {
        let (base_sel, needles) = extract_contains_filters(branch);
        let matched = match Selector::parse(&base_sel) {
            Ok(sel) => sel.matches(el) && matches_all_contains(el, &needles),
            Err(_) => false,
        };
        if matched {
            return true;
        }
    }
    false
}

fn path_of_element(el: ElementRef<'_>) -> Vec<usize> {
    let mut rev_path = Vec::new();
    let mut cur = el;
    while let Some(parent_node) = cur.parent() {
        let Some(parent_el) = ElementRef::wrap(parent_node) else {
            break;
        };
        let idx = cur.prev_siblings().filter_map(ElementRef::wrap).count();
        rev_path.push(idx);
        cur = parent_el;
    }
    rev_path.reverse();
    rev_path
}

fn locate_element<'a>(doc: &'a Html, path: &[usize]) -> Option<ElementRef<'a>> {
    let mut cur = doc.root_element();
    for &idx in path {
        cur = cur.child_elements().nth(idx)?;
    }
    Some(cur)
}

fn to_match(el: ElementRef<'_>) -> DomNodeMatch {
    let mut attrs = HashMap::new();
    for (k, v) in el.value().attrs() {
        attrs.insert(k.to_string(), v.to_string());
    }
    let text = el.text().collect::<Vec<_>>().join(" ");
    DomNodeMatch {
        html: el.html(),
        inner_html: el.inner_html(),
        text: text.split_whitespace().collect::<Vec<_>>().join(" "),
        attrs,
        path: path_of_element(el),
    }
}

pub fn query_selector(raw_html: &str, selector_str: &str) -> Vec<DomNodeMatch> {
    let doc = Html::parse_document(raw_html);
    select_with_contains(vec![doc.root_element()], selector_str)
        .into_iter()
        .map(to_match)
        .collect()
}

pub fn traverse(raw_html: &str, paths_json: &str, op: &str, arg: &str) -> Vec<DomNodeMatch> {
    let doc = Html::parse_document(raw_html);
    let paths: Vec<Vec<usize>> = serde_json::from_str(paths_json).unwrap_or_default();

    let mut out = Vec::new();
    for p in paths {
        let Some(el) = locate_element(&doc, &p) else {
            continue;
        };
        match op {
            "find" => {
                for found in select_with_contains(vec![el], arg) {
                    out.push(to_match(found));
                }
            }
            "children" => {
                for child in el.child_elements() {
                    if single_matches_with_contains(&child, arg) {
                        out.push(to_match(child));
                    }
                }
            }
            "next" => {
                if let Some(next_el) = el.next_siblings().filter_map(ElementRef::wrap).next() {
                    if single_matches_with_contains(&next_el, arg) {
                        out.push(to_match(next_el));
                    }
                }
            }
            "prev" => {
                if let Some(prev_el) = el.prev_siblings().filter_map(ElementRef::wrap).next() {
                    if single_matches_with_contains(&prev_el, arg) {
                        out.push(to_match(prev_el));
                    }
                }
            }
            "parent" => {
                if let Some(parent_el) = el.parent().and_then(ElementRef::wrap) {
                    if single_matches_with_contains(&parent_el, arg) {
                        out.push(to_match(parent_el));
                    }
                }
            }
            "closest" => {
                let mut cur = Some(el);
                while let Some(cand) = cur {
                    if single_matches_with_contains(&cand, arg) {
                        out.push(to_match(cand));
                        break;
                    }
                    cur = cand.parent().and_then(ElementRef::wrap);
                }
            }
            "filter" => {
                if single_matches_with_contains(&el, arg) {
                    out.push(to_match(el));
                }
            }
            _ => {}
        }
    }
    out
}
