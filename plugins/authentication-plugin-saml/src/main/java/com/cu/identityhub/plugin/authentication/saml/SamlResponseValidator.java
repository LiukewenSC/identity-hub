package com.cu.identityhub.plugin.authentication.saml;

import com.cu.identityhub.core.exception.ErrorDefinition;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationException;
import com.cu.identityhub.plugin.authentication.core.exception.AuthenticationPluginErrors;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Audience;
import org.opensaml.saml.saml2.core.AudienceRestriction;
import org.opensaml.saml.saml2.core.Conditions;
import org.opensaml.saml.saml2.core.Response;
import org.opensaml.saml.saml2.core.Status;
import org.opensaml.saml.saml2.core.StatusCode;
import org.opensaml.saml.saml2.core.Subject;
import org.opensaml.saml.saml2.core.SubjectConfirmation;
import org.opensaml.saml.saml2.core.SubjectConfirmationData;

import java.time.Instant;
import java.util.List;

/**
 * SAMLResponse 协议断言校验：状态、Issuer、Audience、Destination/Recipient、
 * InResponseTo 与时间窗口。签名校验由 {@link SamlSignatureValidator} 独立完成。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlResponseValidator {

    /** 允许的 IdP 与 SP 时钟偏差（秒）。 */
    private static final long CLOCK_SKEW_SECONDS = 60;

    /**
     * 校验响应状态、Issuer、Audience、Destination、InResponseTo 与时间窗口，并返回唯一断言。
     *
     * @param response  已解析的 SAML Response
     * @param config    当前认证源实例配置
     * @param requestId 发起登录时生成的 AuthnRequest ID
     * @return 通过协议校验的断言
     * @throws AuthenticationException 任一协议约束不满足时抛出
     */
    public Assertion validate(Response response, SamlPluginConfig config, String requestId) {
        requireSuccessStatus(response);
        requireIssuer(response.getIssuer() == null ? null : response.getIssuer().getValue(),
                config.getIdpEntityId());
        if (requestId == null || !requestId.equals(response.getInResponseTo())) {
            throw invalidState();
        }
        if (!config.getAcsUrl().equals(response.getDestination())) {
            throw invalidResponse("SAML_INVALID_DESTINATION");
        }

        List<Assertion> assertions = response.getAssertions();
        if (assertions.size() != 1) {
            throw invalidResponse("SAML_INVALID_ASSERTION");
        }
        Assertion assertion = assertions.get(0);
        requireIssuer(assertion.getIssuer() == null ? null : assertion.getIssuer().getValue(),
                config.getIdpEntityId());
        validateConditions(assertion, config);
        validateSubject(assertion, config, requestId);
        return assertion;
    }

    private void requireSuccessStatus(Response response) {
        Status status = response.getStatus();
        if (status == null || status.getStatusCode() == null
                || !StatusCode.SUCCESS.equals(status.getStatusCode().getValue())) {
            throw invalidResponse("SAML_STATUS_NOT_SUCCESS");
        }
    }

    private void requireIssuer(String actual, String expected) {
        if (actual == null || !actual.equals(expected)) {
            throw invalidResponse("SAML_INVALID_ISSUER");
        }
    }

    private void validateConditions(Assertion assertion, SamlPluginConfig config) {
        Conditions conditions = assertion.getConditions();
        if (conditions == null) {
            throw invalidResponse("SAML_INVALID_CONDITIONS");
        }
        Instant now = Instant.now();
        if (conditions.getNotBefore() != null
                && now.plusSeconds(CLOCK_SKEW_SECONDS).isBefore(conditions.getNotBefore())) {
            throw invalidResponse("SAML_ASSERTION_NOT_YET_VALID");
        }
        if (conditions.getNotOnOrAfter() != null
                && !now.minusSeconds(CLOCK_SKEW_SECONDS).isBefore(conditions.getNotOnOrAfter())) {
            throw invalidResponse("SAML_ASSERTION_EXPIRED");
        }

        boolean audienceMatches = false;
        for (AudienceRestriction restriction : conditions.getAudienceRestrictions()) {
            for (Audience audience : restriction.getAudiences()) {
                if (config.getSpEntityId().equals(audience.getURI())) {
                    audienceMatches = true;
                    break;
                }
            }
        }
        if (!audienceMatches) {
            throw invalidResponse("SAML_INVALID_AUDIENCE");
        }
    }

    private void validateSubject(Assertion assertion, SamlPluginConfig config, String requestId) {
        Subject subject = assertion.getSubject();
        if (subject == null || subject.getNameID() == null
                || subject.getNameID().getValue() == null
                || subject.getNameID().getValue().isBlank()) {
            throw invalidResponse("SAML_INVALID_NAME_ID");
        }

        Instant now = Instant.now();
        boolean confirmed = false;
        for (SubjectConfirmation confirmation : subject.getSubjectConfirmations()) {
            if (!SubjectConfirmation.METHOD_BEARER.equals(confirmation.getMethod())) {
                continue;
            }
            SubjectConfirmationData data = confirmation.getSubjectConfirmationData();
            if (data == null) {
                continue;
            }
            if (!config.getAcsUrl().equals(data.getRecipient())) {
                continue;
            }
            if (!requestId.equals(data.getInResponseTo())) {
                continue;
            }
            if (data.getNotOnOrAfter() != null
                    && !now.minusSeconds(CLOCK_SKEW_SECONDS).isBefore(data.getNotOnOrAfter())) {
                continue;
            }
            confirmed = true;
            break;
        }
        if (!confirmed) {
            throw invalidResponse("SAML_INVALID_SUBJECT_CONFIRMATION");
        }
    }

    private AuthenticationException invalidState() {
        return AuthenticationException.invalidRequest(AuthenticationPluginErrors.INVALID_PROTOCOL_STATE);
    }

    private AuthenticationException invalidResponse(String wireCode) {
        return AuthenticationException.failed(new ErrorDefinition(wireCode, "Invalid SAML response"));
    }
}
