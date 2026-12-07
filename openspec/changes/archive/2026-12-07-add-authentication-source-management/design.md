# Design

## Context

See `proposal.md` for motivation and the delta specs for the behavior contract. Constraints that shape the approach:

- `authentication_plugin_instance` already stores the full instance model. `findAll()` is public-login-only (`enabled = 1`, ordered by `display_order`) and must not change.
- The plugin registry is an in-memory index built from Spring beans. Plugins are discovered through their own auto-configuration; the main module only adds dependencies.
- `authentication-plugin-core` has no Jackson or Spring dependency. Plugins may have their own libraries.
- The public login API is stable. The admin API is new and must not alter public responses.
- There is no admin identity/role system. The chosen boundary is a static token.
- `data.sql` runs on every startup with `INSERT OR IGNORE`, so hard-deleted seed rows are currently re-created.
- The frontend is a Vue 3 + Vite login app with no UI library; its build output is `static/frontend/login/`.
- The project is single-tenant today; `authentication_plugin_instance` has no tenant column.

## Goals / Non-Goals

**Goals:**

- Admin API and UI for auth source list/create/detail/update/enable/disable/delete.
- Plugin-declared config schema loaded from plugin resources; host renders and validates generically.
- Write-only secrets; no raw attributes in responses or logs.
- Hard delete with a one-time seed marker.
- Keep the public login contract and responses unchanged.
- A test path on port 9002 with a separate SQLite file.

**Non-Goals:**

- Multi-tenancy / tenant column.
- Admin identity, roles, or per-admin audit (static token only).
- Secret encryption at rest or an external secret manager.
- Remote "test connection" / OIDC discovery validation.
- Schema v2 features: groups, conditional visibility, i18n, custom widgets.
- OAuth application management.
- Editing instance ID or plugin ID after creation.
- Changing public login routes, response shapes, or plugin authentication behavior.

## Decisions

### D1: Plugin config schema as a JSON resource, discovered through a default contract method

Each plugin ships:

```text
META-INF/authentication-plugin/{pluginId}/schema.json
```

`AuthenticationPlugin` gains a backward-compatible default method:

```java
default String configSchemaLocation() {
    return "META-INF/authentication-plugin/"
            + authenticationPluginId() + "/schema.json";
}
```

The host loads the resource with `new ClassPathResource(location, plugin.getClass().getClassLoader())`, parses it with Jackson 3, validates it, and caches the result in a `PluginConfigSchemaCatalog`.

Why:

- Core stays dependency-free; no JSON/Jackson types in the SPI.
- JSON is editable by plugin authors without recompiling host code.
- The plugin classloader works in Spring Boot executable JARs; `classpath*:` scanning of nested JARs is unreliable.
- The default path keeps plugin modules nearly boilerplate-free; an override is possible for unusual packaging.

Alternatives:

- Java descriptor method (`configFields()`): type-safe but couples schema changes to plugin code and core releases.
- Global classpath scan: fragile in fat JARs and slower at startup.
- Schema in host config: breaks the "new plugin only adds a dependency" rule.

### D2: Lightweight schema format, not JSON Schema

Top-level fields:

```json
{
  "schemaVersion": 1,
  "pluginId": "system_plugin_oidc",
  "title": "OIDC 配置",
  "description": "OpenID Connect 认证源参数",
  "fields": []
}
```

Supported field types (v1):

| Type | Control | Value |
|---|---|---|
| `text` | single-line input | string |
| `textarea` | textarea | string |
| `url` | URL input | string |
| `number` | number input | number |
| `boolean` | checkbox/switch | boolean |
| `select` | select | string |
| `multiselect` | checkbox group | string[] |
| `string-list` | tag/list input | string[] |

Field properties: `key`, `label`, `type`, `required`, `secret`, `default`, `placeholder`, `help`, `options`, `min`, `max`, `minLength`, `maxLength`, `pattern`, `itemPlaceholder`.

Validation rules:

- `schemaVersion` must be 1.
- `pluginId` must equal the plugin's ID.
- `key` unique and matches `^[a-zA-Z][a-zA-Z0-9_]*$`.
- `label` non-empty; `type` in the supported set.
- `select`/`multiselect` require `options` (`[{value,label}]`).
- `default` must match the type; `secret: true` must not have a default.
- Unknown properties are rejected in v1 to catch typos.
- Invalid/missing schema marks the plugin `MISSING`/`INVALID`; login still works, and the admin UI marks the plugin's configuration as unavailable instead of returning raw attributes.

Why:

- The existing frontend has no JSON Schema renderer or UI library; a small custom format is less code and easier to control.
- Standard JSON Schema still needs a UI schema for widgets, so it would not remove the renderer work.
- The v1 type set covers OIDC and password; `textarea`/`select` leave room for SAML.

Alternatives:

- JSON Schema + `uiSchema`: more standard, but heavier dependencies and more surface area.
- Free-form JSON editor only: minimal, but poor UX and no field-level secret handling.

### D3: Host fields are fixed; only plugin-private fields are schema-driven

Host-owned fields rendered by the admin page:

- `authenticationPluginInstanceId` — create once, immutable, pattern `^[a-z0-9][a-z0-9_-]{1,63}$`, prefilled from the name slug.
- `authenticationPluginId` — create once, immutable, must be a loaded plugin.
- `name` — required.
- `securityLevel` — non-negative integer, default 5; no upper bound in v1.
- `displayOrder` — integer, default 0.
- `enabled` — create default true; updated through the dedicated toggle endpoint.
- `userFieldMapping` — `username`, `uuid`, `email`, or `phone`; default `username` (matches `LocalUserResolver`).

The create/update request uses `configValues` for plugin fields; the backend serializes them into `auth_plugin_attributes`. The admin page composes a fixed "基础信息" section and a dynamic "插件配置" section.

Why:

- Host fields have special semantics (immutability, uniqueness, mapping whitelist) and are not plugin knowledge.
- Keeping them out of `schema.json` prevents the plugin contract from becoming an instance-form contract.
- If a fully generic form is needed later, the host can expose host fields using the same descriptor shape without changing plugin schemas.

Alternatives:

- Put all fields in a backend-provided form schema: more machinery for six stable fields.
- Put host fields in each plugin schema: duplication and drift.

### D4: Write-only secrets with explicit update semantics

Read:

```json
{
  "configValues": { "issuer": "...", "clientId": "...", "scopes": ["openid"] },
  "secretStates": { "clientSecret": true }
}
```

Create:

- Required secrets must be present and non-blank.
- Optional secrets may be omitted.
- Errors carry the field key and error code, never the value.

Update:

- Secret absent or `""` → keep existing.
- Secret non-empty string → replace.
- Secret `null` → clear; required secret clear returns 400.
- Non-secret fields replace the stored values as a set; missing required fields return 400.
- Unknown request keys return 400.
- Unknown keys already in storage are preserved but never returned, so plugin upgrades do not lose data.

Storage remains `auth_plugin_attributes` JSON. At-rest encryption is explicitly out of scope; the existing demo already stores the OIDC secret there.

Why:

- No masked-value round-trip; the browser never receives the secret.
- `""` = keep protects against a form submitting an untouched empty password input.
- Preserving unknown stored keys keeps plugin version changes safe.

Alternatives:

- Masked `******` echo: risks submitting the mask as the new secret.
- Plaintext echo: unacceptable for an identity system.
- Separate secret table: larger change, no need in this iteration.

### D5: Static admin token and CSRF exemption

- `login-demo.admin-token` binds to `${IDENTITY_HUB_ADMIN_TOKEN:}`.
- `AdminTokenFilter` intercepts `/api/admin/**`, compares `X-Admin-Token` with `MessageDigest.isEqual`, and returns:
  - 503 `ADMIN_API_DISABLED` when no token is configured.
  - 401 `INVALID_ADMIN_TOKEN` when missing/mismatched.
- The filter runs before `CsrfFilter`; `CsrfFilter` exempts `/api/admin/**` because the token is an explicit header, not an ambient cookie.
- The admin UI prompts for the token and stores it in `sessionStorage`; on 401 it clears and re-prompts.
- The token is never logged or included in responses.

Why:

- There is no admin identity system; a static token is small and protects destructive endpoints.
- CSRF is redundant for a token-header API and would complicate the admin UI bootstrap.

Alternatives:

- Reuse login session + admin role: better long-term, but requires user model, seed, session, and CSRF changes.
- No auth: rejected; any reachable client could change authentication sources.
- HTTP Basic auth: browser-managed credentials reintroduce ambient-auth/CSRF concerns.

Risk: XSS in the admin page could read `sessionStorage`; the admin UI is minimal and same-origin. A future admin session/role change should replace this.

### D6: Hard delete with a one-time seed marker

Add:

```sql
CREATE TABLE IF NOT EXISTS seed_state (
  seed_key TEXT PRIMARY KEY,
  applied_at INTEGER NOT NULL
);
```

`data.sql` guards the authentication-source seeds:

- Insert seeds only when `seed_state` has no `auth-instances-v1` row.
- Use `INSERT OR IGNORE` so existing databases with the seed rows are safe.
- Insert the `auth-instances-v1` marker after the seeds.

Delete uses a hard `DELETE` by instance business ID. No `deleted_at` column.

Why:

- "Delete" means the record is gone; no hidden state in every query.
- The business ID becomes reusable.
- The marker prevents `data.sql` from resurrecting a deleted seeded instance.
- The same `seed_state` table can later guard other demo seed data.

Alternatives:

- Soft delete: localized but reserves the business ID and requires `deleted_at IS NULL` in every query; easy to miss.
- Accept resurrection: unacceptable for a management feature.

Migration note: existing databases get the marker on the first startup after this change. If seed rows were manually deleted before the upgrade, they may be re-created once because the marker is absent; this is a one-time demo-data edge case.

### D7: Admin API surface

```text
GET    /api/admin/v1/authentication-plugins
GET    /api/admin/v1/authentication-sources
POST   /api/admin/v1/authentication-sources
GET    /api/admin/v1/authentication-sources/{instanceId}
PUT    /api/admin/v1/authentication-sources/{instanceId}
PATCH  /api/admin/v1/authentication-sources/{instanceId}/enabled
DELETE /api/admin/v1/authentication-sources/{instanceId}
```

Response shape:

- Plugin catalog: `authenticationPluginId`, `displayName`, `authType`, `supportFirstAuth`, `schemaStatus`, `configSchema`.
- Source summary: instance ID, plugin ID, name, plugin display name, auth type, plugin availability, enabled, security level, display order, user field mapping. No config values.
- Source detail: summary plus `configValues` (non-secret, schema-declared only) and `secretStates`.
- Create/update: host fields plus `configValues`; no raw `attributes`, no `enabled` in `PUT`.
- Field validation errors: field key + error code; never the submitted value.

Repository additions:

- `findAllIncludingDisabled()`
- `insert(AuthenticationPluginInstance)`
- `update(AuthenticationPluginInstance)`
- `updateEnabled(instanceId, enabled)`
- `deleteByInstanceId(instanceId)`
- `existsByInstanceId(instanceId)`

The existing `findAll()` remains `enabled = 1` and unchanged.

Why:

- REST-ish resource names match the user-facing term "认证源".
- Separate enable/disable avoids accidental config changes.
- Explicit `configValues` keeps the API schema-driven and prevents raw attributes from leaking.
- Instance ID and plugin ID are immutable; switching plugin type is a new instance.

Alternatives:

- `POST /.../{id}/disable` and `/enable`: more endpoints; PATCH is one.
- Reuse `/api/open` public paths: would mix public and admin surfaces.
- Return raw attributes for admin: violates the write-only secret decision.

### D8: Admin UI as a second Vite entry

Add under `frontend/`:

```text
frontend/admin/
├── index.html
└── src/
    ├── main.js
    ├── AdminApp.vue
    ├── api.js
    └── components/
        ├── DynamicField.vue
        └── AuthenticationSourceForm.vue
```

`vite.admin.config.js`:

- `root: resolve(__dirname, 'admin')`
- `base: '/frontend/admin/'`
- `outDir: resolve(__dirname, '../sso-server/src/main/resources/static/frontend/admin')`
- dev server port 5174 with `/api` proxy to 9001.

Add npm scripts `dev:admin`, `build:admin`; `build` runs both Vite builds. `WebMvcConfig` forwards `/frontend/admin` and `/frontend/admin/` to `/frontend/admin/index.html`.

UI structure:

- Token prompt when missing/invalid.
- Source list with enable toggle, edit, delete.
- Create/edit form: fixed host section + `DynamicField` list from the plugin schema.
- Delete confirmation; warning when disabling/deleting the last enabled source (no hard block).
- No new UI library; use Vue 3 + axios.

Why:

- The login app's base and build output remain untouched.
- Admin UI can evolve independently and stays out of the public login bundle.
- A second Vite config in the same package avoids a second `package.json` and duplicate installs.

Alternatives:

- Same SPA with base `/frontend/`: risks breaking login URLs and OIDC callbacks.
- Separate `frontend-admin/` project: cleaner isolation but more build/install overhead.
- Server-rendered admin page: inconsistent with the existing Vue stack.

### D9: Schema catalog loading and failure behavior

`PluginConfigSchemaCatalog` is constructed at startup from the `PluginRegistry`:

- For each plugin, resolve `configSchemaLocation()`, load the classpath resource with the plugin's classloader, parse, validate, and cache.
- `schemaStatus`: `OK`, `MISSING`, `INVALID`.
- Missing/invalid schemas log a warning and set the status; they do not fail application startup.
- The admin catalog returns the cached schema; if invalid/missing, the UI marks the plugin's configuration as unavailable and never receives raw attributes. Creating a source with plugin config requires an available schema; host-only fields can still be updated on an existing instance.
- Bundled plugin schemas are covered by tests so `OK` is the normal path.

Why:

- One load per plugin, not per request.
- A broken third-party schema must not take down login.
- Developer errors surface in logs and tests.

Alternatives:

- Load on every request: simpler but repeated I/O and validation.
- Fail startup on invalid schema: stronger feedback but couples login availability to admin metadata.

### D10: Validation and error model

- Host fields: Bean Validation + service checks (ID pattern/uniqueness, plugin loaded, user mapping whitelist, non-negative numbers).
- Plugin fields: `PluginConfigSchemaValidator` checks required/type/format/options/pattern/min/max against the schema.
- Secrets: validated for presence on create; update follows the keep/replace/clear rules.
- Error codes: reuse `INVALID_AUTHENTICATION_PLUGIN_INSTANCE_CONFIG` and `AUTHENTICATION_PLUGIN_INSTANCE_NOT_FOUND`; add `AUTHENTICATION_SOURCE_ALREADY_EXISTS`, `INVALID_AUTHENTICATION_SOURCE_ID`, `ADMIN_API_DISABLED`, `INVALID_ADMIN_TOKEN`.
- Error messages contain field keys and generic error types, never values.
- Unexpected exceptions use the existing `GlobalExceptionHandler` and do not echo attributes.

Why:

- One validation path for UI and API clients.
- Protocol semantics stay in the plugin; the host only validates structure.

Alternatives:

- Plugin-side `validateAttributes` hook: useful for cross-field/remote validation, but not needed for v1; can be added later without changing the schema format.

## Risks / Trade-offs

- [Static token is dev-grade; no per-admin identity] → keep it out of bundles/logs, use constant-time compare, document as a stepping stone to admin session/role.
- [XSS can read `sessionStorage` token] → keep the admin UI minimal, same-origin, no third-party scripts; future admin session with HttpOnly cookie.
- [Secrets remain plaintext in SQLite] → explicitly out of scope; never return/log them; a future change can add at-rest encryption or a secret store.
- [Schema strictness may reject future/third-party schemas] → versioned schema, clear `INVALID` status, tests for bundled plugins.
- [Hard delete + seed marker: upgrade may re-seed manually deleted rows once] → document the one-time edge case; marker prevents recurrence.
- [`data.sql` change may affect existing tests] → update tests to assert seed-once behavior; run the full Maven suite.
- [Second Vite build adds a build step] → npm scripts build both; README documents `dev:admin`/`build`.
- [Instance ID immutability makes typos costly] → slug prefill, pattern validation, confirmation before create; delete/recreate is the recovery path.
- [`securityLevel` has no defined semantics] → non-negative integer, default 5; keep the existing behavior and revisit when authorization levels are implemented.

## Migration Plan

1. Add `seed_state` to `schema.sql`; guard the authentication-source seeds in `data.sql`.
2. Add the `AuthenticationPlugin.configSchemaLocation()` default method and the OIDC/password `schema.json` resources.
3. Add repository CRUD methods and the admin package (catalog, validator, service, controller, DTOs).
4. Add `AdminTokenFilter`, `AppProperties.adminToken`, and the `CsrfFilter` exemption.
5. Add the admin Vite entry and `WebMvcConfig` route.
6. Run `mvn test`, `npm run build`, and a manual smoke test on 9002 with a separate SQLite file.
7. Rollback is code-only for the new endpoints/UI; the `seed_state` table is additive. If the old seed behavior must be restored, delete the `auth-instances-v1` row and restore the previous `data.sql`.

## Open Questions

None. The remaining choices (`securityLevel` range, whether to hard-block the last enabled source) are deliberate v1 defaults and do not change the specs, approach, or task breakdown.
