# Events notes

Same record as `seaandtea-frontend/docs/events-notes.md`.

Migration: `seaandtea-application/src/main/resources/db/changelog/014-events-experience.xml` and `015-event-hero-focus.xml`, included from `db.changelog-master.xml`. Liquibase applies them on startup. Changesets are `014-event-experience-columns`, `014-event-occurrence-columns`, `014-event-tags`, `014-event-interest`, `014-booking-event-occurrence`, and `015-event-hero-focus` (`hero_focus_x`, `hero_focus_y` on `events`).

Seed: `events.seed.enabled=true` and `events.seed.apply=true` runs `EventsSeedImporter`. Without `apply`, startup only logs the diff. A second apply should log `no changes`.

Tests, once Maven is on PATH:

```
mvn -pl seaandtea-application -am test -Dtest=EventsExperienceApiTest,ThingsToDoAdminApiTest,ThingsToDoPublicApiTest
```
