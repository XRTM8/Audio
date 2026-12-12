use crate::biquad::Biquad;
use crate::chorus::StereoChorus;
use crate::clarity::ClarityEnhancer;
use crate::crossfeed::Crossfeed;
use crate::limiter::PeakLimiter;
use crate::reverb::AudiophileReverb;

pub const BAND_FREQUENCIES_HZ: [f32; 10] = [
    31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
];

const MAX_CHANNELS: usize = 8;

#[derive(Clone, Copy)]
pub struct PendingDspParams {
    pub pre_amp_db: f32,
    pub band_gains_db: [f32; 10],
    pub virtualizer_strength: i32,
    pub reverb_strength: i32,
    pub reverb_preset: i32,
    pub chorus_strength: i32,
    pub clarity_strength: i32,
    pub is_enabled: bool,
    pub crossfeed_enabled: bool,
}

impl Default for PendingDspParams {
    fn default() -> Self {
        Self {
            pre_amp_db: 0.0,
            band_gains_db: [0.0; 10],
            virtualizer_strength: 0,
            reverb_strength: 0,
            reverb_preset: 0,
            chorus_strength: 0,
            clarity_strength: 0,
            is_enabled: true,
            crossfeed_enabled: false,
        }
    }
}

pub struct OtiumDspEngine {
    sample_rate_hz: f32,
    pre_amp_target: f32,
    pre_amp_current: f32,
    pre_amp_step: f32,
    pre_amp_ramp_remaining: usize,
    filters: [[Biquad; MAX_CHANNELS]; 10],
    clarity: ClarityEnhancer,
    chorus: StereoChorus,
    reverb: AudiophileReverb,
    limiter: PeakLimiter,
    crossfeed: Crossfeed,
    pub virtualizer_strength: i32,
    pub peak_l: f32,
    pub peak_r: f32,
    pub rms_l: f32,
    pub rms_r: f32,

    pub is_enabled: bool,
    pub is_bypass: bool,
    applied_pre_amp_db: f32,
    applied_gains: [f32; 10],
    fade_in_remaining: usize,
    dither_prng: u32,
}

#[inline(always)]
fn next_tpdf_dither(state: &mut u32) -> f32 {
    *state ^= *state << 13;
    *state ^= *state >> 17;
    *state ^= *state << 5;
    let r1 = (*state as f32) * (1.0 / 4294967296.0);

    *state ^= *state << 13;
    *state ^= *state >> 17;
    *state ^= *state << 5;
    let r2 = (*state as f32) * (1.0 / 4294967296.0);

    r1 - r2
}

impl OtiumDspEngine {
    pub fn new(sample_rate_hz: f32) -> Self {
        let safe_sr = sample_rate_hz.max(8_000.0);
        let mut filters = [[Biquad::new(); MAX_CHANNELS]; 10];
        for (i, &centre_hz) in BAND_FREQUENCIES_HZ.iter().enumerate() {
            for ch in 0..MAX_CHANNELS {
                filters[i][ch].configure_peaking(safe_sr, centre_hz, 0.0, 1.4);
            }
        }

        Self {
            sample_rate_hz: safe_sr,
            pre_amp_target: 1.0,
            pre_amp_current: 1.0,
            pre_amp_step: 0.0,
            pre_amp_ramp_remaining: 0,
            filters,
            clarity: ClarityEnhancer::new(safe_sr),
            chorus: StereoChorus::new(safe_sr),
            reverb: AudiophileReverb::new(safe_sr),
            limiter: PeakLimiter::new(safe_sr),
            crossfeed: Crossfeed::new(safe_sr),
            virtualizer_strength: 0,
            peak_l: 0.0,
            peak_r: 0.0,
            rms_l: 0.0,
            rms_r: 0.0,
            is_enabled: true,
            is_bypass: true,
            applied_pre_amp_db: 0.0,
            applied_gains: [0.0; 10],
            fade_in_remaining: 0,
            dither_prng: 0x12345678,
        }
    }

    pub fn apply_params(&mut self, params: &PendingDspParams) {
        self.set_parameters_full(
            params.pre_amp_db,
            &params.band_gains_db,
            params.virtualizer_strength,
            params.reverb_strength,
            params.reverb_preset,
            params.chorus_strength,
            params.clarity_strength,
            params.is_enabled,
            params.crossfeed_enabled,
        );
    }

    #[allow(clippy::too_many_arguments)]
    pub fn set_parameters_full(
        &mut self,
        pre_amp_db: f32,
        band_gains_db: &[f32],
        virtualizer_strength: i32,
        reverb_strength: i32,
        reverb_preset: i32,
        chorus_strength: i32,
        clarity_strength: i32,
        is_enabled: bool,
        crossfeed_enabled: bool,
    ) {
        self.is_enabled = is_enabled;
        self.virtualizer_strength = if is_enabled { virtualizer_strength } else { 0 };
        self.crossfeed.set_enabled(is_enabled && crossfeed_enabled);

        let effective_pre_amp = if is_enabled { pre_amp_db } else { 0.0 };
        if (effective_pre_amp - self.applied_pre_amp_db).abs() > 0.001 {
            self.applied_pre_amp_db = effective_pre_amp;
            self.pre_amp_target = 10.0_f32.powf(effective_pre_amp / 20.0);
            let ramp_samples = (0.004 * self.sample_rate_hz).round().max(16.0) as usize;
            self.pre_amp_step = (self.pre_amp_target - self.pre_amp_current) / ramp_samples as f32;
            self.pre_amp_ramp_remaining = ramp_samples;
        }

        let mut has_boost = effective_pre_amp > 0.05;
        let mut has_cut = effective_pre_amp < -0.05;

        for (i, &gain) in band_gains_db.iter().enumerate().take(10) {
            let actual_gain = if is_enabled { gain } else { 0.0 };
            if actual_gain > 0.05 {
                has_boost = true;
            }
            if actual_gain < -0.05 {
                has_cut = true;
            }

            if (actual_gain - self.applied_gains[i]).abs() > 0.001 {
                self.applied_gains[i] = actual_gain;
                let centre_hz = BAND_FREQUENCIES_HZ[i];
                for ch in 0..MAX_CHANNELS {
                    self.filters[i][ch].configure_peaking(
                        self.sample_rate_hz,
                        centre_hz,
                        actual_gain,
                        1.4,
                    );
                }
            }
        }

        self.reverb.strength = if is_enabled { reverb_strength } else { 0 };
        self.reverb.preset = reverb_preset;
        self.reverb.update_preset();

        self.chorus.strength = if is_enabled { chorus_strength } else { 0 };
        self.clarity.strength = if is_enabled { clarity_strength } else { 0 };

        let has_fx = self.reverb.strength > 0
            || self.chorus.strength > 0
            || self.clarity.strength > 0
            || self.virtualizer_strength > 0
            || self.crossfeed.is_enabled();

        self.limiter.enabled = is_enabled && (has_boost || has_fx);
        self.is_bypass = !is_enabled || (!has_boost && !has_cut && !has_fx);
    }

    pub fn reset(&mut self) {
        self.pre_amp_current = self.pre_amp_target;
        self.pre_amp_ramp_remaining = 0;
        for band in &mut self.filters {
            for ch in band {
                ch.reset();
            }
        }
        self.clarity.reset();
        self.chorus.reset();
        self.reverb.reset();
        self.limiter.reset();
        self.crossfeed.reset();
        self.peak_l = 0.0;
        self.peak_r = 0.0;
        self.rms_l = 0.0;
        self.rms_r = 0.0;
        self.fade_in_remaining = (0.005 * self.sample_rate_hz).max(64.0) as usize;
    }

    #[inline(always)]
    pub fn get_levels(&self) -> [f32; 4] {
        [self.peak_l, self.peak_r, self.rms_l, self.rms_r]
    }

    #[inline(always)]
    fn next_preamp_gain(&mut self) -> f32 {
        if self.pre_amp_ramp_remaining > 0 {
            self.pre_amp_current += self.pre_amp_step;
            self.pre_amp_ramp_remaining -= 1;
            if self.pre_amp_ramp_remaining == 0 {
                self.pre_amp_current = self.pre_amp_target;
            }
        }
        self.pre_amp_current
    }

    #[inline(always)]
    fn next_fade_in_gain(&mut self) -> f32 {
        if self.fade_in_remaining > 0 {
            let total = (0.005 * self.sample_rate_hz).max(64.0);
            let ramp = 1.0 - (self.fade_in_remaining as f32 / total);
            self.fade_in_remaining -= 1;
            ramp.clamp(0.0, 1.0)
        } else {
            1.0
        }
    }

    #[inline(always)]
    fn process_stereo_frame(&mut self, mut left: f32, mut right: f32) -> (f32, f32) {
        let pre_gain = self.next_preamp_gain();
        left *= pre_gain;
        right *= pre_gain;

        for band in 0..10 {
            left = self.filters[band][0].process(left);
            right = self.filters[band][1].process(right);
        }

        if self.virtualizer_strength > 0 {
            let width_factor = 1.0 + (self.virtualizer_strength as f32 / 1000.0) * 1.5;
            let mid = (left + right) * 0.5;
            let side = (left - right) * 0.5 * width_factor;
            left = mid + side;
            right = mid - side;
        }

        if self.clarity.strength > 0 {
            left = self.clarity.process(left, 0);
            right = self.clarity.process(right, 1);
        }

        if self.chorus.strength > 0 {
            self.chorus.process(left, right);
            left = self.chorus.out_l;
            right = self.chorus.out_r;
        }

        if self.reverb.strength > 0 {
            self.reverb.process(left, right);
            left = self.reverb.out_l;
            right = self.reverb.out_r;
        }

        let (cf_l, cf_r) = self.crossfeed.process(left, right);
        left = self.limiter.process(cf_l, 0);
        right = self.limiter.process(cf_r, 1);

        let fade = self.next_fade_in_gain();
        (left * fade, right * fade)
    }

    #[inline(always)]
    fn process_single_channel_sample(&mut self, mut sample: f32, ch: usize, pre_gain: f32, fade: f32) -> f32 {
        let safe_ch = ch.min(MAX_CHANNELS - 1);
        sample *= pre_gain;
        for band in 0..10 {
            sample = self.filters[band][safe_ch].process(sample);
        }
        if self.clarity.strength > 0 {
            sample = self.clarity.process(sample, safe_ch);
        }
        sample = self.limiter.process(sample, safe_ch.min(1));
        sample * fade
    }

    #[allow(dead_code)]
    pub fn process_interleaved_float(&mut self, samples: &mut [f32]) {
        self.process_interleaved_float_channels(samples, 2);
    }

    pub fn process_interleaved_float_channels(&mut self, samples: &mut [f32], channels: usize) {
        if self.is_bypass || channels == 0 {
            return;
        }

        let frames = samples.len() / channels;
        let mut max_l = 0.0f32;
        let mut max_r = 0.0f32;
        let mut sum_sq_l = 0.0f32;
        let mut sum_sq_r = 0.0f32;

        if channels == 2 {
            for f in 0..frames {
                let (l, r) = self.process_stereo_frame(samples[f * 2], samples[f * 2 + 1]);
                let abs_l = l.abs();
                let abs_r = r.abs();
                if abs_l > max_l { max_l = abs_l; }
                if abs_r > max_r { max_r = abs_r; }
                sum_sq_l += l * l;
                sum_sq_r += r * r;
                samples[f * 2] = l;
                samples[f * 2 + 1] = r;
            }
        } else {
            for f in 0..frames {
                let pre_gain = self.next_preamp_gain();
                let fade = self.next_fade_in_gain();
                for ch in 0..channels {
                    let idx = f * channels + ch;
                    let out = self.process_single_channel_sample(samples[idx], ch, pre_gain, fade);
                    samples[idx] = out;
                    if ch == 0 {
                        let a = out.abs();
                        if a > max_l { max_l = a; }
                        sum_sq_l += out * out;
                        if channels == 1 {
                            max_r = max_l;
                            sum_sq_r = sum_sq_l;
                        }
                    } else if ch == 1 {
                        let a = out.abs();
                        if a > max_r { max_r = a; }
                        sum_sq_r += out * out;
                    }
                }
            }
        }

        self.update_levels(frames, max_l, max_r, sum_sq_l, sum_sq_r);
    }

    #[allow(dead_code)]
    pub fn process_interleaved_pcm16(&mut self, samples: &mut [i16]) {
        self.process_interleaved_pcm16_channels(samples, 2);
    }

    pub fn process_interleaved_pcm16_channels(&mut self, samples: &mut [i16], channels: usize) {
        if self.is_bypass || channels == 0 {
            return;
        }

        let frames = samples.len() / channels;
        let mut max_l = 0.0f32;
        let mut max_r = 0.0f32;
        let mut sum_sq_l = 0.0f32;
        let mut sum_sq_r = 0.0f32;

        if channels == 2 {
            for f in 0..frames {
                let in_l = samples[f * 2] as f32 / 32768.0;
                let in_r = samples[f * 2 + 1] as f32 / 32768.0;
                let (l, r) = self.process_stereo_frame(in_l, in_r);

                let abs_l = l.abs();
                let abs_r = r.abs();
                if abs_l > max_l { max_l = abs_l; }
                if abs_r > max_r { max_r = abs_r; }
                sum_sq_l += l * l;
                sum_sq_r += r * r;

                let d_l = next_tpdf_dither(&mut self.dither_prng);
                let d_r = next_tpdf_dither(&mut self.dither_prng);
                samples[f * 2] = ((l.clamp(-1.0, 1.0) * 32767.0) + d_l).round().clamp(-32768.0, 32767.0) as i16;
                samples[f * 2 + 1] = ((r.clamp(-1.0, 1.0) * 32767.0) + d_r).round().clamp(-32768.0, 32767.0) as i16;
            }
        } else {
            for f in 0..frames {
                let pre_gain = self.next_preamp_gain();
                let fade = self.next_fade_in_gain();
                for ch in 0..channels {
                    let idx = f * channels + ch;
                    let in_s = samples[idx] as f32 / 32768.0;
                    let out = self.process_single_channel_sample(in_s, ch, pre_gain, fade);
                    let d = next_tpdf_dither(&mut self.dither_prng);
                    samples[idx] = ((out.clamp(-1.0, 1.0) * 32767.0) + d).round().clamp(-32768.0, 32767.0) as i16;

                    if ch == 0 {
                        let a = out.abs();
                        if a > max_l { max_l = a; }
                        sum_sq_l += out * out;
                        if channels == 1 {
                            max_r = max_l;
                            sum_sq_r = sum_sq_l;
                        }
                    } else if ch == 1 {
                        let a = out.abs();
                        if a > max_r { max_r = a; }
                        sum_sq_r += out * out;
                    }
                }
            }
        }

        self.update_levels(frames, max_l, max_r, sum_sq_l, sum_sq_r);
    }

    #[inline(always)]
    fn update_levels(&mut self, frames: usize, max_l: f32, max_r: f32, sum_sq_l: f32, sum_sq_r: f32) {
        if frames > 0 {
            self.peak_l = max_l.max(self.peak_l * 0.85);
            self.peak_r = max_r.max(self.peak_r * 0.85);
            let cur_rms_l = (sum_sq_l / frames as f32).sqrt();
            let cur_rms_r = (sum_sq_r / frames as f32).sqrt();
            self.rms_l = self.rms_l * 0.80 + cur_rms_l * 0.20;
            self.rms_r = self.rms_r * 0.80 + cur_rms_r * 0.20;
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn crossfeed_only_disables_bypass() {
        let mut engine = OtiumDspEngine::new(48_000.0);
        let mut params = PendingDspParams::default();
        params.crossfeed_enabled = true;
        engine.apply_params(&params);
        assert!(!engine.is_bypass, "Crossfeed alone must disable bypass");

        params.crossfeed_enabled = false;
        engine.apply_params(&params);
        assert!(engine.is_bypass, "Disabling all FX on flat EQ must re-enable bypass");
    }

    #[test]
    fn limiter_prevents_clipping_on_high_preamp() {
        let mut engine = OtiumDspEngine::new(48_000.0);
        let mut params = PendingDspParams::default();
        params.pre_amp_db = 12.0;
        engine.apply_params(&params);

        let mut buf = vec![0.8f32; 4096];
        engine.process_interleaved_float_channels(&mut buf, 2);
        for s in buf {
            assert!(s.abs() <= 1.0, "Sample exceeded 0 dBFS: {s}");
        }
    }

    #[test]
    fn mono_processing_does_not_panic_or_corrupt() {
        let mut engine = OtiumDspEngine::new(44_100.0);
        let mut params = PendingDspParams::default();
        params.band_gains_db[0] = 4.0;
        engine.apply_params(&params);

        let mut mono = vec![0.25f32; 513]; // odd count
        engine.process_interleaved_float_channels(&mut mono, 1);
        assert!(mono.iter().all(|s| s.is_finite() && s.abs() <= 1.0));
    }
}
