# Learning Delivery Service — API Reference

Base path: `/api/v1`
Auth: Bearer JWT (RS256, issued by IAM Service)
Interactive docs: `/swagger-ui.html`

## Content Management

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/modules` | ADMIN, TRAINER | Create module |
| GET | `/modules/{id}` | Any | Get module |
| GET | `/modules?courseReferenceId=` | Any | List modules |
| PUT | `/modules/{id}` | ADMIN, TRAINER | Update module |
| DELETE | `/modules/{id}` | ADMIN, TRAINER | Soft-delete module |
| PUT | `/modules/reorder` | ADMIN, TRAINER | Reorder modules |
| POST | `/lessons` | ADMIN, TRAINER | Create lesson |
| GET | `/lessons/{id}` | Any* | Get lesson |
| GET | `/lessons?moduleId=` | Any* | List lessons |
| PUT | `/lessons/{id}` | ADMIN, TRAINER | Update lesson |
| DELETE | `/lessons/{id}` | ADMIN, TRAINER | Soft-delete lesson |
| PUT | `/lessons/reorder` | ADMIN, TRAINER | Reorder lessons |

*Learners see only PUBLISHED lessons.

## Lesson Workflow

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/lessons/{id}/workflow/submit` | ADMIN, TRAINER | Submit for review |
| POST | `/lessons/{id}/workflow/approve` | ADMIN | Approve |
| POST | `/lessons/{id}/workflow/reject` | ADMIN | Reject |
| POST | `/lessons/{id}/workflow/resubmit` | ADMIN, TRAINER | Resubmit after rejection |
| POST | `/lessons/{id}/workflow/unpublish` | ADMIN | Unpublish |
| POST | `/lessons/{id}/workflow/republish` | ADMIN | Republish |

## Attachments

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/lessons/{id}/attachments/presign-upload` | ADMIN, TRAINER | Get S3 PUT URL |
| POST | `/lessons/{id}/attachments` | ADMIN, TRAINER | Register after upload |
| GET | `/lessons/{id}/attachments` | Any | List (with presigned GET URLs) |
| GET | `/lessons/{id}/attachments/{aid}` | Any | Get single attachment |
| DELETE | `/lessons/{id}/attachments/{aid}` | ADMIN, TRAINER | Delete |

## Video Upload

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/videos/upload-init` | ADMIN, TRAINER | Initiate upload |
| POST | `/videos/{id}/complete-upload` | ADMIN, TRAINER | Trigger conversion |
| GET | `/videos/{id}` | ADMIN, TRAINER | Get video metadata |
| GET | `/videos/by-lesson/{lessonId}` | ADMIN, TRAINER | Get video by lesson |
| GET | `/videos/{id}/conversion-status` | ADMIN, TRAINER | Poll conversion |
| POST | `/videos/{id}/retrigger-conversion` | ADMIN | Re-trigger failed conversion |
| DELETE | `/videos/{id}` | ADMIN | Delete video |

## Streaming (HLS)

| Method | Path | Role | Description |
|--------|------|------|-------------|
| GET | `/stream/lessons/{id}/manifest` | LEARNER* | Get master playlist URL + resume |
| GET | `/stream/lessons/{id}/hls/**` | LEARNER* | HLS proxy (m3u8 + .ts) |

*Enrollment validation on every request.

## Progress

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/lessons/{id}/progress` | LEARNER | Submit progress ping |
| GET | `/courses/{id}/progress` | LEARNER | Get course progress summary |

## Engagement

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/lessons/{id}/notes` | LEARNER | Create note |
| GET | `/lessons/{id}/notes` | LEARNER | List notes for lesson |
| GET | `/notes` | LEARNER | All learner notes |
| PUT | `/notes/{id}` | LEARNER | Update note |
| DELETE | `/notes/{id}` | LEARNER | Delete note |
| POST | `/lessons/{id}/bookmarks` | LEARNER | Create bookmark |
| GET | `/lessons/{id}/bookmarks` | LEARNER | List bookmarks |
| DELETE | `/bookmarks/{id}` | LEARNER | Delete bookmark |

## Admin

| Method | Path | Role | Description |
|--------|------|------|-------------|
| POST | `/admin/course-references` | ADMIN | Register course reference |
| PUT | `/admin/course-references/{id}/sync` | ADMIN | Sync course metadata |
| GET | `/admin/course-references` | ADMIN | List course references |
| GET | `/admin/outbox/summary` | ADMIN | Outbox status counts |
| GET | `/admin/outbox` | ADMIN | List outbox entries by status |
| POST | `/admin/outbox/{id}/replay` | ADMIN | Replay dead-letter entry |
