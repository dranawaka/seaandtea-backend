# Environment setup

The API uses one shared `application.yml`. Secrets and host-specific values come from environment variables.

## Local

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

`application-local.yml` points the app at an in-memory H2 database. Copy `env.local.example` when you need local overrides.

## Vercel

The API project is `seaandtea-api`. Production is `https://seaandtea-api.vercel.app`.

Vercel builds `Dockerfile` on each push to `main`. Set database, JWT, and mail values in the Vercel project environment. Do not commit those values.
