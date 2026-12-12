pub struct LrcEntry {
    pub timestamp_ms: i64,
    pub text: String,
}

/// Parses raw LRC lyrics string into sorted parallel arrays: (timestamps_ms, lyric_lines)
/// Supports [offset:+/-ms], multi-timestamps per line, [mm:ss.xx], [mm:ss:xx], [mm:ss.x], and [mm:ss].
pub fn parse_lrc(lrc_text: &str) -> (Vec<i64>, Vec<String>) {
    let mut offset_ms: i64 = 0;

    for line in lrc_text.lines() {
        let trimmed = line.trim();
        if let Some(rest) = trimmed.strip_prefix("[offset:").or_else(|| trimmed.strip_prefix("[OFFSET:")) {
            if let Some(end) = rest.find(']') {
                if let Ok(parsed_offset) = rest[..end].trim().parse::<i64>() {
                    offset_ms = parsed_offset;
                    break;
                }
            }
        }
    }

    let mut entries: Vec<LrcEntry> = Vec::new();

    for line in lrc_text.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() {
            continue;
        }

        let mut time_tags: Vec<i64> = Vec::new();
        let mut text_start = 0;

        let bytes = trimmed.as_bytes();
        let mut i = 0;
        while i < bytes.len() {
            if bytes[i] == b'[' {
                if let Some(close_idx) = trimmed[i..].find(']') {
                    let tag_content = &trimmed[i + 1..i + close_idx];
                    if let Some(ms) = parse_timestamp(tag_content) {
                        time_tags.push((ms + offset_ms).max(0));
                        text_start = i + close_idx + 1;
                        i += close_idx + 1;
                        continue;
                    }
                }
            }
            i += 1;
        }

        if time_tags.is_empty() {
            continue;
        }

        let lyric_text = trimmed[text_start..].trim().replace(['\t', '\n', '\r'], " ");
        if lyric_text.is_empty() {
            continue;
        }
        for ts in time_tags {
            entries.push(LrcEntry {
                timestamp_ms: ts,
                text: lyric_text.clone(),
            });
        }
    }

    entries.sort_by_key(|e| e.timestamp_ms);

    let mut timestamps = Vec::with_capacity(entries.len());
    let mut lines = Vec::with_capacity(entries.len());

    for entry in entries {
        timestamps.push(entry.timestamp_ms);
        lines.push(entry.text);
    }

    (timestamps, lines)
}

fn parse_timestamp(tag: &str) -> Option<i64> {
    // Supports mm:ss.xxx, mm:ss.xx, mm:ss.x, mm:ss:xx, or mm:ss
    let (min_str, rest) = tag.split_once(':')?;
    let minutes: i64 = min_str.trim().parse().ok()?;

    let (sec_str, frac_str) = if let Some((s, f)) = rest.split_once('.') {
        (s, Some(f))
    } else if let Some((s, f)) = rest.split_once(':') {
        (s, Some(f))
    } else {
        (rest, None)
    };

    let seconds: i64 = sec_str.trim().parse().ok()?;
    let millis: i64 = match frac_str {
        Some(f) => {
            let f_trimmed = f.trim();
            match f_trimmed.len() {
                0 => 0,
                1 => f_trimmed.parse::<i64>().ok()? * 100,
                2 => f_trimmed.parse::<i64>().ok()? * 10,
                _ => {
                    if !f_trimmed.is_ascii() {
                        return None;
                    }
                    f_trimmed[..3].parse::<i64>().ok()?
                }
            }
        }
        None => 0,
    };

    Some(minutes * 60_000 + seconds * 1_000 + millis)
}

/// Binary search active line index with zero memory allocation.
pub fn find_active_line(timestamps: &[i64], current_position_ms: i64) -> i32 {
    if timestamps.is_empty() {
        return -1;
    }
    if current_position_ms < timestamps[0] {
        return 0;
    }

    match timestamps.binary_search(&current_position_ms) {
        Ok(exact) => exact as i32,
        Err(insert) => (insert.saturating_sub(1)) as i32,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_offset_colon_and_tenths() {
        let lrc = "[offset:+500]\n[00:01.3][00:05:05]مرحبا بالعالم\n[ar:Artist]\n";
        let (ts, lines) = parse_lrc(lrc);
        assert_eq!(ts, vec![1_800, 5_550]);
        assert_eq!(lines, vec!["مرحبا بالعالم", "مرحبا بالعالم"]);
    }
}
