# Xebia LMS — Learning Delivery Service

[![Java](https://img.shields.io/badge/Java-21-blue)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.4-brightgreen)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7.4-red)](https://redis.io/)

Microservice responsible for:
- **Content hierarchy** — Course references, Modules, Lessons with Draft→Published workflow
- **Attachments** — Non-video resources (PDF, slides) via private AWS S3
- **Video pipeline** — Upload → FFmpeg multi-bitrate HLS conversion → Private S3
- **HLS Streaming** — Enrollment-gated proxy; never exposes raw S3 keys
- **Progress tracking** — Watch progress, lesson/module/course completions, resume
- **Engagement** — Learner notes and bookmarks anchored to timestamps
- **Outbox** — Transactional event publishing (SDD LLD §3.2)
- **Rate limiting** — Bucket4j per-IP token buckets

Part of the Xebia LMS microservices platform (SDD v2.0).

---

## Quick Start (Docker Compose)

```bash
docker compose up -d
```

This starts:
| Service | Port |
|---------|------|
| learning-delivery-service | 8083 |
| PostgreSQL 16 | 5433 |
| Redis 7.4 | 6380 |
| LocalStack (S3) | 4566 |

Swagger UI: http://localhost:8083/swagger-ui.html

---

## Prerequisites

| Tool | Version |
|------|---------|
| Java | 21+ |
| Maven | 3.9+ (or use `./mvnw`) |
| Docker | 24+ |
| FFmpeg | 6+ (for video conversion) |

---

## Build

```bash
# Unit tests only
./mvnw test

# Full build including integration tests
./mvnw verify

# Skip all tests
./mvnw package -DskipTests

# Docker image
./mvnw spring-boot:build-image -DskipTests
```

---

## Configuration

| Property | Default | Description |
|----------|---------|-------------|
| `app.aws.s3.bucket-name` | `xebia-lms-learning` | Private S3 bucket |
| `app.aws.region` | `ap-south-1` | AWS region |
| `app.ffmpeg.executable` | `/usr/bin/ffmpeg` | FFmpeg path |
| `app.video.temp-dir` | `/tmp/lms/video-conversion` | Conversion work dir |
| `app.enrollment.service-url` | `http://course-service:8082` | Course Service URL |
| `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` | IAM JWKS endpoint | JWT validation |

See `src/main/resources/application.yml` for full configuration.

---

## API

See [docs/API.md](docs/API.md) for the complete API reference.

Interactive Swagger UI available at `/swagger-ui.html` (dev only).

---

## Architecture

Clean Architecture (ports & adapters):
```
interfaces/     ← Controllers, DTOs, Filters, Mappers
application/    ← Use cases, Ports
domain/         ← Entities, Enums, State machines
infrastructure/ ← JPA, Redis, S3, FFmpeg, Feign, Outbox
```

Key patterns:
- **Transactional Outbox** (SDD LLD §3.2) — domain events persist atomically with business data
- **Idempotency-Key** (SDD LLD §3.6) — POST/PUT replay support
- **Distributed trace** — `X-Trace-Id` propagated from Gateway through all logs and error responses

---

## Video Pipeline

```
Trainer → POST /videos/upload-init
        ← presigned S3 PUT URL

Trainer → PUT <presigned-url> (uploads MP4 directly to S3)

Trainer → POST /videos/{id}/complete-upload
        ← 202 Accepted

VideoConversionWorker (scheduled, every 5s)
  → generates a presigned S3 GET URL for the source MP4
  → runs FFmpeg, reading the source directly from S3 via the presigned URL (no local download)
  → FFmpeg generates multi-bitrate HLS (720p, 480p, 360p)
  → uploads HLS files to S3
  → marks video READY

Learner → GET /stream/lessons/{id}/manifest
        ← { masterPlaylistUrl, resumePositionSeconds }

HLS Player → GET /stream/lessons/{id}/hls/master.m3u8
           ← rewritten m3u8 (variant URLs point to proxy)

HLS Player → GET /stream/lessons/{id}/hls/0/segment_000.ts
           ← 302 → presigned S3 URL (30-min TTL)
```

Raw S3 keys are **never** returned to any client.

---

## License

Internal — Confidential. © 2026 Xebia Group. All Rights Reserved.
