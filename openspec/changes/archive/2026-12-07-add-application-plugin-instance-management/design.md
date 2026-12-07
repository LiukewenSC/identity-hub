# Design

## Context

See `proposal.md` for motivation. Constraints that shape the approach:

- `application` is currently the runtime application registry; `JdbcApplicationRegistry` is read-only and returns only `enabled = 1`.
- Application plugins already ship `META-INF/application-plugin/{pluginId}/schema.json` and expose `configSchemaLocation()`.
- `authentication-source-management` already established the admin pattern: static token, schema catalog, write-only secrets, field-level detail, hard delete with `seed_state`.
- The project is in development and explicitly does not need data migration. The local SQLite database is `./data/login-demo.db` and can be deleted.
- The current application specs are double-encoded and unreadable in normal Markdown rendering. This change replaces their requirement blocks rather than editing individual lines.

## Goals / Non-Goals

**Goals:**

- Replace `application` and `oauth_application` with `application_plugin_instance`.
- Keep `applicationPluginInstanceId` as the only host-facing instance identity.
- Add `applicationPluginInstanceKey` as an opaque per-plugin routing key (OAuth2/OIDC `client_id`, SAML `entityID`).
- Reuse the authentication-source schema/validation/secret model for application instances.
- Add admin API and admin UI for application plugin instances.
- Keep the public authorization contract unchanged for enabled instances.

**Non-Goals:**

- Data migration from `application` or `oauth_application`.
- Multi-tenancy, audit log, admin identity/roles.
- Secret encryption at rest or external secret manager.
- Application key rotation (the key is immutable in this iteration).
- A concrete SAML application plugin implementation.
- Changing the public authorization routes or response shapes.

## Decisions

### D1: `application_plugin_instance` replaces both application tables

New table:

```sql
CREATE TABLE IF NOT EXISTS application_plugin_instance (
  application_plugin_instance_uuid TEXT PRIMARY KEY,
  application_plugin_instance_id TEXT NOT NULL UNIQUE,
  application_plugin_id TEXT NOT NULL,
  application_plugin_instance_key TEXT NOT NULL,
  name TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1,
  is_default INTEGER NOT NULL DEFAULT 0,
  application_plugin_attributes TEXT NOT NULL DEFAULT '{}',
  UNIQUE (application_plugin_id, application_plugin_instance_key)
);

CREATE UNIQUE INDEX IF NOT EXISTS ux_application_plugin_instance_default
  ON application_plugin_instance(is_default)
  WHERE is_default = 1;
```

Host fields are limited to what application instances actually need. `security_level`, `display_order` and `user_field_mapping` stay authentication-source-only. `created_at` is not added; admin lists sort by `name` and `application_plugin_instance_id`.

Why:

- One instance model, consistent with authentication sources.
- The database can enforce both identities: instance id globally and key per plugin.
- The partial unique index makes "at most one default" a database invariant.

Alternatives:

- Keep `application` and add an `application_plugin_instance` view: two registries with drift.
- Keep the key in `application_plugin_attributes` and enforce uniqueness in the service: loses the DB constraint and requires cross-instance JSON scanning.

### D2: `application_plugin_instance_key` is an opaque, immutable routing key

- Column: `application_plugin_instance_key`.
- Java: `applicationPluginInstanceKey`.
- Value: the protocol identifier used by the SP. OAuth2/OIDC use `client_id`; SAML will use `entityID`.
- Host behavior: equality lookup only by `(applicationPluginId, applicationPluginInstanceKey)`.
- Validation: non-blank, trimmed, length <= 255, no whitespace-only. No URL-safe pattern; `entityID` may be a URI.
- Uniqueness: per plugin, enforced by `UNIQUE (application_plugin_id, application_plugin_instance_key)`.
- Mutability: immutable after creation, like `applicationPluginInstanceId`.

Why:

- Restores the database uniqueness and indexed lookup that moving the value into JSON would lose.
- Keeps protocol semantics in the plugin; the host never asks whether the value is `client_id` or `entityID`.
- Immutability protects existing SP integrations; changing the key is a delete/recreate operation.

Alternatives:

- Store the key in attributes and add a schema `unique` flag: more machinery, loses the DB constraint, and requires scanning JSON on every lookup.
- Name it `application_key`: ambiguous with `applicationPluginInstanceId` and with the removed `application` table.

### D3: Plugin-facing contract uses the new instance view and registry lookup

In `application-plugin-core`:

```text
ApplicationPluginInstanceView
  applicationPluginInstanceId
  applicationPluginInstanceKey
  applicationPluginId
  name
  attributes

ApplicationRegistry
  findByApplicationPluginInstanceId(instanceId)
  findByApplicationPluginIdAndKey(pluginId, key)
  findDefault()
```

`ApplicationPlugin.resolveApplication(registry, parameters)` keeps a default implementation:

```java
registry.findByApplicationPluginIdAndKey(
    applicationPluginId(),
    parameters.get(applicationKeyParameterName()));
```

`ApplicationPluginInstanceView` keeps the key opaque. OAuth2/OIDC continue to use the default implementation; SAML can override `resolveApplication` if the entity id is inside `SAMLRequest`.

Why:

- Matches the existing plugin model closely; only names and the table change.
- No per-request scan of all instances and no host JSON parsing.
- Token endpoints can resolve `(pluginId, clientId)` directly through the same method.

Alternatives:

- Return all enabled instances and let each plugin scan attributes: loses the DB index and duplicates resolution logic.
- Keep `application_key`: contradicts the new instance naming.

### D4: Default application management

- `is_default` is a host field.
- Create request accepts `isDefault`; the instance must also be `enabled`.
- A dedicated operation sets/clears default:
  `PATCH /api/admin/v1/application-plugin-instances/{instanceId}/default`
  with `{ "default": true | false }`.
- Setting `true` clears the previous default and sets the new one in one transaction. The partial unique index is the final guard.
- Setting default on a disabled instance returns 400.
- Disabling or deleting the current default is allowed. The admin UI warns that direct login will fail; the runtime then returns the existing explicit "default application not found" failure.
- The repository exposes `clearDefault()` and `updateDefault(instanceId, boolean)`.

Why:

- Keeps enable/disable and default selection as separate concerns, like authentication sources.
- The spec already requires explicit failure when the default is missing or disabled; allowing the state is consistent.
- The database index prevents multiple defaults even if service logic regresses.

Alternatives:

- Block disabling/deleting the default until another default is chosen: safer for direct login, but stricter than the existing authentication-source style and not required by the spec.
- Auto-clear default on disable: loses the admin's intent when the instance is re-enabled.

### D5: Reuse the authentication-source schema/validation machinery

- Move generic schema types to `com.cu.sso.server.admin.pluginconfig`:
  `PluginConfigField`, `PluginConfigOption`, `PluginConfigSchema`, `PluginConfigSchemaDescriptor`, `PluginConfigSchemaParser`, `PluginConfigSchemaStatus`.
- Keep `PluginConfigSchemaCatalog` in the authentication admin package (it depends on `AuthenticationPlugin`).
- Add `ApplicationPluginConfigSchemaCatalog` in the application admin package, using `ApplicationPluginRegistry` and the shared parser.
- Extract the create/update/secret/visible-value logic from `AuthenticationSourceAdminService` into a shared `PluginConfigAttributesCodec`:
  - `buildForCreate(schema, configValues)`
  - `mergeForUpdate(schema, existingJson, configValues)`
  - `visibleValues(schema, attributesJson)`
  - `secretStates(schema, attributesJson)`
  - field errors as a typed exception carrying only `field` and `error`.
- Both admin services map the codec's field errors to their own `ErrorCode`.
- No schema format change: no `unique` flag, no `clientId` field. OAuth2/OIDC schemas remain `clientSecret`, `redirectUris`, `scopes`.

Why:

- The user-facing configuration semantics must be identical between authentication sources and applications.
- Duplicating roughly 300 lines of validation would drift immediately.
- Moving only the generic classes keeps the two catalogs explicit.

Alternatives:

- Duplicate validation into the application service: faster to write, higher maintenance cost.
- Put everything in one generic admin service: couples two different resource models and error codes.

### D6: Admin API surface

```text
GET    /api/admin/v1/application-plugins
GET    /api/admin/v1/application-plugin-instances
POST   /api/admin/v1/application-plugin-instances
GET    /api/admin/v1/application-plugin-instances/{instanceId}
PUT    /api/admin/v1/application-plugin-instances/{instanceId}
PATCH  /api/admin/v1/application-plugin-instances/{instanceId}/enabled
PATCH  /api/admin/v1/application-plugin-instances/{instanceId}/default
DELETE /api/admin/v1/application-plugin-instances/{instanceId}
```

DTOs:

- `ApplicationPluginCatalogItem`: `applicationPluginId`, `displayName`, `schemaStatus`, `configSchema`, `schemaError`.
- `ApplicationPluginInstanceSummary`: instance id, plugin id, instance key, name, plugin display name, plugin available, enabled, default.
- `ApplicationPluginInstanceDetail`: summary plus `configValues` (non-secret, schema-declared only) and `secretStates`.
- `CreateApplicationPluginInstanceRequest`: instance id, plugin id, instance key, name, enabled, isDefault, configValues.
- `UpdateApplicationPluginInstanceRequest`: name, configValues. Identity fields and the key are absent/immutable; if a different value is supplied, reject with `IMMUTABLE`.
- `EnableApplicationPluginInstanceRequest`: `enabled`.
- `SetDefaultApplicationPluginInstanceRequest`: `default`.

Error codes added:

```text
APPLICATION_PLUGIN_INSTANCE_NOT_FOUND
APPLICATION_PLUGIN_INSTANCE_ALREADY_EXISTS
INVALID_APPLICATION_PLUGIN_INSTANCE_ID
INVALID_APPLICATION_PLUGIN_INSTANCE_CONFIG
APPLICATION_PLUGIN_INSTANCE_DISABLED
```

`APPLICATION_PLUGIN_NOT_FOUND` is reused for an unloaded plugin. Public authorization keeps `APP_NOT_FOUND`.

Repository:

```text
findAllIncludingDisabled()
findByApplicationPluginInstanceIdIncludingDisabled(instanceId)
findByApplicationPluginInstanceId(instanceId)          // enabled only, runtime
findByApplicationPluginIdAndKey(pluginId, key)         // enabled only
findDefault()                                         // enabled only
existsByApplicationPluginInstanceId(instanceId)
existsByApplicationPluginIdAndKey(pluginId, key)
insert(instance)
update(instance)                                      // name + attributes
updateEnabled(instanceId, enabled)
clearDefault()
updateDefault(instanceId, boolean)
deleteByInstanceId(instanceId)
```

### D7: Admin UI as tabs in the existing admin entry

- Refactor `AdminApp.vue` into a shell: token gate + top tabs + shared error/disabled handling.
- Extract the current authentication source page into `AuthenticationSourceView.vue`.
- Add `ApplicationPluginInstanceView.vue` and `ApplicationPluginInstanceForm.vue`.
- Reuse `DynamicField.vue`.
- Application list columns: name/instance id, plugin, instance key, default badge, enabled badge, actions.
- Form host section: instance id (create only), plugin (create only), instance key (create only), name, enabled (create only), default (create only).
- Plugin section: schema-driven fields; `clientSecret` uses the existing secret input and clear behavior.
- Default action: "设为默认" only for enabled, non-default instances; disable/delete default shows a confirmation warning.
- `api.js` adds the application plugin/instance functions alongside the authentication source functions.

Why:

- The admin entry already has token handling and a Vite build; a second entry is unnecessary.
- The schema renderer and CSS are shared.

Alternatives:

- Add `vue-router` pages: no benefit for two small admin sections.
- A separate Vite entry: extra build/config overhead for no isolation need.

### D8: Login state and public data cleanup

- Rename `login_state.application_id` to `login_state.application_plugin_instance_id`.
- Rename `LoginState.applicationId` to `applicationPluginInstanceId`.
- Rename `SpCodePayload.applicationId` to `applicationPluginInstanceId`.
- Rename `LoginSteps.applicationId` to `applicationPluginInstanceId`.
- Update `JdbcLoginStateRepository`, `LoginServiceImpl`, `ApplicationAuthorizationService`, and `ApplicationSessionViewFactory`.
- `LoginDataController` stops returning the default application's client id. `LoginDataResponse` returns `applicationName` (and optionally `applicationPluginInstanceId`); the login page uses the name for its header fallback.
- Remove the dead `clientId` plumbing from `PasswordForm.vue`, `login.js`, `ValidatePasswordRequest`, `AuthenticateController`, and `AuthRequest`.

Why:

- The host no longer owns `client_id`; exposing it through `login_data` would leak protocol semantics back into the host.
- The password auth path never read `clientId`; removing it prevents future accidental coupling.
- The login state already stores the app instance; renaming the column makes the model self-documenting.

Risk: `sp_code` payload JSON field changes. This is acceptable because codes are short-lived and there is no migration requirement.

### D9: Seeds, deletion, and no migration

- Remove `application` and `oauth_application` from `schema.sql`.
- Remove their seed inserts from `data.sql`.
- Add `application_plugin_instance` seeds:
  - `demo-app`: plugin `oauth2`, key `demo_app`, default, attributes `{"clientSecret":"demo_secret","redirectUris":["/sp/callback"],"scopes":["openid"]}`.
  - `demo-app-b`: plugin `oauth2`, key `demo_app_b`, attributes `{"clientSecret":"demo_secret_b","redirectUris":["/sp-b/callback"],"scopes":["openid"]}`.
  - `identity-hub-oidc-demo`: plugin `oidc`, key and redirect URI aligned with the actual `login-boot-sample` configuration. The current repo has drift (`identity-hub-oidc-demo` in `data.sql`, `client_50d901b5844247df` in docs/tests); pick the value verified against the sample and use it consistently in seeds, docs and tests.
- Guard the seed inserts with `seed_state` key `application-plugin-instances-v1`:
  - Insert seeds only when the marker is absent.
  - Insert the marker after the seeds.
  - Use `INSERT OR IGNORE` so existing development databases are safe.
- Hard delete by `application_plugin_instance_id`; the marker prevents deleted seed rows from reappearing after restart.
- Migration: delete `./data/login-demo.db` (and WAL/SHM files) and restart. No SQL migration scripts.

### D10: Testing strategy

- Repository tests: CRUD, enabled filtering, key uniqueness per plugin, default uniqueness, seed idempotence.
- Admin controller tests mirroring `AuthenticationSourceAdminControllerTest`: catalog, list with disabled instances, create, detail secrets, update keep/replace/clear, immutable identity/key, enable/disable, set default on disabled, delete.
- Schema catalog tests: OAuth2/OIDC schemas load; invalid/missing schema degrades without blocking.
- Plugin tests: OAuth2/OIDC resolve by `(pluginId, key)`; token endpoint still validates the secret; `getApplicationPluginInstanceKey()` is used for authorization codes and `aud`.
- Login tests: `login_state` field rename, `SpCodePayload` round-trip, `login_data` returns the application name, password form no longer needs `clientId`.
- Architecture tests: admin application service does not depend on OAuth2/OIDC implementation types.
- Build/test: `mvn test`, `npm run build`, manual smoke on port 9002 or 9001 with a fresh SQLite file.
- Main specs: normalize the two application capability `Purpose` sections to proper UTF-8 when the change is archived; the delta uses REMOVED/ADDED because the existing requirement text is double-encoded.

## Risks / Trade-offs

- [Removing `application`/`oauth_application` is destructive] → Development-only; document deleting `./data/login-demo.db`; no production data exists.
- [Instance key is immutable, so a typo requires delete/recreate] → Validate and preview the key in the form; show it in the list; deletion/recreation is the recovery path.
- [Disabling or deleting the default app breaks direct login] → Explicit UI warning and existing explicit runtime failure; no silent fallback.
- [Removing dead `clientId` plumbing touches authentication plugin SPI] → Dev stage; remove `AuthRequest.clientId` and update all in-repo call sites/tests together.
- [Schema/validator package move touches authentication tests] → Mechanical import updates; run the full Maven suite.
- [OIDC seed drift may break the sample] → Verify the key/secret/redirect URI against `login-boot-sample` before finalizing the seed.
- [Main application specs are double-encoded] → Use REMOVED/ADDED deltas and normalize the Purpose sections during archive; do not hand-edit corrupted requirement text.
- [Application key lookup is per plugin, not global] → This is intentional: OAuth2 and OIDC may reuse the same client id; resolution always includes the plugin id.

## Migration Plan

1. Replace the database schema: remove `application`/`oauth_application`, add `application_plugin_instance`, add the default partial unique index.
2. Rewrite seeds and add the `application-plugin-instances-v1` marker.
3. Add the host model/repository, rename the plugin-facing view and registry methods, update OAuth2/OIDC call sites.
4. Rename login-state and `sp_code` fields; update `login_data` and the login frontend.
5. Extract shared schema/validator code; add the application schema catalog and admin API.
6. Add the admin UI tab and application form.
7. Update tests, docs and main spec Purpose sections.
8. Delete the local SQLite database, restart, and smoke-test admin CRUD plus OAuth2/OIDC authorization and token exchange.

Rollback is code-only for a development database; restore the previous commit and recreate the database. There is no data migration to reverse.

## Open Questions

None. All behavior-level decisions are covered by the proposal and specs; remaining choices are implementation details.
