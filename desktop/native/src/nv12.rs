//! A video's picture, as Windows' decoder gives it (NV12: how light each point is, and one colour for every four), drawn in
//! the size it is shown in and as the screen wants it: blue, green, red and a full fourth. Made smaller, every point of the
//! video counts for as much of it as it covers, so that a small cover does not flicker; the graphics card would only take the
//! nearest few.

/// Which numbers a video's colours are written with.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Matrix {
    Bt601,
    Bt709,
    Bt2020,
}

/// The planes of one picture. `left`, `top`, `width` and `height` are what of it is shown: a decoder adds lines below that
/// belong to nobody.
#[derive(Clone, Copy)]
pub struct Planes<'a> {
    pub light: &'a [u8],
    pub colour: &'a [u8],
    /// From one line to the next in both, in bytes.
    pub pitch: usize,
    pub left: usize,
    pub top: usize,
    pub width: usize,
    pub height: usize,
}

impl Planes<'_> {
    /// Whether the planes hold all that is said to be shown.
    fn whole(&self) -> bool {
        let holds = |plane: &[u8], lines: usize, bytes: usize| {
            lines > 0 && bytes <= self.pitch && (lines - 1) * self.pitch + bytes <= plane.len()
        };
        self.width > 0
            && self.height > 0
            && holds(self.light, self.top + self.height, self.left + self.width)
            && holds(
                self.colour,
                (self.top + self.height).div_ceil(2),
                (self.left + self.width).div_ceil(2) * 2,
            )
    }
}

/// How the picture is to be read.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Look {
    pub matrix: Matrix,
    /// Black is 0 and white 255; else 16 and 235.
    pub full: bool,
    /// A quarter turn to the right this many times.
    pub turns: u8,
}

/// Where a picture is drawn: `width` times `height` points of four bytes, `pitch` bytes from one line to the next.
pub struct Paper<'a> {
    pub to: &'a mut [u8],
    pub pitch: usize,
    pub width: usize,
    pub height: usize,
}

/// One, in the shares below.
const WHOLE: u32 = 1 << 12;

/// For each point of the result along one side: the first point of the video that is in it, and how much of each from there on.
#[derive(Default)]
struct Shares {
    from: usize,
    to: usize,
    first: Vec<u32>,
    /// Where the shares of a point begin in `each`; one more at the end.
    at: Vec<u32>,
    each: Vec<u32>,
}

impl Shares {
    fn of(from: usize, to: usize) -> Self {
        let step = from as f64 / to as f64;
        let mut s = Self {
            from,
            to,
            at: vec![0],
            ..Self::default()
        };
        let mut raw: Vec<f64> = Vec::new();
        for i in 0..to {
            raw.clear();
            let first = if step >= 1.0 {
                // (as much of each as the point covers)
                let (a, b) = (i as f64 * step, ((i + 1) as f64 * step).min(from as f64));
                let first = (a as usize).min(from - 1);
                let mut x = first;
                while x < from && (x as f64) < b - 1e-9 {
                    raw.push((b.min((x + 1) as f64) - a.max(x as f64)).max(0.0));
                    x += 1;
                }
                first
            } else {
                // (larger than the video, as its colours always are at full size: between the two nearest)
                let middle = ((i as f64 + 0.5) * step - 0.5).clamp(0.0, (from - 1) as f64);
                let first = (middle as usize).min(from.saturating_sub(2));
                let second = middle - first as f64;
                raw.push(1.0 - second);
                if from > 1 {
                    raw.push(second);
                }
                first
            };
            let sum: f64 = raw.iter().sum();
            let begin = s.each.len();
            s.each
                .extend(raw.iter().map(|w| (w / sum * f64::from(WHOLE)).round() as u32));
            // (together exactly one, or a white picture would not be white: the largest takes what rounding left)
            let made: u32 = s.each[begin..].iter().sum();
            if let Some(most) = s.each[begin..].iter_mut().max() {
                *most = (*most + WHOLE) - made;
            }
            s.first.push(first as u32);
            s.at.push(s.each.len() as u32);
        }
        s
    }

    fn point(&self, i: usize) -> (usize, &[u32]) {
        (
            self.first[i] as usize,
            &self.each[self.at[i] as usize..self.at[i + 1] as usize],
        )
    }

    fn fit(&mut self, from: usize, to: usize) {
        if self.from != from || self.to != to {
            *self = Self::of(from, to);
        }
    }
}

/// Draws one video's pictures; what it worked out for one stays for the next.
#[derive(Default)]
pub struct Drawer {
    light_x: Shares,
    light_y: Shares,
    colour_x: Shares,
    colour_y: Shares,
    sums: Vec<u32>,
    light: Vec<u8>,
    colour: Vec<u8>,
    aside: Vec<u8>,
}

impl Drawer {
    /// Draws all of `from` over all of `paper`; false: the numbers do not fit each other, and nothing was drawn.
    pub fn draw(&mut self, from: &Planes, look: Look, paper: &mut Paper) -> bool {
        let line = paper.width * 4;
        if !from.whole()
            || paper.width == 0
            || paper.height == 0
            || paper.pitch < line
            || (paper.height - 1) * paper.pitch + line > paper.to.len()
        {
            return false;
        }
        if look.turns.is_multiple_of(4) {
            self.upright(from, look, paper);
            return true;
        }
        let (width, height) = if look.turns.is_multiple_of(2) {
            (paper.width, paper.height)
        } else {
            (paper.height, paper.width)
        };
        let mut aside = std::mem::take(&mut self.aside);
        aside.resize(width * height * 4, 0);
        let mut unturned = Paper {
            to: &mut aside,
            pitch: width * 4,
            width,
            height,
        };
        self.upright(from, look, &mut unturned);
        for y in 0..paper.height {
            let row = &mut paper.to[y * paper.pitch..][..line];
            for (x, point) in row.as_chunks_mut::<4>().0.iter_mut().enumerate() {
                let (fx, fy) = match look.turns % 4 {
                    1 => (y, height - 1 - x),
                    2 => (width - 1 - x, height - 1 - y),
                    _ => (width - 1 - y, x),
                };
                point.copy_from_slice(&aside[(fy * width + fx) * 4..][..4]);
            }
        }
        self.aside = aside;
        true
    }

    fn upright(&mut self, from: &Planes, look: Look, paper: &mut Paper) {
        // (the colours of the shown part: an odd edge belongs half to a colour outside of it, which nobody sees)
        let (cl, ct) = (from.left / 2, from.top / 2);
        let (cw, ch) = (
            (from.left + from.width).div_ceil(2) - cl,
            (from.top + from.height).div_ceil(2) - ct,
        );
        self.light_x.fit(from.width, paper.width);
        self.light_y.fit(from.height, paper.height);
        self.colour_x.fit(cw, paper.width);
        self.colour_y.fit(ch, paper.height);
        self.light.resize(paper.width, 0);
        self.colour.resize(paper.width * 2, 0);
        let ink = Ink::of(look);
        for y in 0..paper.height {
            let lines = |plane: &'_ [u8], skip: usize| skip * from.pitch..plane.len();
            add_lines(
                &from.light[lines(from.light, from.top)],
                from.pitch,
                from.left..from.left + from.width,
                self.light_y.point(y),
                &mut self.sums,
            );
            for (x, out) in self.light.iter_mut().enumerate() {
                let (first, shares) = self.light_x.point(x);
                *out = rounded(self.sums[first..].iter().zip(shares).map(|(v, w)| v * w).sum());
            }
            add_lines(
                &from.colour[lines(from.colour, ct)],
                from.pitch,
                cl * 2..(cl + cw) * 2,
                self.colour_y.point(y),
                &mut self.sums,
            );
            for (x, out) in self.colour.as_chunks_mut::<2>().0.iter_mut().enumerate() {
                let (first, shares) = self.colour_x.point(x);
                let (mut blue, mut red) = (0, 0);
                for (pair, w) in self.sums[first * 2..].as_chunks::<2>().0.iter().zip(shares) {
                    blue += pair[0] * w;
                    red += pair[1] * w;
                }
                *out = [rounded(blue), rounded(red)];
            }
            let row = &mut paper.to[y * paper.pitch..][..paper.width * 4];
            for ((point, light), colour) in row
                .as_chunks_mut::<4>()
                .0
                .iter_mut()
                .zip(&self.light)
                .zip(self.colour.as_chunks::<2>().0)
            {
                *point = ink.mix(*light, colour[0], colour[1]);
            }
        }
    }
}

/// The lines a point covers, each as much as it is covered, added up (not yet divided).
fn add_lines(plane: &[u8], pitch: usize, part: std::ops::Range<usize>, lines: (usize, &[u32]), sums: &mut Vec<u32>) {
    let (first, shares) = lines;
    sums.clear();
    sums.resize(part.len(), 0);
    for (i, w) in shares.iter().enumerate() {
        if *w == 0 {
            continue;
        }
        let line = &plane[(first + i) * pitch..][part.clone()];
        for (sum, v) in sums.iter_mut().zip(line) {
            *sum += u32::from(*v) * w;
        }
    }
}

/// (255 times one times one, and half of it for rounding, just fit: 4,286,578,688 of 4,294,967,295)
fn rounded(sum: u32) -> u8 {
    ((sum + WHOLE * WHOLE / 2) / (WHOLE * WHOLE)) as u8
}

/// From light and two colours to blue, green and red, in shares of 1 / 65536.
struct Ink {
    black: i32,
    light: i32,
    red: i32,
    green_red: i32,
    green_blue: i32,
    blue: i32,
}

impl Ink {
    fn of(look: Look) -> Self {
        let (kr, kb) = match look.matrix {
            Matrix::Bt601 => (0.299, 0.114),
            Matrix::Bt709 => (0.2126, 0.0722),
            Matrix::Bt2020 => (0.2627, 0.0593),
        };
        let kg = 1.0 - kr - kb;
        let (light, colour) = if look.full {
            (1.0, 1.0)
        } else {
            (255.0 / 219.0, 255.0 / 224.0)
        };
        let part = |v: f64| (v * 65536.0).round() as i32;
        Self {
            black: if look.full { 0 } else { 16 },
            light: part(light),
            red: part(2.0 * (1.0 - kr) * colour),
            green_red: part(-2.0 * (1.0 - kr) * kr / kg * colour),
            green_blue: part(-2.0 * (1.0 - kb) * kb / kg * colour),
            blue: part(2.0 * (1.0 - kb) * colour),
        }
    }

    fn mix(&self, light: u8, blue: u8, red: u8) -> [u8; 4] {
        let light = (i32::from(light) - self.black) * self.light + 32768;
        let (blue, red) = (i32::from(blue) - 128, i32::from(red) - 128);
        let whole = |v: i32| (v >> 16).clamp(0, 255) as u8;
        [
            whole(light + blue * self.blue),
            whole(light + red * self.green_red + blue * self.green_blue),
            whole(light + red * self.red),
            255,
        ]
    }
}

/// The other way: `width` times `height` points of blue, green, red and a fourth nobody reads, `pitch` bytes a line, as the
/// planes a video is written from, one after the other in `to` (light, then the colours, no room between lines), in HD's
/// numbers (BT.709, black 16, white 235). Both sides even. False: the numbers do not fit each other, and nothing was written.
pub fn planes(from: &[u8], pitch: usize, width: usize, height: usize, to: &mut [u8]) -> bool {
    let line = width * 4;
    if width == 0
        || height == 0
        || !width.is_multiple_of(2)
        || !height.is_multiple_of(2)
        || pitch < line
        || (height - 1) * pitch + line > from.len()
        || to.len() != width * height / 2 * 3
    {
        return false;
    }
    let (light, colour) = to.split_at_mut(width * height);
    let row = |y: usize| from[y * pitch..][..line].as_chunks::<4>().0;
    for (y, out) in light.chunks_exact_mut(width).enumerate() {
        for (o, p) in out.iter_mut().zip(row(y)) {
            let (b, g, r) = (u32::from(p[0]), u32::from(p[1]), u32::from(p[2]));
            // (the three make 219 / 255 together, in shares of 1 / 65536)
            *o = ((11966 * r + 40254 * g + 4064 * b + (16 << 16) + 32768) >> 16) as u8;
        }
    }
    for (y, out) in colour.chunks_exact_mut(width).enumerate() {
        let (above, below) = (row(y * 2).as_chunks::<2>().0, row(y * 2 + 1).as_chunks::<2>().0);
        for ((o, a), c) in out.as_chunks_mut::<2>().0.iter_mut().zip(above).zip(below) {
            let sum = |i: usize| i32::from(a[0][i]) + i32::from(a[1][i]) + i32::from(c[0][i]) + i32::from(c[1][i]);
            let (b, g, r) = (sum(0), sum(1), sum(2));
            // (each row comes to nothing for a grey; of four points at once, so in shares of 1 / 262144)
            let whole = |v: i32| ((v + (128 << 18) + (1 << 17)) >> 18) as u8;
            *o = [
                whole(-6596 * r - 22189 * g + 28785 * b),
                whole(28785 * r - 26145 * g - 2640 * b),
            ];
        }
    }
    true
}

#[cfg(test)]
mod tests {
    use super::*;

    const LOOK: Look = Look {
        matrix: Matrix::Bt709,
        full: false,
        turns: 0,
    };

    /// A picture whose point at x, y is `of(x, y)`: light, blue, red; with `pad` bytes behind each line and `below` lines of
    /// rubbish.
    struct Made {
        light: Vec<u8>,
        colour: Vec<u8>,
        pitch: usize,
        width: usize,
        height: usize,
    }

    fn made(width: usize, height: usize, pad: usize, below: usize, of: impl Fn(usize, usize) -> [u8; 3]) -> Made {
        let pitch = width.next_multiple_of(2) + pad;
        let mut light = vec![99; pitch * (height + below)];
        let mut colour = vec![9; pitch * (height + below).div_ceil(2)];
        for y in 0..height {
            for x in 0..width {
                let [l, b, r] = of(x, y);
                light[y * pitch + x] = l;
                colour[y / 2 * pitch + x / 2 * 2] = b;
                colour[y / 2 * pitch + x / 2 * 2 + 1] = r;
            }
        }
        Made {
            light,
            colour,
            pitch,
            width,
            height,
        }
    }

    impl Made {
        fn planes(&self) -> Planes<'_> {
            Planes {
                light: &self.light,
                colour: &self.colour,
                pitch: self.pitch,
                left: 0,
                top: 0,
                width: self.width,
                height: self.height,
            }
        }
    }

    fn drawn(from: &Planes, look: Look, width: usize, height: usize) -> Vec<[u8; 4]> {
        let pitch = width * 4 + 12;
        let mut to = vec![7; pitch * height];
        let mut paper = Paper {
            to: &mut to,
            pitch,
            width,
            height,
        };
        assert!(Drawer::default().draw(from, look, &mut paper));
        // (what is not the picture's stays as it was)
        for y in 0..height {
            assert!(to[y * pitch + width * 4..(y + 1) * pitch].iter().all(|b| *b == 7));
        }
        (0..height)
            .flat_map(|y| to[y * pitch..][..width * 4].as_chunks::<4>().0.to_vec())
            .collect()
    }

    #[test]
    fn white_black_and_the_colours_of_a_test_card() {
        for (light, blue, red, want) in [
            (235, 128, 128, [255, 255, 255, 255]),
            (16, 128, 128, [0, 0, 0, 255]),
            // (red, green and blue at full strength as BT.709 writes them)
            (63, 102, 240, [0, 0, 255, 255]),
            (173, 42, 26, [0, 255, 0, 255]),
            (32, 240, 118, [255, 0, 0, 255]),
        ] {
            let p = made(64, 64, 0, 0, |_, _| [light, blue, red]);
            for size in [1, 17, 48, 64] {
                for point in drawn(&p.planes(), LOOK, size, size) {
                    for (is, wanted) in point.iter().zip(want) {
                        assert!(is.abs_diff(wanted) <= 2, "{point:?} for {want:?} at {size}");
                    }
                }
            }
        }
    }

    #[test]
    fn the_other_ways_of_writing_colours_are_read_as_what_they_are() {
        let red = |look: Look, light: u8, b: u8, r: u8| {
            drawn(&made(8, 8, 0, 0, |_, _| [light, b, r]).planes(), look, 4, 4)[5]
        };
        let near = |p: [u8; 4]| p[0] <= 3 && p[1] <= 3 && p[2] >= 252;
        let sd = Look {
            matrix: Matrix::Bt601,
            ..LOOK
        };
        assert!(near(red(sd, 81, 90, 240)));
        // (read as if it were an HD video, a red has green in it: so the difference is seen)
        assert!(!near(red(LOOK, 81, 90, 240)));
        assert!(near(red(Look { full: true, ..sd }, 76, 85, 255)));
        let wide = Look {
            matrix: Matrix::Bt2020,
            ..LOOK
        };
        assert!(near(red(wide, 74, 97, 240)));
    }

    #[test]
    fn at_its_own_size_the_light_is_the_video_s_point_for_point() {
        let p = made(30, 20, 34, 4, |x, y| [16 + (x * 7 + y * 3) as u8 % 200, 128, 128]);
        let out = drawn(&p.planes(), LOOK, 30, 20);
        for y in 0..20 {
            for x in 0..30 {
                let light = 16 + (x * 7 + y * 3) as u8 % 200;
                let want = (f64::from(light - 16) * 255.0 / 219.0).round() as u8;
                assert!(out[y * 30 + x][1].abs_diff(want) <= 1, "{x},{y}");
            }
        }
    }

    #[test]
    fn made_smaller_every_point_counts() {
        // (one bright line in eight: a card that takes the nearest points shows it or loses it as it moves)
        for shift in 0..8 {
            let p = made(64, 64, 0, 0, |x, _| {
                if x % 8 == shift {
                    [235, 128, 128]
                } else {
                    [16, 128, 128]
                }
            });
            for point in drawn(&p.planes(), LOOK, 8, 8) {
                assert!(point[1].abs_diff(32) <= 1, "{point:?}");
            }
        }
        // (a size that does not divide)
        let p = made(1080, 100, 0, 8, |x, _| [if x < 540 { 235 } else { 16 }, 128, 128]);
        let out = drawn(&p.planes(), LOOK, 317, 41);
        assert_eq!(out[0][1], 255);
        assert_eq!(out[157][1], 255);
        assert!(out[158][1].abs_diff(128) <= 2, "{:?}", out[158]);
        assert_eq!(out[159][1], 0);
        assert_eq!(out[317 * 41 - 1][1], 0);
    }

    #[test]
    fn only_what_is_shown_of_the_picture_is_drawn() {
        let p = made(64, 48, 6, 0, |x, y| {
            if (8..40).contains(&x) && (4..28).contains(&y) {
                [235, 128, 128]
            } else {
                [16, 240, 118]
            }
        });
        let shown = Planes {
            left: 8,
            top: 4,
            width: 32,
            height: 24,
            ..p.planes()
        };
        for (w, h) in [(32, 24), (13, 9), (1, 1)] {
            assert!(
                drawn(&shown, LOOK, w, h).iter().all(|p| *p == [255, 255, 255, 255]),
                "{w}x{h}"
            );
        }
    }

    #[test]
    fn a_video_taken_on_its_side_stands_upright() {
        // (upper left white, upper right red, lower left green, lower right blue)
        let p = made(40, 20, 0, 0, |x, y| match (x < 20, y < 10) {
            (true, true) => [235, 128, 128],
            (false, true) => [63, 102, 240],
            (true, false) => [173, 42, 26],
            _ => [32, 240, 118],
        });
        let corners = |turns: u8, w: usize, h: usize| {
            let out = drawn(&p.planes(), Look { turns, ..LOOK }, w, h);
            [out[0], out[w - 1], out[(h - 1) * w], out[h * w - 1]].map(|p| match p {
                [250..=255, 250..=255, 250..=255, _] => 'w',
                [_, _, 250..=255, _] => 'r',
                [_, 250..=255, _, _] => 'g',
                _ => 'b',
            })
        };
        assert_eq!(corners(0, 40, 20), ['w', 'r', 'g', 'b']);
        assert_eq!(corners(1, 20, 40), ['g', 'w', 'b', 'r']);
        assert_eq!(corners(2, 40, 20), ['b', 'g', 'r', 'w']);
        assert_eq!(corners(3, 10, 20), ['r', 'b', 'w', 'g']);
    }

    #[test]
    fn numbers_that_do_not_fit_draw_nothing() {
        let p = made(32, 32, 0, 0, |_, _| [235, 128, 128]);
        let good = p.planes();
        let mut d = Drawer::default();
        let mut draw = |from: &Planes, pitch: usize, w: usize, h: usize, len: usize| {
            let mut to = vec![7; len];
            let mut paper = Paper {
                to: &mut to,
                pitch,
                width: w,
                height: h,
            };
            let ok = d.draw(from, LOOK, &mut paper);
            assert!(ok || to.iter().all(|b| *b == 7));
            ok
        };
        assert!(draw(&good, 64, 16, 16, 1024));
        assert!(!draw(&good, 64, 16, 16, 1023));
        assert!(!draw(&good, 63, 16, 16, 1024));
        assert!(!draw(&good, 64, 0, 16, 1024));
        assert!(!draw(&Planes { height: 33, ..good }, 64, 16, 16, 1024));
        assert!(!draw(&Planes { left: 1, ..good }, 64, 16, 16, 1024));
        assert!(!draw(
            &Planes {
                colour: &p.colour[1..],
                ..good
            },
            64,
            16,
            16,
            1024
        ));
    }

    #[test]
    fn odd_sizes_and_the_smallest_ones() {
        for (w, h) in [(1, 1), (3, 5), (17, 9), (2, 2)] {
            let p = made(w, h, 0, 0, |_, _| [235, 128, 128]);
            for (tw, th) in [(1, 1), (5, 3), (40, 40)] {
                assert!(drawn(&p.planes(), LOOK, tw, th).iter().all(|p| p[1] == 255));
            }
        }
    }

    /// What is written for a video and read again is the same picture, but for a colour shared by four points.
    #[test]
    fn a_picture_goes_there_and_back() {
        let (w, h, pitch) = (64, 48, 64 * 4 + 12);
        let mut was = vec![9_u8; pitch * h];
        let inks: [[u8; 3]; 8] = [
            [0, 0, 0],
            [255, 255, 255],
            [0, 0, 255],
            [0, 255, 0],
            [255, 0, 0],
            [128, 128, 128],
            [30, 90, 200],
            [255, 255, 0],
        ];
        for y in 0..h {
            for x in 0..w {
                was[y * pitch + x * 4..][..3].copy_from_slice(&inks[(x / 8 + y / 16) % 8]);
            }
        }
        let mut two = vec![0; w * h / 2 * 3];
        assert!(planes(&was, pitch, w, h, &mut two));
        assert_eq!((two[0], two[8]), (16, 235));
        assert_eq!(&two[w * h..][..2], &[128, 128]);
        let (light, colour) = two.split_at(w * h);
        let from = Planes {
            light,
            colour,
            pitch: w,
            left: 0,
            top: 0,
            width: w,
            height: h,
        };
        let mut now = vec![0; w * h * 4];
        let mut paper = Paper {
            to: &mut now,
            pitch: w * 4,
            width: w,
            height: h,
        };
        assert!(Drawer::default().draw(&from, LOOK, &mut paper));
        for (x, y) in (0..w)
            .step_by(8)
            .flat_map(|x| (0..h).step_by(16).map(move |y| (x + 4, y + 8)))
        {
            for i in 0..3 {
                let (a, b) = (was[y * pitch + x * 4 + i], now[(y * w + x) * 4 + i]);
                assert!(a.abs_diff(b) <= 2, "{x},{y}: {a} came back as {b}");
            }
        }
        assert!(!planes(&was, pitch, w - 1, h, &mut two) && !planes(&was, w, w, h, &mut two));
        assert!(!planes(&was[..100], pitch, w, h, &mut two) && !planes(&was, pitch, w, h, &mut two[1..]));
    }
}
