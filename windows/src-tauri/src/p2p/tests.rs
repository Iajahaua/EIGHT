#[cfg(test)]
mod tests {
    use super::super::{parse_http_range, ByteRangeResult};

    #[test]
    fn parses_standard_partial_and_eof_out_of_bounds_ranges() {
        assert_eq!(
            parse_http_range(Some("bytes=0-1023"), 5000),
            ByteRangeResult::Satisfied { start: 0, end: 1023 }
        );
        // End beyond EOF clamps to total_len - 1
        assert_eq!(
            parse_http_range(Some("bytes=4500-9999"), 5000),
            ByteRangeResult::Satisfied {
                start: 4500,
                end: 4999
            }
        );
        // Suffix bytes (typical for MP4 moov atom or MKV Cues at end of file)
        assert_eq!(
            parse_http_range(Some("bytes=-500"), 5000),
            ByteRangeResult::Satisfied {
                start: 4500,
                end: 4999
            }
        );
        // Start >= total_len must return 416 Unsatisfiable instead of panicking or stalling
        assert_eq!(
            parse_http_range(Some("bytes=5000-5010"), 5000),
            ByteRangeResult::Unsatisfiable
        );
    }
}
