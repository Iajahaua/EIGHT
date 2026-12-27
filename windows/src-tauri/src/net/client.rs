use std::sync::Arc;
use std::time::Duration;
use super::doh::DohDnsResolver;

pub const DEFAULT_USER_AGENT: &str =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";

#[derive(Clone)]
pub struct AppHttpClient {
    pub client: reqwest::Client,
    pub no_redirect_client: reqwest::Client,
    pub stream_client: reqwest::Client,
    pub stream_no_redirect_client: reqwest::Client,
    pub cookie_store: Arc<reqwest::cookie::Jar>,
}

impl AppHttpClient {
    pub fn new() -> Self {
        let cookie_store = Arc::new(reqwest::cookie::Jar::default());
        let resolver = Arc::new(DohDnsResolver::new());

        let client = reqwest::Client::builder()
            .dns_resolver(Arc::clone(&resolver))
            .cookie_provider(Arc::clone(&cookie_store))
            .user_agent(DEFAULT_USER_AGENT)
            .timeout(Duration::from_secs(25))
            .connect_timeout(Duration::from_secs(10))
            .build()
            .expect("failed to build AppHttpClient");

        let no_redirect_client = reqwest::Client::builder()
            .dns_resolver(Arc::clone(&resolver))
            .cookie_provider(Arc::clone(&cookie_store))
            .user_agent(DEFAULT_USER_AGENT)
            .redirect(reqwest::redirect::Policy::none())
            .timeout(Duration::from_secs(25))
            .connect_timeout(Duration::from_secs(10))
            .build()
            .expect("failed to build no_redirect_client");

        // Long-lived stream/download client: uses read_timeout per chunk instead of total body timeout
        let stream_client = reqwest::Client::builder()
            .dns_resolver(Arc::clone(&resolver))
            .cookie_provider(Arc::clone(&cookie_store))
            .user_agent(DEFAULT_USER_AGENT)
            .connect_timeout(Duration::from_secs(15))
            .read_timeout(Duration::from_secs(30))
            .build()
            .expect("failed to build stream_client");

        let stream_no_redirect_client = reqwest::Client::builder()
            .dns_resolver(resolver)
            .cookie_provider(Arc::clone(&cookie_store))
            .user_agent(DEFAULT_USER_AGENT)
            .redirect(reqwest::redirect::Policy::none())
            .connect_timeout(Duration::from_secs(15))
            .read_timeout(Duration::from_secs(30))
            .build()
            .expect("failed to build stream_no_redirect_client");

        Self {
            client,
            no_redirect_client,
            stream_client,
            stream_no_redirect_client,
            cookie_store,
        }
    }

    pub fn add_cookie_header(&self, url: &str, cookie_header: &str) {
        if let Ok(parsed) = url.parse::<reqwest::Url>() {
            for part in split_document_cookies(cookie_header) {
                self.cookie_store.add_cookie_str(part, &parsed);
            }
        }
    }
}

pub(crate) fn split_document_cookies(raw: &str) -> Vec<&str> {
    raw.split(';')
        .map(str::trim)
        .filter(|seg| {
            let Some((name, _val)) = seg.split_once('=') else {
                return false;
            };
            let n = name.trim();
            !n.is_empty()
                && !matches!(
                    n.to_ascii_lowercase().as_str(),
                    "path" | "domain" | "expires" | "max-age" | "samesite"
                )
        })
        .collect()
}
