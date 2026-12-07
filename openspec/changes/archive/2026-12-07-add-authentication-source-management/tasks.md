# Tasks

## 1. Seed and schema foundation

- [x] 1.1 Add the `seed_state` table to `sso-server/src/main/resources/db/schema.sql`, then verify a fresh SQLite file creates it by running the existing schema/data initialization test.
- [x] 1.2 Guard the authentication-source seeds in `data.sql` with the `auth-instances-v1` marker using `INSERT OR IGNORE`, then verify a fresh database still contains the `password` and `oidc` instances.
- [x] 1.3 Add a seed regression test that deletes a seeded instance, re-runs `schema.sql` + `data.sql`, and asserts the instance is not re-inserted.

## 2. Plugin schema contract

- [x] 2.1 Add the default `configSchemaLocation()` method to `AuthenticationPlugin`, then verify existing plugin modules compile without changes.
- [x] 2.2 Add `META-INF/authentication-plugin/system_plugin_oidc/schema.json` with the OIDC fields and verify it parses and validates in a unit test.
- [x] 2.3 Add `META-INF/authentication-plugin/system_plugin_password/schema.json` with an empty `fields` array and verify the password plugin still loads.
- [x] 2.4 Implement the schema parser/validator (version, pluginId, unique keys, supported types, options, secret defaults, unknown properties) and verify each invalid case has a failing unit test.
- [x] 2.5 Implement `PluginConfigSchemaCatalog` startup loading with `OK` / `MISSING` / `INVALID` status, and verify missing/invalid schemas do not fail application startup.

## 3. Repository CRUD

- [x] 3.1 Add `findAllIncludingDisabled()`, `insert()`, `update()`, `updateEnabled()`, `deleteByInstanceId()`, and `existsByInstanceId()` to the instance repository, then verify each method with JDBC tests.
- [x] 3.2 Verify the existing `findAll()` still returns only `enabled = 1` ordered by `display_order`, so the public login list is unchanged.
- [x] 3.3 Verify hard delete removes the row and that the business ID can be reused after deletion.

## 4. Admin token and configuration

- [x] 4.1 Add `adminToken` to `AppProperties` bound to `login-demo.admin-token` and verify the property binds from `application.yml`/environment.
- [x] 4.2 Implement `AdminTokenFilter` for `/api/admin/**` with constant-time comparison, 401 for invalid tokens, and 503 when no token is configured; verify all three cases with MockMvc.
- [x] 4.3 Exempt `/api/admin/**` from `CsrfFilter` and verify an admin POST without a CSRF token reaches the token filter, while public non-GET requests still require CSRF.

## 5. Admin API

- [x] 5.1 Create the `com.cu.sso.server.admin.authentication` package with the controller, service, DTOs, schema catalog, and validator, then verify the application context starts.
- [x] 5.2 Implement the plugin catalog endpoint returning loaded plugins with `configSchema` and `schemaStatus`; verify OIDC/password entries and invalid-schema status with controller tests.
- [x] 5.3 Implement the source list endpoint including disabled instances and excluding all config values; verify disabled instances appear and secrets never appear in the response.
- [x] 5.4 Implement create with host-field validation, loaded-plugin check, unique/patterened instance ID, server-generated UUID, and schema-based `configValues` validation; verify success and each rejection case.
- [x] 5.5 Implement detail with `configValues` (non-secret only) and `secretStates`; verify schema-undeclared stored keys are hidden and preserved after update.
- [x] 5.6 Implement update with immutable instance/plugin IDs, non-secret replacement, and secret keep/replace/clear semantics (`""`/absent = keep, non-empty = replace, `null` = clear, required clear = 400); verify each case.
- [x] 5.7 Implement the enable/disable PATCH endpoint and verify a disabled source disappears from the public list and is rejected by begin/callback.
- [x] 5.8 Implement the DELETE endpoint and verify the source is gone from the admin list, cannot authenticate, and a seeded source is not restored after re-running the seed script.
- [x] 5.9 Add field-level validation errors that carry the field key and error code but never the submitted value; verify with a secret-field failure.

## 6. Admin frontend

- [x] 6.1 Add `frontend/admin/` and `vite.admin.config.js` with base `/frontend/admin/`, output to `static/frontend/admin`, and `dev:admin`/`build:admin` scripts; verify `npm run build:admin` emits `index.html` and assets.
- [x] 6.2 Add the token prompt, source list, enable toggle, delete confirmation, and create/edit form shell; verify the page loads at `/frontend/admin/` and handles a 401 by re-prompting.
- [x] 6.3 Implement `DynamicField.vue` for the eight field types with required/help/error display and write-only secret inputs; verify OIDC fields render and no secret value is prefilled.
- [x] 6.4 Wire the admin form to the plugin catalog and CRUD API, then verify create/edit/disable/delete flows manually against the 9002 instance.
- [x] 6.5 Add the `/frontend/admin` view-controller mapping and verify the directory URL serves the built index.

## 7. Integration verification and docs

- [x] 7.1 Add an architecture test that the admin service does not reference `.oidc` or other plugin implementation types, and verify it passes.
- [x] 7.2 Run `mvn test` and verify all modules pass, including the new seed, schema, repository, token, and API tests.
- [x] 7.3 Run the frontend build that produces both login and admin bundles, and verify both output directories are populated.
- [x] 7.4 Start the app on port 9002 with a separate SQLite file, then smoke-test plugin catalog, create OIDC instance, list, edit secret, disable, enable, delete, and a public login.
- [x] 7.5 Update `README.md` with the admin token environment variable, `/frontend/admin/` entry, schema.json authoring rules, and the 9002 test command.

## Workflow follow-up

- Archive the change after implementation and review are complete.
- Verify the archived specs contain the new management capability and the two modified capability deltas.
