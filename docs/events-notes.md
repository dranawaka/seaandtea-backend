# Events notes

Same record as `seaandtea-frontend/docs/events-notes.md`.

Migration: `seaandtea-application/src/main/resources/db/changelog/014-events-experience.xml`, included from `db.changelog-master.xml`. Liquibase applies it on startup. Changesets are `014-event-experience-columns`, `014-event-occurrence-columns`, `014-event-tags`, `014-event-interest`, and `014-booking-event-occurrence`.

Seed: `events.seed.enabled=true` and `events.seed.apply=true` runs `EventsSeedImporter`. Without `apply`, startup only logs the diff. A second apply should log `no changes`.

Tests, once Maven is on PATH:

```
mvn -pl seaandtea-application -am test -Dtest=EventsExperienceApiTest,ThingsToDoAdminApiTest,ThingsToDoPublicApiTest
```
