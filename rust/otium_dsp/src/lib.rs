mod biquad;
mod chorus;
mod clarity;
mod crossfeed;
mod engine;
mod limiter;
mod reverb;
pub mod scanner;
pub mod search;
pub mod waveform;
pub mod lyrics;

use engine::{OtiumDspEngine, PendingDspParams};
use jni::objects::{JByteArray, JByteBuffer, JClass, JFloatArray, JLongArray, JObjectArray, JString};
use jni::sys::{jboolean, jfloat, jint, jlong};
use jni::JNIEnv;
use std::cell::UnsafeCell;
use std::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use std::sync::Mutex;

/// Thread-safe handle isolating UI parameter writes from the real-time audio thread.
/// Audio processing never blocks on UI; metering reads lock-free atomics.
pub struct SafeDspHandle {
    engine: UnsafeCell<OtiumDspEngine>,
    audio_lock: Mutex<()>,
    pending: Mutex<PendingDspParams>,
    params_dirty: AtomicBool,
    reset_pending: AtomicBool,
    levels: [AtomicU32; 4],
}

unsafe impl Send for SafeDspHandle {}
unsafe impl Sync for SafeDspHandle {}

impl SafeDspHandle {
    fn new(sample_rate_hz: f32) -> Self {
        Self {
            engine: UnsafeCell::new(OtiumDspEngine::new(sample_rate_hz)),
            audio_lock: Mutex::new(()),
            pending: Mutex::new(PendingDspParams::default()),
            params_dirty: AtomicBool::new(false),
            reset_pending: AtomicBool::new(false),
            levels: [
                AtomicU32::new(0),
                AtomicU32::new(0),
                AtomicU32::new(0),
                AtomicU32::new(0),
            ],
        }
    }

    fn update_params<F: FnOnce(&mut PendingDspParams)>(&self, f: F) {
        if let Ok(mut guard) = self.pending.lock() {
            f(&mut guard);
            self.params_dirty.store(true, Ordering::Release);
        }
    }

    fn request_reset(&self) {
        self.reset_pending.store(true, Ordering::Release);
        for l in &self.levels {
            l.store(0, Ordering::Relaxed);
        }
    }

    fn process_buffer(&self, ptr: *mut u8, len: usize, is_float: bool, channels: usize) {
        let Ok(_audio_guard) = self.audio_lock.try_lock() else {
            return;
        };
        let engine = unsafe { &mut *self.engine.get() };

        if self.reset_pending.swap(false, Ordering::AcqRel) {
            engine.reset();
        }
        if self.params_dirty.load(Ordering::Acquire) {
            if let Ok(guard) = self.pending.try_lock() {
                let snapshot = *guard;
                self.params_dirty.store(false, Ordering::Release);
                drop(guard);
                engine.apply_params(&snapshot);
            }
        }

        unsafe {
            if is_float {
                let float_samples = len / 4;
                if float_samples > 0 && (ptr as usize) % std::mem::align_of::<f32>() == 0 {
                    let slice = std::slice::from_raw_parts_mut(ptr as *mut f32, float_samples);
                    engine.process_interleaved_float_channels(slice, channels);
                }
            } else {
                let pcm16_samples = len / 2;
                if pcm16_samples > 0 && (ptr as usize) % std::mem::align_of::<i16>() == 0 {
                    let slice = std::slice::from_raw_parts_mut(ptr as *mut i16, pcm16_samples);
                    engine.process_interleaved_pcm16_channels(slice, channels);
                }
            }
        }

        let lv = engine.get_levels();
        for i in 0..4 {
            self.levels[i].store(lv[i].to_bits(), Ordering::Relaxed);
        }
    }

    fn read_levels(&self) -> [f32; 4] {
        [
            f32::from_bits(self.levels[0].load(Ordering::Relaxed)),
            f32::from_bits(self.levels[1].load(Ordering::Relaxed)),
            f32::from_bits(self.levels[2].load(Ordering::Relaxed)),
            f32::from_bits(self.levels[3].load(Ordering::Relaxed)),
        ]
    }
}

macro_rules! catch_panic_or {
    ($default:expr, $body:expr) => {
        match std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| $body)) {
            Ok(val) => val,
            Err(_) => $default,
        }
    };
}

// ============================================================================
// 1. Real-time Audio DSP Engine (Equalizer, Reverb, Chorus, Clarity, Limiter)
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_createEngine(
    _env: JNIEnv,
    _class: JClass,
    sample_rate: jint,
) -> jlong {
    if sample_rate <= 0 {
        return 0;
    }
    catch_panic_or!(0, {
        let handle = Box::new(SafeDspHandle::new(sample_rate as f32));
        Box::into_raw(handle) as jlong
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_destroyEngine(
    _env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
) {
    if engine_ptr == 0 {
        return;
    }
    catch_panic_or!((), {
        unsafe {
            let _ = Box::from_raw(engine_ptr as *mut SafeDspHandle);
        }
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_resetEngine(
    _env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
) {
    if engine_ptr == 0 {
        return;
    }
    catch_panic_or!((), {
        let handle = unsafe { &*(engine_ptr as *const SafeDspHandle) };
        handle.request_reset();
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_setParameters(
    env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
    pre_amp_db: jfloat,
    band_gains_db: JFloatArray,
    virtualizer_strength: jint,
    reverb_strength: jint,
    reverb_preset: jint,
    chorus_strength: jint,
    clarity_strength: jint,
    is_enabled: jboolean,
) {
    if engine_ptr == 0 {
        return;
    }
    catch_panic_or!((), {
        let handle = unsafe { &*(engine_ptr as *const SafeDspHandle) };

        let mut gains = [0.0_f32; 10];
        if !band_gains_db.is_null() {
            if let Ok(len) = env.get_array_length(&band_gains_db) {
                if len >= 10 {
                    let _ = env.get_float_array_region(&band_gains_db, 0, &mut gains);
                }
            }
        }

        handle.update_params(|p| {
            p.pre_amp_db = pre_amp_db;
            p.band_gains_db = gains;
            p.virtualizer_strength = virtualizer_strength;
            p.reverb_strength = reverb_strength;
            p.reverb_preset = reverb_preset;
            p.chorus_strength = chorus_strength;
            p.clarity_strength = clarity_strength;
            p.is_enabled = is_enabled != 0;
        });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_setCrossfeed(
    _env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
    enabled: jboolean,
) {
    if engine_ptr == 0 {
        return;
    }
    catch_panic_or!((), {
        let handle = unsafe { &*(engine_ptr as *const SafeDspHandle) };
        handle.update_params(|p| {
            p.crossfeed_enabled = enabled != 0;
        });
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_processDirectBuffer(
    env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
    buffer_obj: JByteBuffer,
    byte_offset: jint,
    byte_length: jint,
    is_float: jboolean,
) {
    process_direct_buffer_impl(env, engine_ptr, buffer_obj, byte_offset, byte_length, is_float, 2);
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_processDirectBufferChannels(
    env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
    buffer_obj: JByteBuffer,
    byte_offset: jint,
    byte_length: jint,
    is_float: jboolean,
    channels: jint,
) {
    process_direct_buffer_impl(
        env,
        engine_ptr,
        buffer_obj,
        byte_offset,
        byte_length,
        is_float,
        channels.max(1) as usize,
    );
}

fn process_direct_buffer_impl(
    env: JNIEnv,
    engine_ptr: jlong,
    buffer_obj: JByteBuffer,
    byte_offset: jint,
    byte_length: jint,
    is_float: jboolean,
    channels: usize,
) {
    if engine_ptr == 0 || buffer_obj.is_null() || byte_length <= 0 || byte_offset < 0 {
        return;
    }
    catch_panic_or!((), {
        let Ok(capacity) = env.get_direct_buffer_capacity(&buffer_obj) else {
            return;
        };
        let offset = byte_offset as usize;
        let length = byte_length as usize;
        let Some(end) = offset.checked_add(length) else {
            return;
        };
        if end > capacity {
            return;
        }
        let Ok(buffer_address) = env.get_direct_buffer_address(&buffer_obj) else {
            return;
        };
        if buffer_address.is_null() {
            return;
        }

        let handle = unsafe { &*(engine_ptr as *const SafeDspHandle) };
        let ptr = unsafe { buffer_address.add(offset) };
        handle.process_buffer(ptr, length, is_float != 0, channels);
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_getEnginePeakLevels(
    env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
) -> jni::sys::jfloatArray {
    if engine_ptr == 0 {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let handle = unsafe { &*(engine_ptr as *const SafeDspHandle) };
        let levels = handle.read_levels();

        match env.new_float_array(4) {
            Ok(arr) => {
                let _ = env.set_float_array_region(&arr, 0, &levels);
                arr.into_raw()
            }
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_getEnginePeakLevelsInto(
    env: JNIEnv,
    _class: JClass,
    engine_ptr: jlong,
    out_array: JFloatArray,
) -> jboolean {
    if engine_ptr == 0 || out_array.is_null() {
        return 0;
    }
    catch_panic_or!(0, {
        let handle = unsafe { &*(engine_ptr as *const SafeDspHandle) };
        let levels = handle.read_levels();
        if env.set_float_array_region(&out_array, 0, &levels).is_ok() {
            1
        } else {
            0
        }
    })
}

// ============================================================================
// 2. High-Speed Audio Metadata & Tag Scanner
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_scanAudioFile(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jni::sys::jstring {
    if path.is_null() {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let path_str: String = match env.get_string(&path) {
            Ok(js) => js.into(),
            Err(_) => return std::ptr::null_mut(),
        };

        if let Some(meta) = scanner::scan_file(&path_str) {
            let json = format!(
                "{{\"title\":{},\"artist\":{},\"album\":{},\"durationMs\":{},\"bitrate\":{},\"sampleRate\":{},\"format\":{},\"hasArtwork\":{},\"replayGainDb\":{:.3}}}",
                escape_json(&meta.title),
                escape_json(&meta.artist),
                escape_json(&meta.album),
                meta.duration_ms,
                meta.bitrate,
                meta.sample_rate,
                escape_json(&meta.format),
                meta.has_artwork,
                meta.replay_gain_db
            );
            match env.new_string(json) {
                Ok(js) => js.into_raw(),
                Err(_) => std::ptr::null_mut(),
            }
        } else {
            std::ptr::null_mut()
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_extractArtwork(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jni::sys::jbyteArray {
    if path.is_null() {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let path_str: String = match env.get_string(&path) {
            Ok(js) => js.into(),
            Err(_) => return std::ptr::null_mut(),
        };

        if let Some(art_bytes) = scanner::extract_artwork(&path_str) {
            match env.new_byte_array(art_bytes.len() as i32) {
                Ok(byte_arr) => {
                    let slice: &[i8] = unsafe {
                        std::slice::from_raw_parts(art_bytes.as_ptr() as *const i8, art_bytes.len())
                    };
                    let _ = env.set_byte_array_region(&byte_arr, 0, slice);
                    byte_arr.into_raw()
                }
                Err(_) => std::ptr::null_mut(),
            }
        } else {
            std::ptr::null_mut()
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_extractLyrics(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jni::sys::jstring {
    if path.is_null() {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let path_str: String = match env.get_string(&path) {
            Ok(js) => js.into(),
            Err(_) => return std::ptr::null_mut(),
        };

        if let Some(lyrics_str) = scanner::extract_lyrics(&path_str) {
            match env.new_string(lyrics_str) {
                Ok(js) => js.into_raw(),
                Err(_) => std::ptr::null_mut(),
            }
        } else {
            std::ptr::null_mut()
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_writeAudioTags(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
    title: JString,
    artist: JString,
    album: JString,
) -> jboolean {
    if path.is_null() {
        return 0;
    }
    catch_panic_or!(0, {
        let path_str: String = match env.get_string(&path) { Ok(s) => s.into(), Err(_) => return 0 };
        let title_str: String = match env.get_string(&title) { Ok(s) => s.into(), Err(_) => String::new() };
        let artist_str: String = match env.get_string(&artist) { Ok(s) => s.into(), Err(_) => String::new() };
        let album_str: String = match env.get_string(&album) { Ok(s) => s.into(), Err(_) => String::new() };

        if scanner::write_tags(&path_str, &title_str, &artist_str, &album_str) { 1 } else { 0 }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_writeAudioTagsFd(
    mut env: JNIEnv,
    _class: JClass,
    fd: jint,
    title: JString,
    artist: JString,
    album: JString,
) -> jboolean {
    if fd < 0 {
        return 0;
    }
    catch_panic_or!(0, {
        let title_str: String = match env.get_string(&title) { Ok(s) => s.into(), Err(_) => String::new() };
        let artist_str: String = match env.get_string(&artist) { Ok(s) => s.into(), Err(_) => String::new() };
        let album_str: String = match env.get_string(&album) { Ok(s) => s.into(), Err(_) => String::new() };

        if scanner::write_tags_to_fd(fd, &title_str, &artist_str, &album_str) { 1 } else { 0 }
    })
}

fn escape_json(s: &str) -> String {
    let mut out = String::with_capacity(s.len() + 2);
    out.push('"');
    for c in s.chars() {
        match c {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => {
                use std::fmt::Write;
                let _ = write!(out, "\\u{:04x}", c as u32);
            }
            _ => out.push(c),
        }
    }
    out.push('"');
    out
}

// ============================================================================
// 3. Intelligent Arabic In-Memory Fuzzy Search Engine
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_searchIndexInit(
    mut env: JNIEnv,
    _class: JClass,
    ids: JLongArray,
    titles: JObjectArray,
    artists: JObjectArray,
    albums: JObjectArray,
) {
    if ids.is_null() || titles.is_null() || artists.is_null() || albums.is_null() {
        return;
    }
    catch_panic_or!((), {
        let count = match env.get_array_length(&ids) {
            Ok(c) => c as usize,
            Err(_) => return,
        };

        let mut id_buf = vec![0i64; count];
        if env.get_long_array_region(&ids, 0, &mut id_buf).is_err() {
            return;
        }

        let mut items = Vec::with_capacity(count);

        for (i, &id) in id_buf.iter().enumerate() {
            let (title, artist, album) = env
                .with_local_frame(16, |env| -> jni::errors::Result<(String, String, String)> {
                    let title = match env.get_object_array_element(&titles, i as i32) {
                        Ok(o) if !o.is_null() => {
                            let js = JString::from(o);
                            env.get_string(&js).map(|s| s.into()).unwrap_or_default()
                        }
                        _ => String::new(),
                    };

                    let artist = match env.get_object_array_element(&artists, i as i32) {
                        Ok(o) if !o.is_null() => {
                            let js = JString::from(o);
                            env.get_string(&js).map(|s| s.into()).unwrap_or_default()
                        }
                        _ => String::new(),
                    };

                    let album = match env.get_object_array_element(&albums, i as i32) {
                        Ok(o) if !o.is_null() => {
                            let js = JString::from(o);
                            env.get_string(&js).map(|s| s.into()).unwrap_or_default()
                        }
                        _ => String::new(),
                    };

                    Ok((title, artist, album))
                })
                .unwrap_or_default();

            items.push(search::SearchItem::new(id, &title, &artist, &album));
        }

        search::global_search_init(items);
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_searchIndexQuery(
    mut env: JNIEnv,
    _class: JClass,
    query: JString,
    limit: jint,
) -> jni::sys::jlongArray {
    let empty_array = |env: &mut JNIEnv| {
        env.new_long_array(0).map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
    };

    if query.is_null() {
        return empty_array(&mut env);
    }

    catch_panic_or!(empty_array(&mut env), {
        let q_str: String = match env.get_string(&query) {
            Ok(s) => s.into(),
            Err(_) => return empty_array(&mut env),
        };

        let results = search::global_search_query(&q_str, limit.max(1) as usize);

        match env.new_long_array(results.len() as i32) {
            Ok(arr) => {
                let _ = env.set_long_array_region(&arr, 0, &results);
                arr.into_raw()
            }
            Err(_) => empty_array(&mut env),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_searchIndexAddOrUpdate(
    mut env: JNIEnv,
    _class: JClass,
    id: jlong,
    title: JString,
    artist: JString,
    album: JString,
) {
    catch_panic_or!((), {
        let title_str: String = match env.get_string(&title) { Ok(s) => s.into(), Err(_) => String::new() };
        let artist_str: String = match env.get_string(&artist) { Ok(s) => s.into(), Err(_) => String::new() };
        let album_str: String = match env.get_string(&album) { Ok(s) => s.into(), Err(_) => String::new() };

        let item = search::SearchItem::new(id, &title_str, &artist_str, &album_str);
        search::global_search_add_or_update(item);
    });
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_searchIndexRemove(
    _env: JNIEnv,
    _class: JClass,
    id: jlong,
) {
    catch_panic_or!((), {
        search::global_search_remove(id);
    });
}

// ============================================================================
// 4. Waveform & FFT Spectrum Analyzer
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_computeSpectrum(
    env: JNIEnv,
    _class: JClass,
    samples: JFloatArray,
    band_count: jint,
) -> jni::sys::jfloatArray {
    if samples.is_null() || band_count <= 0 {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let len = match env.get_array_length(&samples) {
            Ok(l) => l as usize,
            Err(_) => return std::ptr::null_mut(),
        };

        let mut buf = vec![0.0f32; len];
        if env.get_float_array_region(&samples, 0, &mut buf).is_err() {
            return std::ptr::null_mut();
        }

        let bands = waveform::compute_spectrum(&buf, band_count.max(1) as usize);

        match env.new_float_array(bands.len() as i32) {
            Ok(arr) => {
                let _ = env.set_float_array_region(&arr, 0, &bands);
                arr.into_raw()
            }
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_computeSpectrumDirectBuffer(
    env: JNIEnv,
    _class: JClass,
    buffer_obj: JByteBuffer,
    byte_offset: jint,
    byte_length: jint,
    is_float: jboolean,
    band_count: jint,
) -> jni::sys::jfloatArray {
    compute_spectrum_direct_impl(env, buffer_obj, byte_offset, byte_length, is_float, band_count, 44_100, 2)
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_computeSpectrumDirectBufferEx(
    env: JNIEnv,
    _class: JClass,
    buffer_obj: JByteBuffer,
    byte_offset: jint,
    byte_length: jint,
    is_float: jboolean,
    band_count: jint,
    sample_rate: jint,
    channels: jint,
) -> jni::sys::jfloatArray {
    compute_spectrum_direct_impl(env, buffer_obj, byte_offset, byte_length, is_float, band_count, sample_rate, channels)
}

#[allow(clippy::too_many_arguments)]
fn compute_spectrum_direct_impl(
    env: JNIEnv,
    buffer_obj: JByteBuffer,
    byte_offset: jint,
    byte_length: jint,
    is_float: jboolean,
    band_count: jint,
    sample_rate: jint,
    channels: jint,
) -> jni::sys::jfloatArray {
    if buffer_obj.is_null() || byte_length <= 0 || byte_offset < 0 || band_count <= 0 {
        return std::ptr::null_mut();
    }

    catch_panic_or!(std::ptr::null_mut(), {
        let Ok(capacity) = env.get_direct_buffer_capacity(&buffer_obj) else {
            return std::ptr::null_mut();
        };
        let offset = byte_offset as usize;
        let length = byte_length as usize;
        let Some(end) = offset.checked_add(length) else {
            return std::ptr::null_mut();
        };
        if end > capacity {
            return std::ptr::null_mut();
        }
        let Ok(buffer_address) = env.get_direct_buffer_address(&buffer_obj) else {
            return std::ptr::null_mut();
        };
        if buffer_address.is_null() {
            return std::ptr::null_mut();
        }

        let bands = waveform::compute_spectrum_direct(
            buffer_address,
            offset,
            length,
            is_float != 0,
            band_count as usize,
            sample_rate.max(8_000) as f32,
            channels.max(1) as usize,
        );

        match env.new_float_array(bands.len() as i32) {
            Ok(arr) => {
                let _ = env.set_float_array_region(&arr, 0, &bands);
                arr.into_raw()
            }
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_computeWaveformPeaks(
    env: JNIEnv,
    _class: JClass,
    pcm_data: JByteArray,
    is_float: jboolean,
    points: jint,
) -> jni::sys::jfloatArray {
    if pcm_data.is_null() || points <= 0 {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let len = match env.get_array_length(&pcm_data) {
            Ok(l) => l as usize,
            Err(_) => return std::ptr::null_mut(),
        };

        let mut byte_buf = vec![0i8; len];
        if env.get_byte_array_region(&pcm_data, 0, &mut byte_buf).is_err() {
            return std::ptr::null_mut();
        }

        let u8_slice: &[u8] = unsafe {
            std::slice::from_raw_parts(byte_buf.as_ptr() as *const u8, len)
        };

        let peaks = waveform::compute_waveform_peaks(u8_slice, is_float != 0, points.max(10) as usize);

        match env.new_float_array(peaks.len() as i32) {
            Ok(arr) => {
                let _ = env.set_float_array_region(&arr, 0, &peaks);
                arr.into_raw()
            }
            Err(_) => std::ptr::null_mut(),
        }
    })
}

// ============================================================================
// 5. High-Speed LRC Parser & Synchronizer
// ============================================================================

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_parseLrc(
    mut env: JNIEnv,
    _class: JClass,
    lrc_text: JString,
) -> jni::sys::jstring {
    if lrc_text.is_null() {
        return std::ptr::null_mut();
    }
    catch_panic_or!(std::ptr::null_mut(), {
        let text_str: String = match env.get_string(&lrc_text) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };

        let (timestamps, lines) = lyrics::parse_lrc(&text_str);

        let mut out = String::with_capacity(text_str.len() + 100);
        for i in 0..timestamps.len() {
            out.push_str(&timestamps[i].to_string());
            out.push('\t');
            out.push_str(&lines[i]);
            out.push('\n');
        }

        match env.new_string(out) {
            Ok(s) => s.into_raw(),
            Err(_) => std::ptr::null_mut(),
        }
    })
}

#[no_mangle]
pub extern "system" fn Java_com_otium_audio_audio_dsp_NativeAudioDsp_findActiveLrcLine(
    env: JNIEnv,
    _class: JClass,
    timestamps: JLongArray,
    position_ms: jlong,
) -> jint {
    if timestamps.is_null() {
        return -1;
    }
    catch_panic_or!(-1, {
        let len = match env.get_array_length(&timestamps) {
            Ok(l) => l as usize,
            Err(_) => return -1,
        };

        let mut ts_buf = vec![0i64; len];
        if env.get_long_array_region(&timestamps, 0, &mut ts_buf).is_err() {
            return -1;
        }

        lyrics::find_active_line(&ts_buf, position_ms)
    })
}
