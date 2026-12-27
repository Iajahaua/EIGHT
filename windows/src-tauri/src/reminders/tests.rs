use super::{
    classify_reminder_bucket, list_reminders_conn, toggle_reminder_conn, ReminderToggleInput,
};
use crate::db::DbPool;

fn sample_input(profile_id: &str, media_id: &str, date: Option<&str>) -> ReminderToggleInput {
    ReminderToggleInput {
        profile_id: profile_id.into(),
        media_id: media_id.into(),
        tmdb_id: Some(100),
        media_type: "TV_SERIES".into(),
        title: format!("Show {media_id}"),
        poster_url: None,
        backdrop_url: None,
        release_date_iso: date.map(String::from),
        next_episode_label: Some("S1E2".into()),
    }
}

#[test]
fn reminders_isolate_profiles_toggle_idempotently_and_sort_buckets() {
    let db = DbPool::open_in_memory().unwrap();
    let conn = db.conn.lock().unwrap();
    let today = "2026-12-27";

    // Toggle on & off idempotently
    assert!(toggle_reminder_conn(&conn, &sample_input("p1", "a", Some("2026-12-27")), 1).unwrap());
    assert!(!toggle_reminder_conn(&conn, &sample_input("p1", "a", Some("2026-12-27")), 2).unwrap());
    assert!(toggle_reminder_conn(&conn, &sample_input("p1", "a", Some("2026-12-27")), 3).unwrap());

    // Remaining buckets + profile isolation + null date
    assert!(toggle_reminder_conn(&conn, &sample_input("p1", "week", Some("2026-12-30")), 4).unwrap());
    assert!(toggle_reminder_conn(&conn, &sample_input("p1", "soon", Some("2027-02-01")), 5).unwrap());
    assert!(toggle_reminder_conn(&conn, &sample_input("p1", "tba", None), 6).unwrap());
    assert!(toggle_reminder_conn(&conn, &sample_input("p1", "past", Some("2026-12-20")), 7).unwrap());
    assert!(toggle_reminder_conn(&conn, &sample_input("p2", "other", Some("2026-12-27")), 8).unwrap());

    let p1 = list_reminders_conn(&conn, "p1", today).unwrap();
    assert_eq!(p1.len(), 5);
    assert_eq!(
        p1.iter().map(|r| r.bucket.as_str()).collect::<Vec<_>>(),
        vec!["TODAY", "THIS_WEEK", "UPCOMING", "TBA", "RELEASED"]
    );

    let p2 = list_reminders_conn(&conn, "p2", today).unwrap();
    assert_eq!(p2.len(), 1);
    assert_eq!(p2[0].media_id, "other");

    assert_eq!(classify_reminder_bucket(None, today), "TBA");
    assert_eq!(classify_reminder_bucket(Some("bad-date"), today), "TBA");
    assert_eq!(classify_reminder_bucket(Some("2026-12-27"), today), "TODAY");
    assert_eq!(classify_reminder_bucket(Some("2027-01-03"), today), "THIS_WEEK");
    assert_eq!(classify_reminder_bucket(Some("2027-01-04"), today), "UPCOMING");
    assert_eq!(classify_reminder_bucket(Some("2026-12-26"), today), "RELEASED");
}
