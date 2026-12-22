/// MD5 of `s` (UTF-8) in small hex digits: how Last.fm wants its requests signed, and what a server's Digest sign-in is made of.
/// For nothing else: it protects nothing by itself.
pub fn md5(s: &str) -> String {
    const TURN: [[u32; 4]; 4] = [[7, 12, 17, 22], [5, 9, 14, 20], [4, 11, 16, 23], [6, 10, 15, 21]];
    let mut data = s.as_bytes().to_vec();
    let bits = data.len() as u64 * 8;
    data.push(0x80);
    // (its length in bits ends the last block of 64)
    data.resize((data.len() + 8).next_multiple_of(64), 0);
    let end = data.len() - 8;
    data[end..].copy_from_slice(&bits.to_le_bytes());

    let mut h: [u32; 4] = [0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476];
    for block in data.as_chunks::<64>().0 {
        let mut w = [0u32; 16];
        for (w, b) in w.iter_mut().zip(block.as_chunks::<4>().0) {
            *w = u32::from_le_bytes(*b);
        }
        let [mut a, mut b, mut c, mut d] = h;
        for i in 0..64 {
            let (f, at) = match i / 16 {
                0 => (b & c | !b & d, i),
                1 => (b & d | c & !d, 5 * i + 1),
                2 => (b ^ c ^ d, 3 * i + 5),
                _ => (c ^ (b | !d), 7 * i),
            };
            // (its constants are defined as this sine)
            let k = (((i + 1) as f64).sin().abs() * 4_294_967_296.0) as u32;
            let t = a.wrapping_add(f).wrapping_add(k).wrapping_add(w[at % 16]);
            (a, d, c, b) = (d, c, b, b.wrapping_add(t.rotate_left(TURN[i / 16][i % 4])));
        }
        for (h, x) in h.iter_mut().zip([a, b, c, d]) {
            *h = h.wrapping_add(x);
        }
    }
    h.iter()
        .flat_map(|x| x.to_le_bytes())
        .map(|b| format!("{b:02x}"))
        .collect()
}

#[cfg(test)]
mod tests {
    use super::md5;

    #[test]
    fn as_everyone_signs() {
        assert_eq!(md5(""), "d41d8cd98f00b204e9800998ecf8427e");
        assert_eq!(md5("abc"), "900150983cd24fb0d6963f7d28e17f72");
        assert_eq!(md5("message digest"), "f96b697d7cb7938d525a2f31aaf161d0");
        assert_eq!(
            md5("12345678901234567890123456789012345678901234567890123456789012345678901234567890"),
            "57edf4a22be3c955ac49da2e2107b67a"
        );
        // (each length around a block's end)
        for (n, name) in [
            (55, "ef1772b6dff9a122358552954ad0df65"),
            (56, "3b0c8ac703f828b04c6c197006d17218"),
            (63, "b06521f39153d618550606be297466d5"),
            (64, "014842d480b571495a4a0363793f7367"),
            (65, "c743a45e0d2e6a95cb859adae0248435"),
            (119, "8a7bd0732ed6a28ce75f6dabc90e1613"),
            (120, "5f61c0ccad4cac44c75ff505e1f1e537"),
        ] {
            assert_eq!(md5(&"a".repeat(n)), name, "{n}");
        }
    }
}
