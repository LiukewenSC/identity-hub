package com.cu.sso.server.service.impl;

import com.cu.sso.server.config.AppProperties;
import com.cu.sso.server.model.OAuthApplication;
import com.cu.sso.server.model.OAuthCode;
import com.cu.sso.server.repository.OAuthApplicationRepository;
import com.cu.sso.server.repository.OAuthCodeRepository;
import com.cu.sso.user.directory.UserAccountView;
import com.cu.sso.user.directory.UserDirectory;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证授权码换 Token 与 userinfo 通过用户目录加载用户声明。
 *
 * @author kewen
 * @since 2026-12-06
 */
class OAuthServiceImplTest {

    @Test
    void userInfoClaimsComeFromUserDirectory() {
        OAuthApplicationRepository applicationRepository = mock(OAuthApplicationRepository.class);
        OAuthCodeRepository codeRepository = mock(OAuthCodeRepository.class);
        UserDirectory userDirectory = mock(UserDirectory.class);
        OAuthServiceImpl service = new OAuthServiceImpl(
                applicationRepository, codeRepository, userDirectory, new AppProperties());

        OAuthApplication application = new OAuthApplication();
        application.setClientId("demo_app");
        application.setClientSecret("demo_secret");
        OAuthCode code = new OAuthCode();
        code.setClientId("demo_app");
        code.setUdAccountUuid("usr_admin_001");
        code.setRedirectUri("/sp/callback");
        when(applicationRepository.findByClientId("demo_app")).thenReturn(Optional.of(application));
        when(codeRepository.consumeCode("code-1")).thenReturn(Optional.of(code));
        when(userDirectory.findByUuid("usr_admin_001")).thenReturn(Optional.of(
                new UserAccountView("usr_admin_001", "admin", "Administrator",
                        "admin@example.com", "13800000001", true, false, false)));

        Map<String, Object> tokenResponse = service.exchangeToken(
                "authorization_code", "code-1", "demo_app", "demo_secret", null);
        String accessToken = (String) tokenResponse.get("access_token");

        Map<String, Object> claims = service.getUserInfo(accessToken);

        assertThat(claims).containsEntry("sub", "usr_admin_001");
        assertThat(claims).containsEntry("preferred_username", "admin");
        assertThat(claims).containsEntry("name", "Administrator");
        assertThat(claims).containsEntry("email", "admin@example.com");
        assertThat(claims).containsEntry("phone_number", "13800000001");
    }
}
