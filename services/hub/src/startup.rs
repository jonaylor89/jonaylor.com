use axum::extract::DefaultBodyLimit;
use axum::routing::{delete, get, post, put};
use axum::{Router, middleware, serve::Serve};
use secrecy::ExposeSecret;
use sqlx::SqlitePool;
use sqlx::sqlite::SqlitePoolOptions;
use time::Duration;
use tokio::net::TcpListener;
use tower_http::cors::{AllowOrigin, CorsLayer};
use tower_http::trace::TraceLayer;
use tower_sessions::cookie::Key;
use tower_sessions::service::PrivateCookie;
use tower_sessions::{Expiry, SessionManagerLayer};
use tower_sessions_redis_store::{
    RedisStore,
    fred::{
        interfaces::ClientLike,
        prelude::{Config, Pool},
    },
};

use crate::authentication::AuthenticatedUser;
use crate::configuration::{DatabaseSettings, Settings, TipLinks};
use crate::domain::VaultVisibility;
use crate::email_client::EmailClient;
use crate::memory::{
    MemoryEngine, add_memory_handler, list_memories_handler, search_memory_handler,
};
use crate::pastebin::{
    api_create_paste, create_paste_from_form, delete_paste, pastebin_admin, show_paste,
};
use crate::routes::{
    admin_dashboard, admin_stats, api_publish_newsletter, api_record_download, api_subscribe,
    apple_touch_icon, change_password, change_password_form, confirm, delete_subscriber,
    favicon_ico, favicon_svg, get_newsletter, health_check, home, list_dead_letters,
    list_downloads, list_newsletters, list_subscribers, log_out, login, login_form,
    newsletters_form, og_image, preview_newsletter, publish_newsletter, retry_dead_letter,
    robots_txt, subscribe, unsubscribe_get, unsubscribe_post,
};
use crate::vault::api::{create_thread_share, handoff_record, ingest_events};
use crate::vault::web::{
    cli_login, create_api_key, create_share, get_shared_thread, global_search, password_share,
    revoke_api_key, revoke_share, thread_page, thread_search, thread_tree, threads_index,
    vault_admin,
};

pub struct Application {
    port: u16,
    server: Serve<TcpListener, Router, Router>,
    blob_data_dir: std::path::PathBuf,
}

impl Application {
    pub async fn build(configuration: Settings) -> Result<Self, anyhow::Error> {
        let connection_pool = get_connection_pool(&configuration.database).await;

        // Run migrations to ensure the schema exists (SQLite DB may be freshly created).
        sqlx::migrate!("./migrations").run(&connection_pool).await?;
        let email_client = configuration.email_client.clone().client();

        let redis_config = Config::from_url(configuration.redis_uri.expose_secret().as_str())?;
        // Use a smaller pool size to avoid connection issues
        let pool_size = if cfg!(test) { 1 } else { 6 };
        let redis_pool = Pool::new(redis_config, None, None, None, pool_size)?;

        // Connect to Redis with a timeout
        let connect_future = async {
            let _handles = redis_pool.connect();
            redis_pool.wait_for_connect().await
        };

        tokio::time::timeout(std::time::Duration::from_secs(5), connect_future)
            .await
            .map_err(|_| anyhow::anyhow!("Redis connection timeout"))??;

        let redis_store = RedisStore::new(redis_pool.clone());
        let key = Key::derive_from(
            configuration
                .application
                .hmac_secret
                .expose_secret()
                .as_bytes(),
        );
        let session_layer = SessionManagerLayer::new(redis_store)
            .with_private(key)
            .with_expiry(Expiry::OnInactivity(Duration::seconds(60 * 60 * 24 * 30)));

        let address = format!(
            "{}:{}",
            configuration.application.host, configuration.application.port
        );

        let listener = TcpListener::bind(address).await?;

        let port = listener.local_addr().unwrap().port();

        let memory_engine = MemoryEngine::new(&configuration.memory).await;

        let state = AppState {
            db_pool: connection_pool.clone(),
            email_client: email_client.clone(),
            base_url: ApplicationBaseUrl(configuration.application.base_url.clone()),
            tip_links: configuration.application.tip_links.clone(),
            hmac_secret: configuration
                .application
                .hmac_secret
                .expose_secret()
                .clone(),
            vault: VaultState {
                data_dir: configuration.vault.data_dir.clone(),
                base_url: configuration.application.base_url.clone(),
                default_visibility: configuration.vault.default_visibility,
                public_sharing: configuration.vault.public_sharing,
                hmac_secret: configuration
                    .application
                    .hmac_secret
                    .expose_secret()
                    .clone(),
            },
            memory: memory_engine,
        };

        let _ = connection_pool;
        let server = run(listener, state, session_layer)?;

        Ok(Self {
            port,
            server,
            blob_data_dir: configuration.vault.data_dir.clone(),
        })
    }

    pub fn port(&self) -> u16 {
        self.port
    }

    pub async fn run_until_stopped(self) -> Result<(), std::io::Error> {
        crate::vault::prepare_blob_dirs(&self.blob_data_dir).await?;
        self.server.await.map_err(std::io::Error::other)
    }

    pub async fn run_with_graceful_shutdown(
        self,
        shutdown_signal: impl std::future::Future<Output = ()> + Send + 'static,
    ) -> Result<(), std::io::Error> {
        crate::vault::prepare_blob_dirs(&self.blob_data_dir).await?;
        self.server
            .with_graceful_shutdown(shutdown_signal)
            .await
            .map_err(std::io::Error::other)
    }
}

#[derive(Clone)]
pub struct ApplicationBaseUrl(pub String);

#[derive(Clone)]
pub struct AppState {
    pub db_pool: SqlitePool,
    pub email_client: EmailClient,
    pub base_url: ApplicationBaseUrl,
    pub tip_links: Option<TipLinks>,
    pub hmac_secret: String,
    pub vault: VaultState,
    pub memory: MemoryEngine,
}

#[derive(Clone)]
pub struct VaultState {
    pub data_dir: std::path::PathBuf,
    pub base_url: String,
    pub default_visibility: VaultVisibility,
    pub public_sharing: bool,
    pub hmac_secret: String,
}

impl axum::extract::FromRef<AppState> for SqlitePool {
    fn from_ref(state: &AppState) -> Self {
        state.db_pool.clone()
    }
}

impl axum::extract::FromRef<AppState> for EmailClient {
    fn from_ref(state: &AppState) -> Self {
        state.email_client.clone()
    }
}

impl axum::extract::FromRef<AppState> for Option<TipLinks> {
    fn from_ref(state: &AppState) -> Self {
        state.tip_links.clone()
    }
}

impl axum::extract::FromRef<AppState> for ApplicationBaseUrl {
    fn from_ref(state: &AppState) -> Self {
        state.base_url.clone()
    }
}

fn build_router(
    session_layer: SessionManagerLayer<RedisStore<Pool>, PrivateCookie>,
) -> Router<AppState> {
    let admin_routes = Router::<AppState>::new()
        .route("/dashboard", get(admin_dashboard))
        .route(
            "/newsletters",
            get(newsletters_form).post(publish_newsletter),
        )
        .route("/newsletters/list", get(list_newsletters))
        .route("/newsletters/preview", post(preview_newsletter))
        .route("/newsletters/{issue_id}", get(get_newsletter))
        .route("/subscribers", get(list_subscribers))
        .route("/downloads", get(list_downloads))
        .route("/subscribers/{subscriber_id}", delete(delete_subscriber))
        .route("/stats", get(admin_stats))
        .route("/dead-letters", get(list_dead_letters))
        .route(
            "/dead-letters/{newsletter_issue_id}/{subscriber_email}",
            post(retry_dead_letter),
        )
        .route(
            "/pastebin",
            get(pastebin_admin).post(create_paste_from_form),
        )
        .route("/pastebin/{paste_id}/delete", post(delete_paste))
        .route("/password", get(change_password_form).post(change_password))
        .route("/logout", post(log_out))
        // Vault admin portal — same session guard as newsletter admin
        .route("/threads", get(threads_index))
        .route("/threads/{thread_id}", get(thread_page))
        .route("/threads/{thread_id}/tree", get(thread_tree))
        .route("/threads/{thread_id}/search", get(thread_search))
        .route("/threads/{thread_id}/share", post(create_share))
        .route("/vault", get(vault_admin))
        .route("/vault/search", get(global_search))
        .route("/vault/clients", post(create_api_key))
        .route("/vault/clients/{client_id}/revoke", post(revoke_api_key))
        .route("/vault/shares/{share_id}/revoke", post(revoke_share))
        .route_layer(middleware::from_extractor::<AuthenticatedUser>());

    let cors = CorsLayer::new()
        .allow_origin(AllowOrigin::list([
            "https://jonaylor.com".parse().unwrap(),
            "https://www.jonaylor.com".parse().unwrap(),
            "https://paperclock.jonaylor.com".parse().unwrap(),
            "https://parlo.jonaylor.com".parse().unwrap(),
            "https://saintjohn.jonaylor.com".parse().unwrap(),
            "https://goeschelboard.jonaylor.com".parse().unwrap(),
            "https://getfuego.dev".parse().unwrap(),
            "https://www.getfuego.dev".parse().unwrap(),
            "http://localhost:4321".parse().unwrap(),
        ]))
        .allow_methods([http::Method::POST, http::Method::PUT, http::Method::OPTIONS])
        .allow_headers([http::header::CONTENT_TYPE, http::header::AUTHORIZATION]);

    Router::<AppState>::new()
        .route("/", get(home))
        .route("/health_check", get(health_check))
        .route("/favicon.ico", get(favicon_ico))
        .route("/favicon.svg", get(favicon_svg))
        .route("/apple-touch-icon.png", get(apple_touch_icon))
        .route("/og-image.jpg", get(og_image))
        .route("/robots.txt", get(robots_txt))
        .route("/subscriptions", post(subscribe))
        .route("/subscriptions/confirm", get(confirm))
        .route(
            "/subscriptions/unsubscribe",
            get(unsubscribe_get).post(unsubscribe_post),
        )
        .route("/login", get(login_form).post(login))
        .route("/cli-login", get(cli_login))
        .route("/api/newsletters", post(api_publish_newsletter))
        .route("/api/subscriptions", post(api_subscribe))
        .route("/api/downloads", post(api_record_download))
        .route(
            "/api/pastes",
            put(api_create_paste).layer(DefaultBodyLimit::max(256 * 1024)),
        )
        // Vault: stateless API ingest from the VS Code extension (Bearer token in DB).
        .route(
            "/api/v1/events/batch",
            post(ingest_events).layer(DefaultBodyLimit::max(25 * 1024 * 1024)),
        )
        .route("/api/v1/handoffs", post(handoff_record))
        .route(
            "/api/v1/threads/{thread_id}/shares",
            post(create_thread_share),
        )
        // Memory API
        .route(
            "/api/memory",
            post(add_memory_handler).layer(DefaultBodyLimit::max(128 * 1024)),
        )
        .route(
            "/api/memory/search",
            post(search_memory_handler).layer(DefaultBodyLimit::max(16 * 1024)),
        )
        .route("/api/memory/{user_id}", get(list_memories_handler))
        .route("/p/{paste}", get(show_paste))
        // Vault: public share URLs (no auth; password-protected shares present a form).
        .route(
            "/s/{share_token}",
            get(get_shared_thread).post(password_share),
        )
        .nest("/admin", admin_routes)
        .layer(session_layer)
        .layer(cors)
        .layer(TraceLayer::new_for_http())
}

fn run(
    listener: TcpListener,
    state: AppState,
    session_layer: SessionManagerLayer<RedisStore<Pool>, PrivateCookie>,
) -> Result<axum::serve::Serve<TcpListener, Router, Router>, anyhow::Error> {
    let app: Router = build_router(session_layer).with_state::<()>(state);
    let server = axum::serve(listener, app);

    Ok(server)
}

pub async fn get_connection_pool(configuration: &DatabaseSettings) -> SqlitePool {
    SqlitePoolOptions::new()
        .acquire_timeout(std::time::Duration::from_secs(2))
        .connect(&configuration.connection_string())
        .await
        .expect("Failed to create SQLite connection pool")
}
