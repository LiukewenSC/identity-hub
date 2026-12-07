# Proposal

## Why

The project already has a complete `authentication_plugin_instance` data model and auto-discovered authentication plugins, but there is no supported way to configure instances except editing seed SQL and restarting. Adding, changing, disabling, or removing an OIDC/password source is therefore a developer-only operation, and the plugin SPI exposes no configuration metadata that a generic admin UI could render.

This change turns configured authentication sources into an operable capability: an admin API and a schema-driven admin page in the main module, while keeping public login behavior and plugin boundaries unchanged.

## What Changes

- Add an authentication-source management capability in the main module under `com.cu.sso.server.admin.authentication`: list (including disabled), create, update, enable/disable, and hard delete.
- Add plugin self-description: each configurable plugin ships `schema.json` at `META-INF/authentication-plugin/{pluginId}/schema.json`; `AuthenticationPlugin` gains a default `configSchemaLocation()`; the host loads, validates, caches, and exposes the schema through the admin plugin catalog.
- Add a schema-driven admin UI at `/frontend/admin/` that renders fixed host fields plus plugin-declared fields. No host code may hardcode OIDC/SAML-specific form fields.
- Make secrets write-only: admin detail returns only `configured` state for secret fields; raw `auth_plugin_attributes` is never returned by any API.
- Protect `/api/admin/**` with a static `X-Admin-Token` from `IDENTITY_HUB_ADMIN_TOKEN`; management is disabled when the token is unset. Admin requests are exempt from the cookie-based CSRF filter because the token is an explicit header.
- Change deletion to hard delete with a one-time seed marker (`seed_state`), so deleting a seeded instance is not undone by `data.sql` on the next startup.
- Clarify the published instance contract: the "never return attributes in response bodies" rule applies to public authentication surfaces; admin surfaces may return a schema-derived view with non-secret values and secret `configured` flags. Public login responses remain unchanged.

## Capabilities

### New Capabilities

- `authentication-source-management`: admin catalog, create, list, detail, update, enable/disable, delete, schema-driven configuration, write-only secrets, admin token protection, and one-time seed behavior.

### Modified Capabilities

- `authentication-plugin-spi`: add the optional plugin configuration-schema self-description contract and its discovery/validation rules.
- `authentication-plugin-instance`: narrow the attributes-exposure rule from "all response bodies" to public surfaces, and define the admin field view and write-only secret boundary.

## Impact

- `sso-server`: new `admin.authentication` package (controller, service, DTOs, schema catalog/validator), `AdminTokenFilter`, `AppProperties.adminToken`, `WebMvcConfig` admin route, repository CRUD methods, `seed_state` schema and seed guard.
- `authentication-plugin-core`: one backward-compatible default method on `AuthenticationPlugin`; no new dependencies.
- `authentication-plugin-oidc` and `authentication-plugin-password`: add `schema.json` resources.
- Database: new `seed_state` table; no column changes to `authentication_plugin_instance`.
- Frontend: new admin Vite entry under `frontend/admin/`, built to `static/frontend/admin/`; the login app and its build stay unchanged.
- Configuration: `login-demo.admin-token` / `IDENTITY_HUB_ADMIN_TOKEN`.
- Tests: schema validation and secret-merge unit tests, admin API and token-filter integration tests, repository CRUD and seed-guard tests, architecture test that the admin service is plugin-agnostic, and manual verification on port 9002 with a separate SQLite file.
