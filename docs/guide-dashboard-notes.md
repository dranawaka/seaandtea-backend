# Guide dashboard v2

Inspection notes for the agency and solo-guide dashboard. The frontend copy of this file is the one to read for product differences. This copy records how the API is actually built.

## Stack

- Java 17, Spring Boot 3.2.0, Maven multi-module, base package `com.seaandtea`.
- PostgreSQL. Hibernate `ddl-auto` is `none`. Liquibase owns the schema (`db/changelog/db.changelog-master.xml`). Liquibase is off unless `LIQUIBASE_ENABLED=true`, so a deploy does not apply new changesets until that flag is turned on.
- Latest changelog before this work is `008-remove-test-accounts.sql` (present in the working tree; not part of this feature). New changesets are `009` through `011`.
- IDs are `Long` identity. Timestamps are set in `@PrePersist` / `@PreUpdate`. Enums use `EnumType.STRING`.
- Tests are JUnit 5 and MockMvc on H2 with Liquibase disabled and `ddl-auto: create-drop`. There are no Testcontainers. The one-active-membership rule is a unique nullable `active_user_key` so H2 and PostgreSQL both enforce it. PostgreSQL also gets a partial unique index.

## Security

- `SecurityFilterChain` permits every request and relies on `@PreAuthorize`.
- JWT subject is the email. The only extra claim is `userId`. The role is loaded from the user row, not from the token. Claims are unchanged.
- Unknown routes are 404 (`NoResourceFoundException`). A bare `Exception` is still 500. New paths throw `ResourceNotFoundException` (404), `IllegalArgumentException` (400), `IllegalStateException` (409), or `AccessDeniedException` (403).

## Guide, booking, message, review

- The profile table is `guides` (`Guide`). It already has `company_name`, `address`, `public_phone`, `public_phone_secondary`, `public_email`, and `website`. `GuideProfileRequest` does not write those fields. `PUT /guides/my-profile/public-contact` does.
- `GET /guides/dashboard` sums `totalAmount` of every booking that is not `CANCELLED`, including pending. That field stays. New fields are additive.
- `POST /auth/register` always creates role `USER` and ignores `userType`. Becoming a guide is `POST /guides/upgrade`. There was no onboarding-fee column. `listing_fee` is new. A verified guide with no fee row is treated as legacy-paid.
- `GET /guides/{id}` used to return pending profiles to anyone. It is now 404 unless the guide is verified, or the caller is the owner, an admin, or an owner/manager of the same agency.
- A booking is created as `PENDING` / payment `PENDING`. The guide is copied from the tour. Stripe `markPaid` still sets status `CONFIRMED` and payment `PAID`. A guide or agency confirm sets status only. Off-site mark-as-paid sets payment status only. Nothing used to set `COMPLETED`. `POST /bookings/{id}/complete` does.
- `GET /tours/{id}/availability` counts people on `PENDING` and `CONFIRMED`. A block on the lead guide's day returns 0 spots.
- Messages are grouped by user pair. `booking_id` is optional. `agency_id` is a nullable column. There is no mail sender in Java (the mail starter is on the classpath and unused), so invite links are returned to the UI and are not emailed.
- One review per booking is enforced in `ReviewService`, and the booking must be `COMPLETED`. There is no database unique constraint on `reviews.booking_id`.
- Uploads go to Cloudinary. Licence and agency documents use authenticated assets. The stored value is the Cloudinary public id, not a public URL. Admins get a signed URL of at most five minutes. Logos and covers stay public.
- No `@Scheduled` jobs existed. `AgencyExpiryJob` expires invites and documents. `@EnableScheduling` is on the application.
- `GET /cart` for a guide is allowed by security. It returned 500 when the guide had no cart, because the read-only get method tried to insert one. It now returns 200 with an empty cart when there is no cart, and the existing rows when there is a cart.

## Not fixed

- `PUT /users/role` has no `@PreAuthorize`.
- Security response headers, sitemap dates, and Swagger exposure are unchanged.
- Payments stay off unless Stripe is configured with a real key. The ledger is not a payout balance.
