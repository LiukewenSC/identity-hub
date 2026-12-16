package com.cu.identityhub.plugin.application.saml;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/**
 * Redirect 解压上限测试：高压缩比载荷不得在解压阶段无限膨胀（zip 炸弹），
 * AuthnRequest 与 LogoutRequest 两条 Redirect 路径共用同一解压入口，故在此集中覆盖。
 *
 * @author kewen
 * @since 2026-12-16
 */
class SamlXmlSupportTest {

    /** 解压上限（与 SamlXmlSupport 的 MAX_INFLATED_BYTES 口径一致）。 */
    private static final int MAX_INFLATED_BYTES = 256 * 1024;

    @Test
    void inflateRoundTripsPayloadWithinLimit() {
        String payload = "<LogoutRequest>ok</LogoutRequest>";

        assertThat(SamlXmlSupport.inflateAndBase64Decode(SamlXmlSupport.deflateAndBase64Encode(payload)))
                .isEqualTo(payload);
    }

    @Test
    void inflateAcceptsPayloadExactlyAtLimit() {
        String payload = "a".repeat(MAX_INFLATED_BYTES);

        assertThat(SamlXmlSupport.inflateAndBase64Decode(SamlXmlSupport.deflateAndBase64Encode(payload)))
                .hasSize(MAX_INFLATED_BYTES);
    }

    @Test
    void inflateRejectsZipBombExceedingLimit() {
        // 单字符重复使压缩后体积很小、解压后远超上限，正是 zip 炸弹形态；超限必须整体拒绝而非截断。
        String payload = "a".repeat(MAX_INFLATED_BYTES + 1);

        assertThatThrownBy(() -> SamlXmlSupport.inflateAndBase64Decode(
                SamlXmlSupport.deflateAndBase64Encode(payload)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
