package com.cu.identityhub.admin.pluginconfig;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证插件 schema 的通用格式校验：内置 OIDC/Password schema、pluginId 匹配、
 * 字段唯一性、类型白名单、options、secret 默认值和未知属性拒绝；内置插件默认图片资源存在且为 PNG 位图。
 */
class PluginConfigSchemaParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesBundledOidcSchema() throws Exception {
        PluginConfigSchema schema = parse("META-INF/authentication-plugin/system_plugin_oidc/schema.json",
                "system_plugin_oidc");

        assertThat(schema.schemaVersion()).isEqualTo(1);
        assertThat(schema.pluginId()).isEqualTo("system_plugin_oidc");
        assertThat(schema.fields()).extracting(PluginConfigField::key)
                .containsExactly("issuer", "clientId", "clientSecret", "redirectUri", "scopes");
        PluginConfigField secret = schema.fields().stream()
                .filter(field -> "clientSecret".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(secret.secret()).isTrue();
        assertThat(secret.defaultValue()).isNull();
    }

    @Test
    void parsesBundledPasswordSchema() throws Exception {
        PluginConfigSchema schema = parse("META-INF/authentication-plugin/system_plugin_password/schema.json",
                "system_plugin_password");

        assertThat(schema.pluginId()).isEqualTo("system_plugin_password");
        assertThat(schema.fields()).isEmpty();
    }

    @Test
    void parsesBundledSamlSchema() throws Exception {
        PluginConfigSchema schema = parse("META-INF/authentication-plugin/system_plugin_saml/schema.json",
                "system_plugin_saml");

        assertThat(schema.schemaVersion()).isEqualTo(1);
        assertThat(schema.pluginId()).isEqualTo("system_plugin_saml");
        assertThat(schema.fields()).extracting(PluginConfigField::key)
                .containsExactly("idpEntityId", "idpSsoUrl", "spEntityId", "acsUrl",
                        "idpCertificate", "nameIdFormat", "displayNameAttribute");
        assertThat(schema.fields().stream()
                .filter(field -> field.required())
                .map(PluginConfigField::key))
                .containsExactly("idpEntityId", "idpSsoUrl", "spEntityId", "acsUrl", "idpCertificate");
        assertThat(schema.fields().stream()
                .filter(field -> "idpCertificate".equals(field.key()))
                .findFirst().orElseThrow().type()).isEqualTo("textarea");
        assertThat(schema.fields().stream()
                .filter(field -> "idpCertificate".equals(field.key()))
                .findFirst().orElseThrow().secret()).isFalse();
        assertThat(schema.fields().stream()
                .filter(field -> "nameIdFormat".equals(field.key()))
                .findFirst().orElseThrow().defaultValue())
                .isEqualTo("urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified");
    }

    @Test
    void parsesBundledEmailCodeSchema() throws Exception {
        PluginConfigSchema schema = parse(
                "META-INF/authentication-plugin/system_plugin_email_code/schema.json",
                "system_plugin_email_code");

        assertThat(schema.pluginId()).isEqualTo("system_plugin_email_code");
        assertThat(schema.fields()).hasSize(15);
        assertThat(schema.fields()).extracting(PluginConfigField::key)
                .containsExactly("deliveryMode", "smtpHost", "smtpPort", "smtpSsl", "smtpStarttls",
                        "smtpUsername", "smtpPassword", "smtpTimeoutMillis", "fromAddress",
                        "fromName", "subject", "codeLength", "codeTtlSeconds",
                        "resendIntervalSeconds", "maxAttempts");

        PluginConfigField deliveryMode = schema.fields().get(0);
        assertThat(deliveryMode.type()).isEqualTo("select");
        assertThat(deliveryMode.defaultValue()).isEqualTo("own");
        assertThat(deliveryMode.options()).extracting(PluginConfigOption::value)
                .containsExactly("own", "notification");
        assertThat(deliveryMode.visibleWhen()).isNull();

        PluginConfigField smtpHost = schema.fields().stream()
                .filter(field -> "smtpHost".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(smtpHost.visibleWhen()).isNotNull();
        assertThat(smtpHost.visibleWhen().key()).isEqualTo("deliveryMode");
        assertThat(smtpHost.visibleWhen().equals()).isEqualTo("own");

        PluginConfigField subject = schema.fields().stream()
                .filter(field -> "subject".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(subject.visibleWhen()).isNull();

        PluginConfigField password = schema.fields().stream()
                .filter(field -> "smtpPassword".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(password.secret()).isTrue();
        assertThat(password.required()).isFalse();
        assertThat(password.defaultValue()).isNull();

        PluginConfigField starttls = schema.fields().stream()
                .filter(field -> "smtpStarttls".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(starttls.type()).isEqualTo("boolean");
        assertThat(starttls.defaultValue()).isNull();

        PluginConfigField port = schema.fields().stream()
                .filter(field -> "smtpPort".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(port.required()).isTrue();
        assertThat(port.min()).isEqualTo(1.0);
        assertThat(port.max()).isEqualTo(65535.0);

        assertThat(schema.fields().stream()
                .filter(field -> field.required())
                .map(PluginConfigField::key))
                .containsExactly("smtpHost", "smtpPort", "fromAddress");
    }

    @Test
    void parsesBundledSmsCodeSchema() throws Exception {
        PluginConfigSchema schema = parse(
                "META-INF/authentication-plugin/system_plugin_sms_code/schema.json",
                "system_plugin_sms_code");

        assertThat(schema.pluginId()).isEqualTo("system_plugin_sms_code");
        assertThat(schema.fields()).hasSize(11);
        assertThat(schema.fields()).extracting(PluginConfigField::key)
                .containsExactly("deliveryMode", "provider", "phoneRegion", "codeLength",
                        "codeTtlSeconds", "resendIntervalSeconds", "phoneResendIntervalSeconds",
                        "maxPerPhonePerDay", "dailySendLimit", "maxAttempts", "messageTemplate");

        PluginConfigField deliveryMode = schema.fields().get(0);
        assertThat(deliveryMode.type()).isEqualTo("select");
        assertThat(deliveryMode.defaultValue()).isEqualTo("own");
        assertThat(deliveryMode.options()).extracting(PluginConfigOption::value)
                .containsExactly("own", "notification");

        PluginConfigField provider = schema.fields().stream()
                .filter(field -> "provider".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(provider.type()).isEqualTo("select");
        assertThat(provider.required()).isTrue();
        assertThat(provider.defaultValue()).isEqualTo("mock");
        assertThat(provider.options()).extracting(PluginConfigOption::value).containsExactly("mock");
        assertThat(provider.visibleWhen()).isNotNull();
        assertThat(provider.visibleWhen().key()).isEqualTo("deliveryMode");
        assertThat(provider.visibleWhen().equals()).isEqualTo("own");

        PluginConfigField phoneRegion = schema.fields().stream()
                .filter(field -> "phoneRegion".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(phoneRegion.defaultValue()).isEqualTo("CN");
        assertThat(phoneRegion.visibleWhen()).isNull();

        PluginConfigField messageTemplate = schema.fields().stream()
                .filter(field -> "messageTemplate".equals(field.key()))
                .findFirst().orElseThrow();
        assertThat(messageTemplate.type()).isEqualTo("textarea");
        assertThat(messageTemplate.visibleWhen()).isNull();
        assertThat(schema.fields().stream()
                .filter(field -> field.required())
                .map(PluginConfigField::key))
                .containsExactly("provider");
        assertThat(schema.fields()).noneMatch(PluginConfigField::secret);
    }

    @Test
    void parsesAllBundledPluginSchemas() throws Exception {
        for (String pluginId : new String[]{
                "system_plugin_oidc", "system_plugin_password",
                "system_plugin_saml", "system_plugin_email_code",
                "system_plugin_sms_code"}) {
            PluginConfigSchema schema = parse(
                    "META-INF/authentication-plugin/" + pluginId + "/schema.json", pluginId);
            assertThat(schema.pluginId()).isEqualTo(pluginId);
        }
    }

    @Test
    void bundledDefaultIconsExistAndArePng() throws Exception {
        String[] locations = {
            "META-INF/authentication-plugin/system_plugin_password/default-icon.png",
            "META-INF/authentication-plugin/system_plugin_oidc/default-icon.png",
            "META-INF/authentication-plugin/system_plugin_saml/default-icon.png",
            "META-INF/authentication-plugin/system_plugin_email_code/default-icon.png",
            "META-INF/authentication-plugin/system_plugin_sms_code/default-icon.png",
            "META-INF/application-plugin/oauth2/default-icon.png",
            "META-INF/application-plugin/oidc/default-icon.png",
            "META-INF/application-plugin/saml/default-icon.png"
        };
        byte[] pngMagic = {(byte) 0x89, 0x50, 0x4E, 0x47};
        for (String location : locations) {
            ClassPathResource resource = new ClassPathResource(location);
            assertThat(resource.exists()).as(location).isTrue();
            try (InputStream inputStream = resource.getInputStream()) {
                assertThat(inputStream.readNBytes(4)).as(location).isEqualTo(pngMagic);
            }
        }
    }

    @Test
    void rejectsPluginIdMismatch() {
        assertThatThrownBy(() -> parse("schemas/valid-schema.json", "other_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("pluginId");
    }

    @Test
    void rejectsDuplicateFieldKey() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "a", "label": "A", "type": "text"},
                    {"key": "a", "label": "A2", "type": "text"}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate field key");
    }

    @Test
    void rejectsUnsupportedType() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "password"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unsupported field type");
    }

    @Test
    void rejectsSelectWithoutOptions() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "select"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("options are required");
    }

    @Test
    void rejectsSecretDefault() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "text", "secret": true, "default": "secret"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not declare a default");
    }

    @Test
    void rejectsUnknownFieldProperty() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "text", "requird": true}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknown field property");
    }

    @Test
    void rejectsInvalidDefaultType() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [{"key": "a", "label": "A", "type": "number", "default": "not-a-number"}]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("default must be a number");
    }

    @Test
    void parsesVisibleWhenCondition() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "mode", "label": "Mode", "type": "select", "required": true,
                     "options": [
                       {"value": "own", "label": "Own"},
                       {"value": "notification", "label": "Notification"}
                     ]},
                    {"key": "host", "label": "Host", "type": "text", "required": true,
                     "visibleWhen": {"key": "mode", "equals": "own"}}
                  ]
                }
                """;

        PluginConfigSchema schema = parseJson(json, "test_plugin");

        PluginConfigField host = schema.fields().get(1);
        assertThat(host.visibleWhen()).isNotNull();
        assertThat(host.visibleWhen().key()).isEqualTo("mode");
        assertThat(host.visibleWhen().equals()).isEqualTo("own");
    }

    @Test
    void rejectsVisibleWhenForwardReference() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "host", "label": "Host", "type": "text",
                     "visibleWhen": {"key": "mode", "equals": "own"}},
                    {"key": "mode", "label": "Mode", "type": "text"}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must reference an earlier field");
    }

    @Test
    void rejectsVisibleWhenUnknownController() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "host", "label": "Host", "type": "text",
                     "visibleWhen": {"key": "missing", "equals": "own"}}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must reference an earlier field");
    }

    @Test
    void rejectsVisibleWhenOptionMismatch() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "mode", "label": "Mode", "type": "select",
                     "options": [{"value": "own", "label": "Own"}]},
                    {"key": "host", "label": "Host", "type": "text",
                     "visibleWhen": {"key": "mode", "equals": "other"}}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be one of the options");
    }

    @Test
    void rejectsVisibleWhenTypeMismatch() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "enabled", "label": "Enabled", "type": "boolean"},
                    {"key": "host", "label": "Host", "type": "text",
                     "visibleWhen": {"key": "enabled", "equals": "yes"}}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be a boolean");
    }

    @Test
    void rejectsVisibleWhenSecretController() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "secret", "label": "Secret", "type": "text", "secret": true},
                    {"key": "host", "label": "Host", "type": "text",
                     "visibleWhen": {"key": "secret", "equals": "x"}}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must not be a secret field");
    }

    @Test
    void rejectsUnknownVisibleWhenProperty() {
        String json = """
                {
                  "schemaVersion": 1,
                  "pluginId": "test_plugin",
                  "fields": [
                    {"key": "mode", "label": "Mode", "type": "text"},
                    {"key": "host", "label": "Host", "type": "text",
                     "visibleWhen": {"key": "mode", "equals": "own", "else": "hide"}}
                  ]
                }
                """;

        assertThatThrownBy(() -> parseJson(json, "test_plugin"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unknown visibleWhen property");
    }

    private PluginConfigSchema parse(String location, String pluginId) throws Exception {
        ClassPathResource resource = new ClassPathResource(location);
        try (InputStream inputStream = resource.getInputStream()) {
            return PluginConfigSchemaParser.parse(objectMapper.readTree(inputStream), pluginId);
        }
    }

    private PluginConfigSchema parseJson(String json, String pluginId) {
        return PluginConfigSchemaParser.parse(objectMapper.readTree(json), pluginId);
    }
}
