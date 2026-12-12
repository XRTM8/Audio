#[cfg(unix)]
use std::io::{Read, Seek, Write};
use std::path::Path;
use lofty::config::WriteOptions;
use lofty::file::{AudioFile, TaggedFileExt};
use lofty::probe::Probe;
use lofty::tag::{Accessor, ItemKey};

pub struct ScannedAudio {
    pub title: String,
    pub artist: String,
    pub album: String,
    pub duration_ms: i64,
    pub bitrate: u32,
    pub sample_rate: u32,
    pub format: String,
    pub has_artwork: bool,
    pub replay_gain_db: f32,
}

fn parse_replay_gain_db(raw: &str) -> f32 {
    let cleaned = raw
        .trim()
        .trim_end_matches("dB")
        .trim_end_matches("db")
        .trim_end_matches("DB")
        .trim();
    cleaned.parse::<f32>().unwrap_or(0.0).clamp(-24.0, 12.0)
}

pub fn scan_file(file_path: &str) -> Option<ScannedAudio> {
    let path = Path::new(file_path);
    if !path.exists() {
        return None;
    }

    let tagged_file = Probe::open(path).ok()?.read().ok()?;
    let properties = tagged_file.properties();

    let tag = tagged_file.primary_tag().or_else(|| tagged_file.first_tag());

    let file_stem = path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("Unknown Title")
        .to_string();

    let title = tag
        .and_then(|t| t.title().map(|s| s.to_string()))
        .unwrap_or(file_stem);

    let artist = tag
        .and_then(|t| t.artist().map(|s| s.to_string()))
        .unwrap_or_else(|| "Unknown Artist".to_string());

    let album = tag
        .and_then(|t| t.album().map(|s| s.to_string()))
        .unwrap_or_else(|| "Unknown Album".to_string());

    let has_artwork = tag.map(|t| !t.pictures().is_empty()).unwrap_or(false);
    let replay_gain_db = tag
        .and_then(|t| t.get_string(&ItemKey::ReplayGainTrackGain))
        .map(parse_replay_gain_db)
        .unwrap_or(0.0);

    let format_str = tagged_file.file_type();
    let format = format!("{:?}", format_str).to_uppercase();

    Some(ScannedAudio {
        title,
        artist,
        album,
        duration_ms: properties.duration().as_millis() as i64,
        bitrate: properties.audio_bitrate().unwrap_or(0),
        sample_rate: properties.sample_rate().unwrap_or(44100),
        format,
        has_artwork,
        replay_gain_db,
    })
}

pub fn extract_artwork(file_path: &str) -> Option<Vec<u8>> {
    let path = Path::new(file_path);
    let tagged_file = Probe::open(path).ok()?.read().ok()?;
    let tag = tagged_file.primary_tag().or_else(|| tagged_file.first_tag())?;
    let pic = tag.pictures().first()?;
    Some(pic.data().to_vec())
}

pub fn extract_lyrics(file_path: &str) -> Option<String> {
    let path = Path::new(file_path);
    let tagged_file = Probe::open(path).ok()?.read().ok()?;
    let tag = tagged_file.primary_tag().or_else(|| tagged_file.first_tag())?;
    tag.get_string(&ItemKey::Lyrics).map(|s| s.to_string())
}

pub fn write_tags(file_path: &str, title: &str, artist: &str, album: &str) -> bool {
    let path = Path::new(file_path);
    if let Ok(mut tagged_file) = Probe::open(path).and_then(|p| p.read()) {
        apply_tag_fields(&mut tagged_file, title, artist, album);
        tagged_file.save_to_path(path, WriteOptions::default()).is_ok()
    } else {
        false
    }
}

fn apply_tag_fields(
    tagged_file: &mut lofty::file::TaggedFile,
    title: &str,
    artist: &str,
    album: &str,
) {
    if tagged_file.primary_tag_mut().is_none() && tagged_file.first_tag_mut().is_none() {
        let tag_type = tagged_file.primary_tag_type();
        tagged_file.insert_tag(lofty::tag::Tag::new(tag_type));
    }
    let tag = if let Some(primary) = tagged_file.primary_tag_mut() {
        primary
    } else if let Some(first) = tagged_file.first_tag_mut() {
        first
    } else {
        return;
    };

    if title.is_empty() {
        tag.remove_title();
    } else {
        tag.set_title(title.to_string());
    }
    if artist.is_empty() {
        tag.remove_artist();
    } else {
        tag.set_artist(artist.to_string());
    }
    if album.is_empty() {
        tag.remove_album();
    } else {
        tag.set_album(album.to_string());
    }
}

#[cfg(unix)]
pub fn write_tags_to_fd(fd: i32, title: &str, artist: &str, album: &str) -> bool {
    use std::io::SeekFrom;
    use std::os::unix::io::FromRawFd;

    if fd < 0 {
        return false;
    }

    // Safety: caller (Java ParcelFileDescriptor) owns the fd; we MUST forget `file` so Rust doesn't double-close it.
    let mut file = unsafe { std::fs::File::from_raw_fd(fd) };
    let res = (|| -> bool {
        if file.seek(SeekFrom::Start(0)).is_err() {
            return false;
        }
        let mut bytes = Vec::new();
        if file.read_to_end(&mut bytes).is_err() {
            return false;
        }
        let backup = bytes.clone();
        let mut cursor = std::io::Cursor::new(bytes);
        let Ok(probe) = Probe::new(&mut cursor).guess_file_type() else {
            return false;
        };
        let Ok(mut tagged_file) = probe.read() else {
            return false;
        };
        apply_tag_fields(&mut tagged_file, title, artist, album);
        if tagged_file.save_to(&mut cursor, WriteOptions::default()).is_err() {
            return false;
        }
        let updated = cursor.into_inner();
        if updated.is_empty() {
            return false;
        }
        if file.seek(SeekFrom::Start(0)).is_err() {
            return false;
        }
        if file.set_len(0).is_err() {
            return false;
        }
        if file.write_all(&updated).is_err() || file.flush().is_err() {
            // Attempt best-effort rollback to original bytes if write failed
            let _ = file.seek(SeekFrom::Start(0));
            let _ = file.set_len(0);
            let _ = file.write_all(&backup);
            let _ = file.flush();
            return false;
        }
        true
    })();

    std::mem::forget(file);
    res
}

#[cfg(not(unix))]
pub fn write_tags_to_fd(_fd: i32, _title: &str, _artist: &str, _album: &str) -> bool {
    false
}
