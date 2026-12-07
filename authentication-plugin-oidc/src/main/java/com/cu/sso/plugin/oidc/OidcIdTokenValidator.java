package com.cu.sso.plugin.oidc;

import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.text.ParseException;
import java.time.Instant;
import java.util.Date;

/**
 * OIDC ID Token 校验器：验证签名、issuer、audience、过期时间、sub 与 nonce。
 *
 * @author kewen
 * @since 2026-12-05
 */
public class OidcIdTokenValidator {

    /** 用于按 kid 获取 JWKS 公钥的客户端。 */
    private final OidcJwksClient jwksClient;

    public OidcIdTokenValidator(OidcJwksClient jwksClient) {
        this.jwksClient = jwksClient;
    }

    /**
     * 校验 ID Token，全部通过后返回其声明集合。
     *
     * @throws AuthenticationPluginException 签名或声明校验失败时抛出
     */
    public JWTClaimsSet validate(OidcPluginConfig config, String idToken, String expectedNonce) {
        try {
            SignedJWT jwt = SignedJWT.parse(idToken);
            JWSHeader header = jwt.getHeader();
            if (!JWSAlgorithm.RS256.equals(header.getAlgorithm()) || header.getKeyID() == null) {
                throw new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "OIDC_INVALID_ID_TOKEN");
            }
            RSAKey key = jwksClient.getRsaKey(config, header.getKeyID());
            if (!jwt.verify(new RSASSAVerifier(key))) {
                throw new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "OIDC_INVALID_ID_TOKEN");
            }

            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Instant now = Instant.now();
            if (!config.getIssuer().equals(claims.getIssuer())
                    || claims.getAudience() == null
                    || !claims.getAudience().contains(config.getClientId())
                    || claims.getExpirationTime() == null
                    || claims.getExpirationTime().before(new Date(now.toEpochMilli()))
                    || claims.getSubject() == null
                    || claims.getSubject().isBlank()
                    || !expectedNonce.equals(claims.getStringClaim("nonce"))) {
                throw new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "OIDC_INVALID_ID_TOKEN");
            }
            return claims;
        } catch (AuthenticationPluginException e) {
            throw e;
        } catch (ParseException | JOSEException | RuntimeException e) {
            throw new AuthenticationPluginException(PluginErrorCode.AUTHENTICATION_FAILED, "OIDC_INVALID_ID_TOKEN");
        }
    }
}
