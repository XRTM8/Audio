const BASE_SAMPLE_RATE: f32 = 44_100.0;
const BASE_COMB_DELAYS_L: [usize; 4] = [1116, 1188, 1277, 1356];
const BASE_COMB_DELAYS_R: [usize; 4] = [1138, 1211, 1297, 1378];
const BASE_ALLPASS_L1: usize = 556;
const BASE_ALLPASS_L2: usize = 441;
const BASE_ALLPASS_R1: usize = 567;
const BASE_ALLPASS_R2: usize = 452;

pub struct AudiophileReverb {
    pub strength: i32,
    pub preset: i32, // 0: Studio, 1: Room, 2: Hall, 3: Plate

    pub out_l: f32,
    pub out_r: f32,

    comb_buffers_l: [Vec<f32>; 4],
    comb_buffers_r: [Vec<f32>; 4],
    comb_indices_l: [usize; 4],
    comb_indices_r: [usize; 4],
    comb_filter_l: [f32; 4],
    comb_filter_r: [f32; 4],

    allpass_l1: Vec<f32>,
    allpass_l2: Vec<f32>,
    allpass_r1: Vec<f32>,
    allpass_r2: Vec<f32>,
    allpass_idx_l1: usize,
    allpass_idx_l2: usize,
    allpass_idx_r1: usize,
    allpass_idx_r2: usize,

    feedback: f32,
    damping: f32,
}

impl AudiophileReverb {
    pub fn new(sample_rate_hz: f32) -> Self {
        let scale = (sample_rate_hz.max(8_000.0) / BASE_SAMPLE_RATE).clamp(0.25, 8.0);
        let scale_len = |base: usize| -> usize { ((base as f32 * scale).round() as usize).max(16) };

        let mut r = Self {
            strength: 0,
            preset: 0,
            out_l: 0.0,
            out_r: 0.0,
            comb_buffers_l: BASE_COMB_DELAYS_L.map(|d| vec![0.0; scale_len(d)]),
            comb_buffers_r: BASE_COMB_DELAYS_R.map(|d| vec![0.0; scale_len(d)]),
            comb_indices_l: [0; 4],
            comb_indices_r: [0; 4],
            comb_filter_l: [0.0; 4],
            comb_filter_r: [0.0; 4],
            allpass_l1: vec![0.0; scale_len(BASE_ALLPASS_L1)],
            allpass_l2: vec![0.0; scale_len(BASE_ALLPASS_L2)],
            allpass_r1: vec![0.0; scale_len(BASE_ALLPASS_R1)],
            allpass_r2: vec![0.0; scale_len(BASE_ALLPASS_R2)],
            allpass_idx_l1: 0,
            allpass_idx_l2: 0,
            allpass_idx_r1: 0,
            allpass_idx_r2: 0,
            feedback: 0.52,
            damping: 0.42,
        };
        r.update_preset();
        r
    }

    pub fn update_preset(&mut self) {
        match self.preset {
            0 => {
                // Studio
                self.feedback = 0.52;
                self.damping = 0.42;
            }
            1 => {
                // Room
                self.feedback = 0.68;
                self.damping = 0.28;
            }
            2 => {
                // Hall
                self.feedback = 0.82;
                self.damping = 0.20;
            }
            3 => {
                // Plate
                self.feedback = 0.78;
                self.damping = 0.12;
            }
            _ => {
                self.feedback = 0.60;
                self.damping = 0.32;
            }
        }
    }

    pub fn reset(&mut self) {
        for b in &mut self.comb_buffers_l {
            b.fill(0.0);
        }
        for b in &mut self.comb_buffers_r {
            b.fill(0.0);
        }
        self.comb_indices_l.fill(0);
        self.comb_indices_r.fill(0);
        self.comb_filter_l.fill(0.0);
        self.comb_filter_r.fill(0.0);
        self.allpass_l1.fill(0.0);
        self.allpass_l2.fill(0.0);
        self.allpass_r1.fill(0.0);
        self.allpass_r2.fill(0.0);
        self.allpass_idx_l1 = 0;
        self.allpass_idx_l2 = 0;
        self.allpass_idx_r1 = 0;
        self.allpass_idx_r2 = 0;
        self.out_l = 0.0;
        self.out_r = 0.0;
    }

    #[inline(always)]
    pub fn process(&mut self, left: f32, right: f32) {
        if self.strength <= 0 {
            self.out_l = left;
            self.out_r = right;
            return;
        }

        let wet_mix = (self.strength as f32 / 100.0).clamp(0.0, 1.0);
        let mono_in = (left + right) * 0.5;

        let mut sum_l = 0.0_f32;
        for i in 0..4 {
            let buf = &mut self.comb_buffers_l[i];
            let max_len = buf.len();
            let idx = self.comb_indices_l[i];
            let out = buf[idx];
            self.comb_filter_l[i] =
                out * (1.0 - self.damping) + self.comb_filter_l[i] * self.damping;
            buf[idx] = mono_in + self.comb_filter_l[i] * self.feedback;
            self.comb_indices_l[i] = if idx + 1 >= max_len { 0 } else { idx + 1 };
            sum_l += out;
        }

        let mut sum_r = 0.0_f32;
        for i in 0..4 {
            let buf = &mut self.comb_buffers_r[i];
            let max_len = buf.len();
            let idx = self.comb_indices_r[i];
            let out = buf[idx];
            self.comb_filter_r[i] =
                out * (1.0 - self.damping) + self.comb_filter_r[i] * self.damping;
            buf[idx] = mono_in + self.comb_filter_r[i] * self.feedback;
            self.comb_indices_r[i] = if idx + 1 >= max_len { 0 } else { idx + 1 };
            sum_r += out;
        }

        sum_l *= 0.25;
        sum_r *= 0.25;

        let diff_l1 = Self::process_allpass(sum_l, &mut self.allpass_l1, &mut self.allpass_idx_l1);
        let diff_l2 =
            Self::process_allpass(diff_l1, &mut self.allpass_l2, &mut self.allpass_idx_l2);

        let diff_r1 = Self::process_allpass(sum_r, &mut self.allpass_r1, &mut self.allpass_idx_r1);
        let diff_r2 =
            Self::process_allpass(diff_r1, &mut self.allpass_r2, &mut self.allpass_idx_r2);

        let dry_amount = 1.0 - (wet_mix * 0.22);
        let wet_amount = wet_mix * 0.38;

        self.out_l = left * dry_amount + diff_l2 * wet_amount;
        self.out_r = right * dry_amount + diff_r2 * wet_amount;
    }

    #[inline(always)]
    fn process_allpass(input: f32, buffer: &mut [f32], index: &mut usize) -> f32 {
        let buf_out = buffer[*index];
        let output = -input + buf_out;
        buffer[*index] = input + buf_out * 0.5;
        *index = if *index + 1 >= buffer.len() { 0 } else { *index + 1 };
        output
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn reverb_scales_delay_lines_with_sample_rate() {
        let r44 = AudiophileReverb::new(44_100.0);
        let r96 = AudiophileReverb::new(96_000.0);
        assert!(r96.comb_buffers_l[0].len() > r44.comb_buffers_l[0].len() * 2);
        assert!(r96.allpass_l1.len() > r44.allpass_l1.len() * 2);
    }
}
