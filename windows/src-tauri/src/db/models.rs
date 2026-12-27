use serde::{Deserialize, Serialize};

fn default_true() -> bool {
    true
}

fn default_slate() -> String {
    "slate".to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct WatchlistEntry {
    pub media_id: String,
    pub profile_id: String,
    pub title: String,
    pub poster_url: Option<String>,
    pub backdrop_url: Option<String>,
    pub media_type: String,
    pub rating: Option<f64>,
    pub year: Option<i64>,
    pub status: String,
    pub added_timestamp: i64,
    #[serde(default = "default_true")]
    pub is_dirty: bool,
    #[serde(default)]
    pub is_deleted: bool,
    #[serde(default)]
    pub client_updated_at_ms: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct PlaybackHistoryEntry {
    pub id: String,
    pub media_id: String,
    pub title: String,
    pub episode_title: Option<String>,
    pub season_number: Option<i64>,
    pub episode_number: Option<i64>,
    pub poster_url: Option<String>,
    pub backdrop_url: Option<String>,
    pub current_position_ms: i64,
    pub duration_ms: i64,
    pub last_watched_timestamp: i64,
    pub is_completed: bool,
    pub provider: Option<String>,
    pub media_type: Option<String>,
    pub episode_data: Option<String>,
    pub is_dismissed_from_continue_watching: bool,
    pub profile_id: String,
    #[serde(default = "default_true")]
    pub is_dirty: bool,
    #[serde(default)]
    pub is_deleted: bool,
    #[serde(default)]
    pub client_updated_at_ms: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(rename_all = "camelCase")]
pub struct UserProfile {
    pub id: String,
    pub name: String,
    pub profile_type: String,
    pub avatar_id: String,
    pub pin_hash: Option<String>,
    pub created_at_ms: i64,
    pub is_active: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaylistEntry {
    pub id: String,
    pub profile_id: String,
    pub name: String,
    pub description: Option<String>,
    #[serde(default = "default_slate")]
    pub color_token: String,
    pub created_at_ms: i64,
    pub updated_at_ms: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaylistItemEntry {
    pub playlist_id: String,
    pub media_id: String,
    pub title: String,
    pub poster_url: Option<String>,
    pub media_type: String,
    pub year: Option<i64>,
    pub position_order: i64,
    pub added_at_ms: i64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PlaylistWithItems {
    pub id: String,
    pub profile_id: String,
    pub name: String,
    pub description: Option<String>,
    #[serde(default = "default_slate")]
    pub color_token: String,
    pub created_at_ms: i64,
    pub updated_at_ms: i64,
    pub items: Vec<PlaylistItemEntry>,
}
