//! `POST /ingest`: the HTTP alternative to the inbound SMTP listener, for when a
//! front door such as a Cloudflare Email Worker is the MX and port 25 on this
//! host stays closed.
//!
//! The request carries one message for one recipient:
//!
//! - `Authorization: Bearer <ingest.token>`
//! - `X-Envelope-From`: the SMTP `MAIL FROM` (empty for the null sender)
//! - `X-Envelope-To`: the SMTP `RCPT TO`
//! - body: the raw RFC 5322 message
//!
//! Responses mirror the SMTP verdicts so the caller can relay them:
//! `202` accepted, `422` permanently rejected (the `reason` is meant for the
//! sender), `413` too large, `503` temporary failure, `401` bad token.

use axum::Json;
use axum::body::Bytes;
use axum::extract::State;
use axum::http::header::AUTHORIZATION;
use axum::http::{HeaderMap, StatusCode};
use axum::response::{IntoResponse, Response};
use secrecy::ExposeSecret;

use crate::authentication::constant_time_eq;
use crate::smtp::{Envelope, MailHandler, RecipientDecision};
use crate::startup::AppState;

#[tracing::instrument(name = "Ingest message", skip(state, headers, body), fields(size = body.len()))]
pub async fn ingest(State(state): State<AppState>, headers: HeaderMap, body: Bytes) -> Response {
    if !authorized(&state, &headers) {
        return error(StatusCode::UNAUTHORIZED, "unauthorized", None);
    }

    let Some(mail_from) = envelope_address(&headers, "x-envelope-from") else {
        return error(
            StatusCode::BAD_REQUEST,
            "missing_envelope",
            Some("X-Envelope-From is required (empty for the null sender)"),
        );
    };
    let Some(recipient) = envelope_address(&headers, "x-envelope-to").filter(|r| !r.is_empty())
    else {
        return error(
            StatusCode::BAD_REQUEST,
            "missing_envelope",
            Some("X-Envelope-To is required"),
        );
    };

    if let RecipientDecision::Reject(reason) =
        state.router.verify_recipient(&mail_from, &recipient).await
    {
        tracing::info!(recipient = %recipient, reason = %reason, "Ingested recipient rejected");
        return error(StatusCode::UNPROCESSABLE_ENTITY, "rejected", Some(&reason));
    }

    let envelope = Envelope {
        mail_from,
        rcpt_to: vec![recipient],
        data: body.to_vec(),
    };
    match state.router.handle(envelope).await {
        Ok(()) => (
            StatusCode::ACCEPTED,
            Json(serde_json::json!({"status": "accepted"})),
        )
            .into_response(),
        Err(reason) => error(
            StatusCode::SERVICE_UNAVAILABLE,
            "temporary_failure",
            Some(&reason),
        ),
    }
}

fn authorized(state: &AppState, headers: &HeaderMap) -> bool {
    let Some(expected) = state.ingest.token.as_ref() else {
        return false;
    };
    let Some((scheme, token)) = headers
        .get(AUTHORIZATION)
        .and_then(|value| value.to_str().ok())
        .and_then(|value| value.split_once(' '))
    else {
        return false;
    };
    scheme.eq_ignore_ascii_case("bearer")
        && !token.is_empty()
        && constant_time_eq(token.as_bytes(), expected.expose_secret().as_bytes())
}

/// Reads an envelope header, accepting both `a@b` and `<a@b>`; `<>` is the
/// null sender and comes back as an empty string.
fn envelope_address(headers: &HeaderMap, name: &str) -> Option<String> {
    let value = headers.get(name)?.to_str().ok()?.trim();
    let value = value
        .strip_prefix('<')
        .and_then(|v| v.strip_suffix('>'))
        .unwrap_or(value);
    Some(value.trim().to_string())
}

fn error(status: StatusCode, code: &str, reason: Option<&str>) -> Response {
    let body = match reason {
        Some(reason) => serde_json::json!({"error": code, "reason": reason}),
        None => serde_json::json!({"error": code}),
    };
    (status, Json(body)).into_response()
}
