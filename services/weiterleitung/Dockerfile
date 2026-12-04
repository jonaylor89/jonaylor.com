# Built on the workstation for linux/amd64 and loaded onto the server:
#   docker build --platform linux/amd64 --tag jonaylor/weiterleitung .
FROM lukemathwalker/cargo-chef:latest-rust-1 AS chef
WORKDIR /app

FROM chef AS planner
COPY . .
RUN cargo chef prepare --recipe-path recipe.json

FROM chef AS builder
COPY --from=planner /app/recipe.json recipe.json
RUN cargo chef cook --release --recipe-path recipe.json
COPY . .
ENV SQLX_OFFLINE=true
RUN cargo build --release --bin weiterleitung

FROM debian:trixie-slim AS runtime
WORKDIR /app
RUN apt-get update -y \
    && apt-get install -y --no-install-recommends ca-certificates \
    && apt-get clean -y \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 weiterleitung \
    && mkdir -p /app/data \
    && chown weiterleitung /app/data
COPY --from=builder /app/target/release/weiterleitung weiterleitung
COPY configuration/base.yaml configuration/production.yaml configuration/
ENV APP_ENVIRONMENT=production
USER weiterleitung
EXPOSE 8000
ENTRYPOINT ["./weiterleitung"]
