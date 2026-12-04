//! `POST /ingest`, the HTTP front door used when a Cloudflare Email Worker is
//! the MX and the SMTP listener is closed.

use crate::harness::{TestApp, spawn_app};
use weiterleitung::alias::insert_alias;
use weiterleitung::delivery::list_recent;
use weiterleitung::domain::EmailAddress;
use weiterleitung::mailbox::insert_mailbox;

const TOKEN: &str = "test-ingest-token";
const MESSAGE: &str = "From: Shop Support <support@shop.example>\r\n\
To: shop.1a2b@example.com\r\n\
Subject: Your order\r\n\
\r\n\
Thanks for your order.\r\n";

async fn app_with_alias() -> TestApp {
    let app = spawn_app().await;
    let mailbox = insert_mailbox(
        &app.pool,
        &EmailAddress::parse("me@personal.example").unwrap(),
        true,
    )
    .await
    .unwrap();
    insert_alias(
        &app.pool,
        &EmailAddress::parse("shop.1a2b@example.com").unwrap(),
        &mailbox.mailbox_id,
        None,
        None,
        None,
    )
    .await
    .unwrap();
    app
}

async fn post(
    app: &TestApp,
    token: &str,
    from: &str,
    to: &str,
    body: impl Into<reqwest::Body>,
) -> (u16, serde_json::Value) {
    let response = TestApp::client()
        .post(format!("{}/ingest", app.address))
        .bearer_auth(token)
        .header("X-Envelope-From", from)
        .header("X-Envelope-To", to)
        .header("Content-Type", "message/rfc822")
        .body(body)
        .send()
        .await
        .expect("Failed to execute the request");
    let status = response.status().as_u16();
    let body = response.json().await.unwrap_or(serde_json::Value::Null);
    (status, body)
}

#[tokio::test]
async fn ingest_requires_the_ingest_token() {
    let app = app_with_alias().await;

    let (status, _) = post(
        &app,
        "test-api-key",
        "support@shop.example",
        "shop.1a2b@example.com",
        MESSAGE,
    )
    .await;
    assert_eq!(status, 401);
    assert!(list_recent(&app.pool, 10).await.unwrap().is_empty());
}

#[tokio::test]
async fn ingested_mail_is_forwarded_and_replies_go_back_out_as_the_alias() {
    let app = app_with_alias().await;

    let (status, body) = post(
        &app,
        TOKEN,
        "<support@shop.example>",
        "shop.1a2b@example.com",
        MESSAGE,
    )
    .await;
    assert_eq!(status, 202, "{body}");

    let queued = list_recent(&app.pool, 10).await.unwrap();
    assert_eq!(queued.len(), 1);
    let forward = &queued[0];
    assert_eq!(forward.direction, "forward");
    assert_eq!(forward.envelope_to, "me@personal.example");
    let reverse_alias = forward.envelope_from.clone();
    assert!(reverse_alias.starts_with("ct."), "{reverse_alias}");

    // The mailbox answers through the reverse alias, also via ingest.
    let reply = format!(
        "From: me@personal.example\r\nTo: {reverse_alias}\r\nSubject: Re: Your order\r\n\r\nThanks!\r\n"
    );
    let (status, body) = post(&app, TOKEN, "me@personal.example", &reverse_alias, reply).await;
    assert_eq!(status, 202, "{body}");

    let queued = list_recent(&app.pool, 10).await.unwrap();
    let reply = queued
        .iter()
        .find(|m| m.direction == "reply")
        .expect("The reply was not queued");
    assert_eq!(reply.envelope_from, "shop.1a2b@example.com");
    assert_eq!(reply.envelope_to, "support@shop.example");
}

#[tokio::test]
async fn unroutable_recipients_are_rejected_with_a_reason() {
    let app = app_with_alias().await;

    let (status, body) = post(
        &app,
        TOKEN,
        "support@shop.example",
        "nobody@example.com",
        MESSAGE,
    )
    .await;
    assert_eq!(status, 422);
    assert_eq!(body["error"], "rejected");
    assert!(
        body["reason"].as_str().unwrap().contains("No such alias"),
        "{body}"
    );

    // Only the alias's mailbox may send through a reverse alias.
    let (status, _) = post(
        &app,
        TOKEN,
        "stranger@evil.example",
        "ct.doesnotexist@example.com",
        MESSAGE,
    )
    .await;
    assert_eq!(status, 422);

    assert!(list_recent(&app.pool, 10).await.unwrap().is_empty());
}

#[tokio::test]
async fn missing_envelope_headers_are_a_bad_request() {
    let app = app_with_alias().await;

    let response = TestApp::client()
        .post(format!("{}/ingest", app.address))
        .bearer_auth(TOKEN)
        .header("X-Envelope-From", "support@shop.example")
        .body(MESSAGE)
        .send()
        .await
        .expect("Failed to execute the request");
    assert_eq!(response.status().as_u16(), 400);
}

#[tokio::test]
async fn oversized_messages_are_refused() {
    let app = app_with_alias().await;
    let limit = app.settings.inbound.max_message_size;

    let (status, _) = post(
        &app,
        TOKEN,
        "support@shop.example",
        "shop.1a2b@example.com",
        "x".repeat(limit + 1),
    )
    .await;
    assert_eq!(status, 413);
    assert!(list_recent(&app.pool, 10).await.unwrap().is_empty());
}
