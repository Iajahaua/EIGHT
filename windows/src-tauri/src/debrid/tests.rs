use super::{build_magnet_from_hash, real_debrid::parse_rd_unrestrict};

#[test]
fn parses_real_debrid_unrestrict_and_builds_magnet() {
    let json = r#"{"download":"https://cdn.real-debrid.com/d/ABC/Movie.mkv","filename":"Movie.mkv"}"#;
    let resolved = parse_rd_unrestrict(json).unwrap();
    assert_eq!(resolved.url, "https://cdn.real-debrid.com/d/ABC/Movie.mkv");
    assert_eq!(resolved.filename, "Movie.mkv");
    assert_eq!(
        build_magnet_from_hash("deadbeef"),
        "magnet:?xt=urn:btih:deadbeef"
    );
}
