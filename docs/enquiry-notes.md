# Enquiries and in-site chat

Sea & Tea stays a connection platform. An enquiry is a chat thread. The site does not take, hold, or refund money. Phone, WhatsApp, and e-mail of a guide or agency are not returned while `contact.reveal` is `OFF`. Mail delivery is off until a provider is chosen.

These notes answer the inspection in the build prompt and record where the code differs from it. The frontend copy of this file lists the UI consumers.

## 1. Deployment and scheduling

The API is a long-running container. `Dockerfile` and `Dockerfile.vercel` build `seaandtea-application` on JRE 17 and listen on port 8080. Production is the Vercel project `seaandtea-api` (`https://seaandtea-api.vercel.app`), documented in `README.md` and `docs/ENVIRONMENT_SETUP.md`. There is no `vercel.json` in this repo and no `.github/workflows` directory.

`SeaAndTeaApplication` has `@EnableScheduling`. The only job today is `AgencyExpiryJob` (`cron = "0 15 3 * * *"`), so a running container can run timers. Do not treat that as the only caller. Status and chat are correct without a job. E-mail and retention run from `POST /internal/jobs/sweep` and from the same service method on a schedule.

Vercel Cron on Hobby is once a day, within about an hour. GitHub Actions `schedule` is the other option. Whether this runtime can hold a response open for SSE was not measured. Phase 2 should check that before choosing SSE. WebSockets are not used.

### Sweeper schedule example

Do not commit a workflow that contains the secret. Store it as a repository secret named `ENQUIRIES_SWEEPER_SECRET` and call:

```yaml
name: enquiry-sweeper
on:
  schedule:
    - cron: "*/15 * * * *"
  workflow_dispatch:
jobs:
  sweep:
    runs-on: ubuntu-latest
    steps:
      - run: |
          curl -fsS -X POST \
            -H "X-Job-Secret: ${{ secrets.ENQUIRIES_SWEEPER_SECRET }}" \
            https://seaandtea-api.vercel.app/api/v1/internal/jobs/sweep
```

Message e-mails are timely only when this runs every 5–15 minutes. A daily schedule sends them daily. With `NoopMailSender` every outbox row is `SKIPPED` and nothing is delivered.

## 2. Booking model

- Entity: `seaandtea-domain/.../entity/Booking.java`, table `bookings`.
- Repository: `BookingRepository`.
- Tourist API: `seaandtea-tour/.../controller/BookingController.java`, `BookingService`.
- Provider API: `seaandtea-agency/.../GuideAgencyController.java`, `GuideDeskService`.
- `BookingStatus` is `@Enumerated(EnumType.STRING)`. There is no database check constraint. Values before this work: `PENDING`, `CONFIRMED`, `DECLINED`, `CANCELLED`, `COMPLETED`. `REPLIED` is added. `DECLINED` stays readable and is shown as "Not proceeding". New closures write `CANCELLED`, not `DECLINED`.
- `PUT /bookings/{id}` does not exist. It is not added. `POST /bookings/{id}/cancel` is allowed for `USER`, `GUIDE`, or `ADMIN` at the security annotation, and the service only cancels a booking owned by that tourist (otherwise 404). The body stays optional.
- Provider paths that already exist: `GET /bookings/{id}/manage`, `POST .../confirm`, `POST .../decline`, `POST .../complete`, `POST .../mark-paid`, `POST .../assign`.
- `touristEmail` is always on the tourist `BookingResponse`. Provider maps include it only when `bookings.provider-sees-traveller-contact` is true (default false) and the status is `CONFIRMED`. Admin list uses `BookingResponse`, so admins still see the traveller e-mail.

## 3. Guide dashboard integration

Present and reused:

- `booking_split` (`011-commission-ledger.xml`, `BookingSplit`, `SplitRecorder`).
- `AgencyAccessService`, `GET /me/context`.
- Assignment columns on `bookings` and `POST /bookings/{id}/assign` (agency owner or manager, permission `agency.assign`).
- `audit_event` (`009-agency-core.xml`). Booking confirm does not write it today. Enquiry overrides and reported-thread reads do.
- `bookings.provider-sees-traveller-contact: false` in `application.yml`.
- `agencies.enabled` is in `application.yml` and is not read by Java.
- Guide public contact: `PUT /guides/my-profile/public-contact` stores `publicPhone`, `publicPhoneSecondary`, `publicEmail`, `website`, `address`, `companyName`. There is no `publicWhatsapp` on `Guide`.
- `Agency` stores `publicPhone`, `publicEmail`, `publicWhatsapp`, and `website`. `publicWhatsapp` is not mapped on update and is not added. It is never returned.

There is no `ledger.enabled`. This work adds it, default off. Mark-arranged and the `confirm` alias do not write `booking_split`. The Stripe paid path still calls `SplitRecorder`, and that path does not run while `payments.mode` is `OFFSITE`.

## 4. Existing messaging

- Entity: `Message`, table `messages`.
- Created in `001-schema.xml` (`001-messages`): `id`, `created_at`, `is_read`, `message VARCHAR(255)`, `booking_id`, `receiver_id`, `sender_id`. No foreign keys in Liquibase.
- `010-message-agency` adds `agency_id` and `handled_by_user_id`. `handled_by_user_id` is never set. Index: `idx_message_agency_receiver (agency_id, receiver_id)`.
- The DTO allows 5000 characters. The column is `VARCHAR(255)`. This work widens `message` to `TEXT`. New thread messages are capped at 2000. Legacy `POST /messages` stays at 5000.
- There is no conversation table. Partners are grouped by native SQL in `MessageRepository.findConversationPartnerIdsAndLastMessageAt`.
- Controller: `MessageController` under `/api/v1/messages`. All methods require an authenticated user and do not check role. Any user can message any other user by `receiverId`. `bookingId` is an existence check only.
- `ConversationResponse` fields before this work: `partnerId`, `partnerName`, `partnerEmail`, `partnerRole`, `lastMessagePreview`, `lastMessageAt`, `unreadCount`, `agencyId`. `partnerEmail` is `partner.getEmail()` in `MessageService.getConversations`. It is removed. `agencyId` stays.
- `GET /agencies/{id}/conversations` returns a flat list of `{id, message, createdAt, senderId, senderFirstName, receiverId}`. It stays, deprecated.
- Sending with `agencyId` and no `receiverId` delivers to the first active owner.
- Row count was not read from production. The backfill is batched. Pairs where neither user has role `USER` use the lower id as the traveller side and `provider_user_id` when there is no guide profile.

## 5. Reviews

`POST /reviews` loads the booking with status `COMPLETED` and the caller as tourist, then rejects a second review for that booking. This work extends the gate: traveller, status `CONFIRMED` or `COMPLETED`, not `DISPUTED`, trip date reached, within 90 days, not spam. Legacy `COMPLETED` rows stay reviewable. Registration does not verify e-mail (`AuthService.register` issues a JWT and leaves `isVerified` false).

## 6. Tours

`Tour` stores `maxGroupSize`, `pricePerPerson`, `instantBooking`, `securePayment`, `languages`, `cancellationPolicy`. There is no `pickupAvailable` column. `TourService.offersPickup` scans meeting point and included text. `instantBooking` is stored and is ignored when a booking is created (always `PENDING`). Availability is `GET /tours/{id}/availability`: pending and confirmed headcount against `maxGroupSize`, minus guide availability blocks, max 92 days.

## 7. Payments

`PaymentController` and `PaymentService` implement Stripe intent, confirm, and webhook. `BookingService.markPaid` sets `CONFIRMED` and `PAID` and records a split. Guide `markPaid` sets `paymentStatus` only. Config keys: `STRIPE_SECRET_KEY`, `STRIPE_PUBLISHABLE_KEY`, `STRIPE_WEBHOOK_SECRET` (`stripe.*` in `application.yml`). Dummy keys are rejected by `ensureStripeConfigured`.

`payments.mode` defaults to `OFFSITE`. `OffsiteProvider` is the active `PaymentProvider`. `StripeProvider` wraps the existing service and is registered only when `payments.mode=STRIPE`. `GET /payments/config` returns `{mode}` and no key. Intent and confirm return 409 `SITE_PAYMENTS_DISABLED`. The webhook returns 404 while off-site. The Stripe classes stay in the tree.

## 8. Mail and uploads

`spring-boot-starter-mail` and SMTP settings (`MAIL_USERNAME`, `MAIL_PASSWORD`) exist. No production class sends mail. This work does not wire that SMTP account. `NoopMailSender` marks outbox rows `SKIPPED` with reason `NO_PROVIDER`.

Choose later, do not pick here: Resend, Postmark, or Amazon SES, with SPF, DKIM, and DMARC on `seaandtea.com`.

Uploads: `FileUploadController` at `/api/v1/upload`, Cloudinary via `FileUploadService`, including private assets. Attachments are Phase 2 and are not built.

## 9. Liquibase

Master: `seaandtea-application/src/main/resources/db/changelog/db.changelog-master.xml`. Numbered files `001` through `012`. `spring.liquibase.enabled` is `${LIQUIBASE_ENABLED:false}`. `spring.jpa.hibernate.ddl-auto` is `none`. Enquiry changes are `013-enquiries.xml`. Apply once with `LIQUIBASE_ENABLED=true`. Hibernate will not create these columns.

## 10. Security

`SecurityConfig` uses `anyRequest().permitAll()`. Real checks are `@PreAuthorize`. CORS allows localhost, seaandtea.com, `*.vercel.app`, and `*.onrender.com`. There is no API-wide rate limiter (agency invites cap themselves at 20 per day). Client IP for traffic uses `x-vercel-ip-country` and `x-vercel-ip-city`. Forwarded headers use `server.forward-headers-strategy: framework`. Rate limits for chat are rows in the database, not an in-memory map.

The sweeper filter returns 404 unless `X-Job-Secret` or `Authorization: Bearer` matches `enquiries.sweeper.secret`, compared in constant time. The secret is not logged.

## 11. mark-paid consumers

- `GuideAgencyController` `POST /bookings/{id}/mark-paid` → `GuideDeskService.markPaid` (payment flag only).
- `PaymentService` → `BookingService.markPaid` (status confirmed, payment paid, split).
- Frontend `markBookingPaid` in `api.js` has no UI caller.

After the UI is confirmed not to call it, the guide endpoint returns 410 `FEATURE_REMOVED`.

## 12. Frontend consumers

Recorded in the frontend `docs/enquiry-notes.md`. Legacy message functions stay exported. The new UI uses `/threads`.

## Differences from the prompt

- Table names are `bookings` and `messages`.
- `PUT /bookings/{id}` is absent and stays absent.
- `messages.message` is widened from `VARCHAR(255)` to `TEXT`.
- `DECLINED` exists. New not-proceeding rows use `CANCELLED`.
- `ConversationResponse.agencyId` already exists and stays.
- Stripe is a real integration, wrapped, not a stub that was never called.
- `@Scheduled` already runs, and the sweeper is also an HTTP endpoint.
- `Agency.publicWhatsapp` exists in the table and is never returned.
- `getConversationApi` on the frontend is `getConversationMessagesApi`.

## Phase 3 mapping (not built)

`payment_arrangement=DIRECT` bookings stay valid forever. `CONFIRMED` means Arranged now and Confirmed later. When on-site payment is approved, `payment_arrangement=ON_SITE` bookings go `REPLIED` → `AWAITING_PAYMENT` → `CONFIRMED` with `payment_status=PAID`. The chat thread stays the only channel and later gains payment system messages. Reserved nullable columns: `agreed_total`, `agreed_currency`, `payment_provider`, `payment_reference`. No payment tables or UI are added in this work.

## Defaults waiting on the owner

- Mail provider and sender address. Until then nothing is sent.
- Scheduler cadence if the container schedule is not enough. The example above is every 15 minutes.
- Label stays `Arranged`.
- The seven existing bookings stay as `origin=LEGACY`. They are not deleted.
- Chat privacy: staff read a thread only through a report. Retention is 24 months.
- Agency default routing is `UNASSIGNED`.
- Attachments stay in Phase 2.
- `contact.reveal` stays `OFF`. `website` stays public.

## Environment variable names

`ENQUIRIES_SWEEPER_SECRET` (property `enquiries.sweeper.secret`), `PAYMENTS_MODE` (property `payments.mode`), `ENQUIRIES_ENABLED`, `LEDGER_ENABLED`, `LIQUIBASE_ENABLED`. Do not put values in this file.

## Not touched

Shop cart, unrelated bugs, `agencies.enabled` still unread, restaurant phone numbers on things-to-do pages, the guide's own account phone on the private profile.
