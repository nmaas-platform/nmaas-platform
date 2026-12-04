# NMAAS Platform — Environment Variables Reference

This document describes all environment variables used to configure the NMAAS Platform.
Each variable is resolved in the `application*.properties` files and maps to a Spring
property (e.g. `PLATFORM_PORT` → `server.port`).

## How configuration works

- **`ENVIRONMENT`** selects the active Spring profile(s): `local`, `prod`, `oidc`
  (comma-separated combinations are allowed, e.g. `prod,oidc`).
  - `local` — H2 file database (`~/nmaas`), Flyway disabled, API docs enabled, runs outside the Kubernetes cluster
  - `prod` — PostgreSQL database with Flyway migrations, runs inside the Kubernetes cluster
  - `oidc` — enables the OIDC/SSO login client (Keycloak)
- **Precedence** (highest first): environment variables → profile-specific properties
  (`application-<profile>.properties`) → base `application.properties`.
- Variables marked as *required* have **no default** and must always be provided
  (the application fails to start otherwise).
- `portal.config.*` values are **seeded into the database only on fresh databases**;
  afterwards they can be changed at runtime from the admin panel
  (Portal Configuration → `PUT /api/v1/configuration`) without a restart.

---

## General Platform

| Variable | Description | Default |
|---|---|---|
| `ENVIRONMENT` | Active Spring profile(s): `local`, `prod`, `oidc` (comma-separated) | `remote` |
| `PLATFORM_PORT` | HTTP port of the platform | `9000` |
| `PORTAL_HOST` | Public address of the web portal (frontend); used when building links, e.g. in e-mails | `http://localhost:4200` |
| `PLATFORM_API_VERSION` | API version segment used in the URL path | `v1` |
| `PLATFORM_BASEURL` | Base URL of this platform instance; used for GitLab webhooks | `http://localhost:9000` |
| `ADMIN_PASSWORD` | Password of the initial admin account (fresh databases only) | `admin` |
| `ADMIN_EMAIL` | E-mail of the initial admin account; also the recipient of app instance failure notifications | `admin@nmaas.eu` |
| `PLATFORM_API_DOCS_ENABLED` | Expose OpenAPI specification and Swagger UI (`/api-docs/...`) | `false` (always `true` in the `local` profile) |
| `METRICS_ENABLED` | Enable platform metrics collection | `true` |

---

## AI Chat Assistant

The assistant consists of three independent building blocks:

1. **Feature switch** — `PORTAL_CHAT_ENABLED` turns the whole chat feature on or off.
2. **Platform fallback model** — `SPRING_AI_MODEL_CHAT` selects the provider of the
   platform-operated model used when a user has no personal model configured.
3. **Tools (MCP)** — an MCP server connection providing the assistant with platform tools.

Users can always configure their own (**BYO**) models in the assistant settings,
regardless of the platform model settings. BYO credentials are encrypted at rest
with `SECURITY_PBKDF2_SECRET`.

### Feature switch

| Variable | Description | Default |
|---|---|---|
| `PORTAL_CHAT_ENABLED` | Enable/disable the chat feature entirely. When disabled, all chat endpoints return `404` and the portal hides the chat button. Seeded on fresh databases; changeable at runtime from the admin panel. | `true` |

### Platform fallback model

| Variable | Description | Default |
|---|---|---|
| `SPRING_AI_MODEL_CHAT` | Platform model provider — see the value table below | `none` |

| Value | Behaviour |
|---|---|
| `none` | No platform model — users must configure their own (BYO) models |
| `ollama` | Platform model served through an Ollama-compatible API |
| `openai` | Platform model served through an OpenAI-compatible API |

**Ollama-compatible endpoint** (used when `SPRING_AI_MODEL_CHAT=ollama`):

| Variable | Description | Default |
|---|---|---|
| `OLLAMA_BASE_URL` | Base URL of the Ollama-compatible endpoint (Ollama, OpenWebUI `/ollama`, ...) | `http://localhost:11434` |
| `OPENWEBUI_API_KEY` | Bearer token for the endpoint (e.g. an OpenWebUI API key); leave empty for a plain local Ollama | *(empty)* |
| `OLLAMA_MODEL` | Model name of the platform model | `qwen3.8:27b` |

**OpenAI-compatible endpoint** (used when `SPRING_AI_MODEL_CHAT=openai`):

| Variable | Description | Default |
|---|---|---|
| `OPENAI_BASE_URL` | Base URL of the OpenAI-compatible endpoint (OpenAI, OpenWebUI, vLLM, LM Studio, ...); a missing `/v1` suffix is appended automatically | `https://api.openai.com/v1` |
| `OPENAI_API_KEY` | API key; leave empty for keyless local endpoints (vLLM, LM Studio, ...) | *(empty)* |
| `OPENAI_MODEL` | Model name of the platform model | `gpt-4o-mini` |
| `OPENAI_SKIP_TLS_VERIFICATION` | Skip TLS certificate verification (endpoints with self-signed certificates) | `false` |

> **Note:** the selected platform model endpoint (Ollama or OpenAI-compatible) is also
> included in the internal platform monitoring (with e-mail notifications on failures);
> with `SPRING_AI_MODEL_CHAT=none` no model endpoint is monitored.

### Tools (MCP server)

| Variable | Description | Default |
|---|---|---|
| `MCP_CLIENT_ENABLED` | Connect to the MCP server and expose its tools in the chat | `false` |
| `MCP_SERVER_URL` | URL of the MCP server (streamable HTTP transport) | `http://localhost:9001` |

> **Note:** the MCP client connects eagerly at startup — when `MCP_CLIENT_ENABLED=true`,
> the MCP server must already be running and reachable, otherwise the platform fails to start.
> Usage of the platform-operated model is additionally subject to a daily token limit per user.
> When enabled, the MCP server is also included in the internal platform monitoring
> (with e-mail notifications on failures); when disabled, it is not monitored.

### Common setups

```bash
# 1. BYO only (default) — no platform model, no credentials needed
SPRING_AI_MODEL_CHAT=none

# 2. Platform model through OpenWebUI (Ollama-compatible API)
SPRING_AI_MODEL_CHAT=ollama
OLLAMA_BASE_URL=https://openwebui.example.com/ollama
OPENWEBUI_API_KEY=sk-...
OLLAMA_MODEL=qwen3.8:27b

# 3. Platform model through an OpenAI-compatible API
SPRING_AI_MODEL_CHAT=openai
OPENAI_BASE_URL=https://api.openai.com/v1
OPENAI_API_KEY=sk-...
OPENAI_MODEL=gpt-4o-mini

# Tools (optional, for any of the above)
MCP_CLIENT_ENABLED=true
MCP_SERVER_URL=http://mcp-server:9001
```

---

## Database (`prod` profile)

All variables below are **required** when running with the `prod` profile.

| Variable | Description | Default |
|---|---|---|
| `POSTGRESQL_HOST` | PostgreSQL host | — *(required)* |
| `POSTGRESQL_PORT` | PostgreSQL port | — *(required)* |
| `POSTGRESQL_DBNAME` | Database name | — *(required)* |
| `POSTGRESQL_USERNAME` | Database user | — *(required)* |
| `POSTGRESQL_PASSWORD` | Database password | — *(required)* |

---

## E-mail (SMTP)

| Variable | Description | Default |
|---|---|---|
| `SMTP_HOST` | SMTP server hostname; also passed to deployed application instances | `nmaas-postfix` |
| `SMTP_PORT` | SMTP server port; also passed to deployed application instances | `587` |
| `SMTP_LOGIN` | SMTP username | `default` |
| `SMTP_PASSWORD` | SMTP password | `default` |
| `SMTP_FROM` | From-address used for platform notifications | `no-reply@nmaas.eu` |
| `SMTP_FROM_DEFAULT_DOMAIN` | Default sender domain for deployed application instances | `nmaas.eu` |
| `USE_LOGIN_PASSWORD` | Enable SMTP authentication | `true` |
| `USE_STARTTLS` | Enable (and require) STARTTLS | `true` |

---

## Security

| Variable | Description | Default |
|---|---|---|
| `JWT_SIGNING_KEY` | Signing key for authentication tokens — **change in production** | *(development key)* |
| `JWT_RESET_KEY` | Signing key for password-reset tokens — **change in production** | *(development key)* |
| `CAPTCHA_SECRET` | Secret used for captcha verification | `not_provided` |
| `SECURITY_PBKDF2_SECRET` | Secret used to encrypt stored user LLM credentials (BYO models) | `nmaasplatformgn5` |
| `SECURITY_PBKDF2_ALGORITHM` | Encryption algorithm for stored credentials | `AES/GCM/NoPadding` |

---

## SSO / OIDC (`oidc` profile)

| Variable | Description | Default |
|---|---|---|
| `OIDC_ISSUER_URI` | Issuer URI of the OIDC provider (e.g. a Keycloak realm) | `http://localhost:8080/realms/geant` |
| `OIDC_CLIENT_ID` | OAuth2 client ID registered at the provider | `nmaas-oidc` |
| `OIDC_CLIENT_SECRET` | OAuth2 client secret | *(development secret)* |
| `OIDC_USER_LINKING` | Automatically link OIDC identities to local accounts with matching e-mail (`prod` profile) | `true` |

---

## Portal Configuration

Values seeded into the database **on fresh databases only**; afterwards changeable
at runtime from the admin panel (except `PORTAL_CHAT_ENABLED`, documented in the
[AI Chat Assistant](#ai-chat-assistant) section).

| Variable | Description | Default |
|---|---|---|
| `PORTAL_MAINTENANCE_FLAG` | Show the maintenance banner in the portal | `false` |
| `PORTAL_SSO_ALLOWED_FLAG` | Show the SSO login option in the portal | `false` |
| `PORTAL_DEFAULT_LANG` | Default portal language (`en`, `pl`, `de`, `fr`) | `en` |
| `PORTAL_TEST_INSTANCE_FLAG` | Mark the deployment as a test instance | `false` |
| `PORTAL_SEND_FAILURE_NOTIF_FLAG` | Send e-mail notifications when an application instance fails | `false` |
| `PORTAL_DOMAIN_REGISTRATION_SELECTOR` | Show the domain registration selector during sign-up | `true` |
| `PORTAL_ENABLE_CUSTOM_LANDING_PAGE` | Enable the custom landing page (content configured through `PORTAL_LANDING_PAGE_CONTENT`) | `false` |
| `PORTAL_ENABLE_CUSTOM_ABOUT_PAGE` | Enable the custom about page (content configured through `PORTAL_ABOUT_PAGE_CONTENT`) | `false` |

---

## Kubernetes

| Variable | Description | Default |
|---|---|---|
| `K8S_INGRESS_CONTROLLER_INGRESS_CLASS` | Ingress class of the NGINX ingress controller | `nginx` |
| `K8S_INGRESS_CONTROLLER_PUBLIC_INGRESS_CLASS` | Ingress class used for public access | `public` |
| `K8S_INGRESS_CONTROLLER_EXTERNAL_SERVICE_DOMAIN` | External domain of the ingress controller service | `nmaas.test.net` |
| `K8S_INGRESS_CONTROLLER_PUBLIC_SERVICE_DOMAIN` | Public domain of the ingress controller service | `public.nmaas.test.net` |
| `K8S_INGRESS_CONTROLLER_TLS_SUPPORTED` | TLS support for ingress resources | `true` |
| `K8S_INGRESS_CONTROLLER_PER_DOMAIN` | Create a dedicated ingress per domain | `true` |
| `K8S_INGRESS_CERTIFICATE_CONFIG_OPTION` | Certificate handling option for ingress resources | `USE_LETSENCRYPT` |
| `K8S_INGRESS_CERTIFICATE_ISSUER_OR_WILDCARD_NAME` | Certificate issuer or wildcard name | `nmaas-issuer` |
| `K8S_DEPLOYMENT_NAMESPACE_CONFIG_OPTION` | Namespace handling option for deployments | `USE_DOMAIN_NAMESPACE` |
| `K8S_DEPLOYMENT_DEFAULT_NAMESPACE` | Default namespace for deployments | `default` |
| `K8S_DEPLOYMENT_DEFAULT_STORAGE_CLASS` | Default storage class for deployments | `storageClass` |

---

## Helm

| Variable | Description | Default |
|---|---|---|
| `HELM_UPDATE_ASYNC_ENABLED` | Run Helm updates asynchronously | `true` |
| `HELM_UPDATE_ASYNC_CRON` | Cron schedule for asynchronous Helm updates | `0 0 * * * ?` |
| `HELM_REPOSITORY` | Name of the Helm repository used for deployments | `nmaas-test` |
| `HELM_ENABLETLS` | TLS for the Helm connection | `false` |
| `HELM_VERSION` | Major Helm version (`v2` or `v3`) | `v3` |

---

## GitLab

| Variable | Description | Default |
|---|---|---|
| `GITLAB_API_URL` | Base URL of the GitLab API | `http://nmaas-gitlab-unicorn:8080` |
| `GITLAB_TOKEN` | GitLab API token | `test_gitlab_token` |
| `GITLAB_SHARED_INSTANCE` | Use a shared GitLab instance for all domains | `false` |
| `GITLAB_TOP_LEVEL_GROUP_NAME` | Top-level GitLab group for application repositories | `nmaas` |

---

## Deployment & Scheduling

| Variable | Description | Default |
|---|---|---|
| `DEPLOYMENT_CHECK_INTERVAL` | Interval (seconds) between application deployment status checks | `10` |
| `DEPLOYMENT_CHECK_TIMEOUT` | Maximum application deployment duration (minutes) | `120` |
| `APP_UPGRADE_CRON` | Cron schedule for application upgrades | `0 */5 * * * ?` |
| `APP_UPGRADE_SUMMARY_CRON` | Cron schedule for upgrade summaries | `0 0 * * * ?` |
| `APP_UPGRADE_SUMMARY_INTERVAL` | Interval (hours) covered by upgrade summaries | `24` |
| `NAMESPACE_CREATION_ENABLED` | Create a Kubernetes namespace upon domain creation | `false` |
| `MULTI_INSTANCE_DEPLOYMENT` | Enable multi-instance deployment mode | `false` |
