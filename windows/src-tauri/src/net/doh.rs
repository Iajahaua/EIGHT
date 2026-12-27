use dashmap::DashMap;
use reqwest::dns::{Addrs, Name, Resolve, Resolving};
use serde::Deserialize;
use std::net::{IpAddr, Ipv4Addr, SocketAddr};
use std::sync::Arc;
use std::time::{Duration, Instant};

const CACHE_TTL: Duration = Duration::from_secs(15 * 60);
const MAX_CACHE_ENTRIES: usize = 512;

struct InflightGuard {
    inflight: Arc<DashMap<String, Arc<tokio::sync::Notify>>>,
    host: String,
    notify: Arc<tokio::sync::Notify>,
    active: bool,
}

impl Drop for InflightGuard {
    fn drop(&mut self) {
        if self.active {
            self.inflight
                .remove_if(&self.host, |_, v| Arc::ptr_eq(v, &self.notify));
            self.notify.notify_waiters();
        }
    }
}

fn filter_public_ips(ips: Vec<IpAddr>) -> Vec<IpAddr> {
    ips.into_iter()
        .filter(|ip| !crate::security::url_guard::is_forbidden_ip(*ip))
        .collect()
}

fn encode_dns_query_host(host: &str) -> Option<String> {
    let trimmed = host.trim().trim_end_matches('.');
    if trimmed.is_empty() || trimmed.len() > 253 {
        return None;
    }
    if trimmed
        .bytes()
        .all(|b| b.is_ascii_alphanumeric() || b == b'-' || b == b'.')
    {
        Some(trimmed.to_ascii_lowercase())
    } else {
        None
    }
}

#[derive(Debug, Deserialize)]
struct DohAnswer {
    #[serde(rename = "type")]
    record_type: u16,
    data: String,
}

#[derive(Debug, Deserialize)]
struct DohJsonResponse {
    #[serde(rename = "Status")]
    status: Option<i32>,
    #[serde(rename = "Answer")]
    answer: Option<Vec<DohAnswer>>,
}

#[derive(Clone)]
struct CachedIps {
    ips: Vec<IpAddr>,
    inserted_at: Instant,
}

pub struct DohDnsResolver {
    cache: Arc<DashMap<String, CachedIps>>,
    inflight: Arc<DashMap<String, Arc<tokio::sync::Notify>>>,
    bootstrap_client: reqwest::Client,
}

impl DohDnsResolver {
    pub fn new() -> Self {
        let cf_addr = SocketAddr::new(IpAddr::V4(Ipv4Addr::new(1, 1, 1, 1)), 443);
        let cf_alt = SocketAddr::new(IpAddr::V4(Ipv4Addr::new(1, 0, 0, 1)), 443);
        let gg_addr = SocketAddr::new(IpAddr::V4(Ipv4Addr::new(8, 8, 8, 8)), 443);
        let gg_alt = SocketAddr::new(IpAddr::V4(Ipv4Addr::new(8, 8, 4, 4)), 443);

        let bootstrap_client = reqwest::Client::builder()
            .timeout(Duration::from_millis(2500))
            .resolve_to_addrs("cloudflare-dns.com", &[cf_addr, cf_alt])
            .resolve_to_addrs("dns.google", &[gg_addr, gg_alt])
            .build()
            .expect("bootstrap reqwest client");

        Self {
            cache: Arc::new(DashMap::new()),
            inflight: Arc::new(DashMap::new()),
            bootstrap_client,
        }
    }

    pub fn parse_doh_json(raw: &str) -> Vec<IpAddr> {
        let Ok(parsed) = serde_json::from_str::<DohJsonResponse>(raw) else {
            return Vec::new();
        };
        if parsed.status.unwrap_or(0) != 0 {
            return Vec::new();
        }
        parsed
            .answer
            .unwrap_or_default()
            .into_iter()
            .filter(|a| a.record_type == 1 || a.record_type == 28)
            .filter_map(|a| a.data.trim().parse::<IpAddr>().ok())
            .collect()
    }

    pub fn get_cached(&self, host: &str) -> Option<Vec<IpAddr>> {
        let entry = self.cache.get(host)?;
        if entry.inserted_at.elapsed() < CACHE_TTL {
            Some(entry.ips.clone())
        } else {
            drop(entry);
            self.cache.remove(host);
            None
        }
    }

    pub fn insert_cache(&self, host: &str, ips: Vec<IpAddr>) {
        if ips.is_empty() {
            return;
        }
        if self.cache.len() >= MAX_CACHE_ENTRIES {
            let expired: Vec<String> = self
                .cache
                .iter()
                .filter(|entry| entry.inserted_at.elapsed() >= CACHE_TTL)
                .map(|entry| entry.key().clone())
                .collect();
            for key in expired {
                self.cache.remove(&key);
            }
            if self.cache.len() >= MAX_CACHE_ENTRIES {
                let oldest = self
                    .cache
                    .iter()
                    .min_by_key(|entry| entry.inserted_at)
                    .map(|entry| entry.key().clone());
                if let Some(key) = oldest {
                    self.cache.remove(&key);
                }
            }
        }
        self.cache.insert(
            host.to_string(),
            CachedIps {
                ips,
                inserted_at: Instant::now(),
            },
        );
    }

    async fn query_single_doh(client: reqwest::Client, url: String) -> Vec<IpAddr> {
        let Ok(resp) = client
            .get(&url)
            .header("Accept", "application/dns-json")
            .send()
            .await
        else {
            return Vec::new();
        };
        let Ok(text) = resp.text().await else {
            return Vec::new();
        };
        Self::parse_doh_json(&text)
    }

    async fn query_doh_record(&self, encoded_host: &str, qtype: &str) -> Vec<IpAddr> {
        let cf_url = format!("https://cloudflare-dns.com/dns-query?name={encoded_host}&type={qtype}");
        let gg_url = format!("https://dns.google/resolve?name={encoded_host}&type={qtype}");
        let mut cf_fut = Box::pin(Self::query_single_doh(self.bootstrap_client.clone(), cf_url));
        let mut gg_fut = Box::pin(Self::query_single_doh(self.bootstrap_client.clone(), gg_url));

        tokio::select! {
            ips = &mut cf_fut => {
                if !ips.is_empty() {
                    return ips;
                }
                gg_fut.await
            }
            ips = &mut gg_fut => {
                if !ips.is_empty() {
                    return ips;
                }
                cf_fut.await
            }
        }
    }

    async fn query_doh(&self, host: &str) -> Vec<IpAddr> {
        let Some(encoded_host) = encode_dns_query_host(host) else {
            return Vec::new();
        };
        let v4 = self.query_doh_record(&encoded_host, "A").await;
        if !v4.is_empty() {
            return v4;
        }
        self.query_doh_record(&encoded_host, "AAAA").await
    }
}

impl Resolve for DohDnsResolver {
    fn resolve(&self, name: Name) -> Resolving {
        let host = name.as_str().to_string();
        let cache = Arc::clone(&self.cache);
        let inflight = Arc::clone(&self.inflight);
        let client = self.bootstrap_client.clone();

        Box::pin(async move {
            if let Ok(ip) = host.parse::<IpAddr>() {
                let addrs: Addrs = Box::new(std::iter::once(SocketAddr::new(ip, 0)));
                return Ok(addrs);
            }

            let host_lower = host.trim_end_matches('.').to_ascii_lowercase();
            if host_lower == "localhost"
                || host_lower.ends_with(".localhost")
                || host_lower.ends_with(".local")
                || !host_lower.contains('.')
            {
                let sys_addrs: Vec<SocketAddr> = tokio::net::lookup_host((host.as_str(), 0)).await?.collect();
                let addrs: Addrs = Box::new(sys_addrs.into_iter());
                return Ok(addrs);
            }

            if let Some(entry) = cache.get(&host_lower) {
                if entry.inserted_at.elapsed() < CACHE_TTL {
                    let list: Vec<SocketAddr> = entry.ips.iter().map(|ip| SocketAddr::new(*ip, 0)).collect();
                    let addrs: Addrs = Box::new(list.into_iter());
                    return Ok(addrs);
                }
            }

            // Singleflight coalescing: avoid parallel startup thundering herd on the same host
            let (notify, is_leader) = {
                use dashmap::mapref::entry::Entry;
                match inflight.entry(host_lower.clone()) {
                    Entry::Occupied(e) => (Arc::clone(e.get()), false),
                    Entry::Vacant(v) => {
                        let n = Arc::new(tokio::sync::Notify::new());
                        v.insert(Arc::clone(&n));
                        (n, true)
                    }
                }
            };
            let _inflight_guard = InflightGuard {
                inflight: Arc::clone(&inflight),
                host: host_lower.clone(),
                notify: Arc::clone(&notify),
                active: is_leader,
            };

            if !is_leader {
                let _ = tokio::time::timeout(Duration::from_secs(4), notify.notified()).await;
                if let Some(entry) = cache.get(&host_lower) {
                    if entry.inserted_at.elapsed() < CACHE_TTL {
                        let list: Vec<SocketAddr> = entry.ips.iter().map(|ip| SocketAddr::new(*ip, 0)).collect();
                        let addrs: Addrs = Box::new(list.into_iter());
                        return Ok(addrs);
                    }
                }
            }

            let temp = DohDnsResolver {
                cache: Arc::clone(&cache),
                inflight: Arc::clone(&inflight),
                bootstrap_client: client,
            };
            let doh_raw = temp.query_doh(&host_lower).await;
            if !doh_raw.is_empty() {
                // Reject non-public IPs returned by DoH to prevent DNS rebinding into LAN/loopback/metadata.
                let public_ips = filter_public_ips(doh_raw);
                if public_ips.is_empty() {
                    return Err(Box::new(std::io::Error::new(
                        std::io::ErrorKind::PermissionDenied,
                        format!("Refusing non-public DNS resolution for {host_lower}"),
                    )) as Box<dyn std::error::Error + Send + Sync>);
                }
                temp.insert_cache(&host_lower, public_ips.clone());
                let list: Vec<SocketAddr> = public_ips.into_iter().map(|ip| SocketAddr::new(ip, 0)).collect();
                let addrs: Addrs = Box::new(list.into_iter());
                return Ok(addrs);
            }

            let sys_addrs: Vec<SocketAddr> = tokio::net::lookup_host((host.as_str(), 0)).await?.collect();
            let public_addrs: Vec<SocketAddr> = sys_addrs
                .into_iter()
                .filter(|sa| !crate::security::url_guard::is_forbidden_ip(sa.ip()))
                .collect();
            if public_addrs.is_empty() {
                return Err(Box::new(std::io::Error::new(
                    std::io::ErrorKind::PermissionDenied,
                    format!("Refusing non-public DNS resolution for {host_lower}"),
                )) as Box<dyn std::error::Error + Send + Sync>);
            }
            let ips: Vec<IpAddr> = public_addrs.iter().map(|s| s.ip()).collect();
            temp.insert_cache(&host_lower, ips);
            let addrs: Addrs = Box::new(public_addrs.into_iter());
            Ok(addrs)
        })
    }
}
