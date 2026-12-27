pub mod url_guard;

#[cfg(test)]
mod tests;

pub use url_guard::{
    is_allowed_loopback_proxy_url,
    is_trusted_eight_release_url,
    is_trusted_github_asset_cdn,
    validate_playback_url,
    validate_public_http_url,
};
