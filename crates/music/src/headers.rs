//! Headers of the listener's own that go with every request to their server, such as the ones a
//! reverse proxy or an access gateway in front of it asks for. They are often secrets, so they
//! never follow a redirect to another host or from https to http.

use std::collections::HashMap;
use std::sync::{LazyLock, PoisonError, RwLock};

use anyhow::{Context as _, Result, bail};
use reqwest::Url;
use reqwest::header::{
    CONNECTION, CONTENT_LENGTH, HOST, HeaderMap, HeaderName, HeaderValue, TRANSFER_ENCODING,
    UPGRADE,
};
use reqwest::redirect::Policy;
use serde::{Deserialize, Serialize};

/// How many redirects a request with headers may take, the same as reqwest's default policy.
const REDIRECTS: usize = 10;
/// The headers the http client writes itself, which break a request when they are wrong.
const RESERVED: [HeaderName; 5] = [HOST, CONNECTION, CONTENT_LENGTH, TRANSFER_ENCODING, UPGRADE];

/// The headers of each server, by its origin.
static SERVERS: LazyLock<RwLock<HashMap<String, HeaderMap>>> = LazyLock::new(RwLock::default);

/// One header as the listener typed it.
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub struct Header {
    pub name: String,
    pub value: String,
}

/// Reads `headers` into what a request takes. Fails on a name or value http does not allow and on
/// a header the client writes itself. No error repeats a value.
pub fn read(headers: &[Header]) -> Result<HeaderMap> {
    let mut map = HeaderMap::with_capacity(headers.len());
    for header in headers {
        let name = HeaderName::from_bytes(header.name.trim().as_bytes())
            .context("a header has an invalid name")?;
        if RESERVED.contains(&name) {
            bail!("the header {name} cannot be set");
        }
        let mut value = HeaderValue::from_str(header.value.trim())
            .with_context(|| format!("the header {name} has an invalid value"))?;
        value.set_sensitive(true);
        map.append(name, value);
    }
    Ok(map)
}

/// Sends `headers` along with the pictures fetched from `server` until the app closes, in place of
/// those it had. An empty list sends none.
pub fn remember(server: &str, headers: &[Header]) {
    let Ok(url) = Url::parse(server) else {
        return;
    };
    let map = read(headers).unwrap_or_else(|error| {
        log::warn!("headers: cannot use the headers of a server: {error:#}");
        HeaderMap::new()
    });
    let mut servers = SERVERS.write().unwrap_or_else(PoisonError::into_inner);
    match map.is_empty() {
        true => servers.remove(&origin(&url)),
        false => servers.insert(origin(&url), map),
    };
}

/// The headers [`remember`] was given for the server at `url`.
pub(crate) fn of(url: &Url) -> HeaderMap {
    SERVERS
        .read()
        .unwrap_or_else(PoisonError::into_inner)
        .get(&origin(url))
        .cloned()
        .unwrap_or_default()
}

/// Whether headers meant for `from` may go to `to` as well.
pub(crate) fn may_follow(from: &Url, to: &Url) -> bool {
    origin(from) == origin(to) || to.scheme() == "https" && from.host_str() == to.host_str()
}

/// Follows a redirect only where the headers of the request may go, since reqwest sends the default
/// headers of a client along to wherever it is redirected.
pub fn redirects() -> Policy {
    Policy::custom(|attempt| {
        let allowed = attempt
            .previous()
            .last()
            .is_some_and(|from| may_follow(from, attempt.url()));
        if !allowed {
            attempt.error("redirect leaves the server")
        } else if attempt.previous().len() > REDIRECTS {
            attempt.error("too many redirects")
        } else {
            attempt.follow()
        }
    })
}

fn origin(url: &Url) -> String {
    url.origin().ascii_serialization()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn header(name: &str, value: &str) -> Header {
        Header {
            name: name.to_owned(),
            value: value.to_owned(),
        }
    }

    #[test]
    fn a_header_http_does_not_allow_is_refused() {
        let map = read(&[header(" CF-Access-Client-Id ", " abc ")]).unwrap();
        assert_eq!(map["cf-access-client-id"], "abc");
        for (name, value) in [
            ("", "a"),
            ("a b", "c"),
            ("X-Key", "a\nb"),
            ("Host", "a.example"),
        ] {
            assert!(read(&[header(name, value)]).is_err(), "{name}");
        }
    }

    #[test]
    fn headers_stay_on_their_host_and_never_fall_back_to_http() {
        let may =
            |from: &str, to: &str| may_follow(&Url::parse(from).unwrap(), &Url::parse(to).unwrap());
        assert!(may("http://a.example/x", "http://a.example/y"));
        assert!(may("http://a.example/", "https://a.example/"));
        assert!(!may("https://a.example/", "http://a.example/"));
        assert!(!may("https://a.example/", "https://b.example/"));
    }
}
