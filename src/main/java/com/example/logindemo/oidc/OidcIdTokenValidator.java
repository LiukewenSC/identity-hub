package com.example.logindemo.oidc;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.text.ParseException;
import java.time.Instant;
import java.util.Date;

/**
 * OIDC ID Token 校验器：验证签名、issuer、audience、过期时间、sub 与 nonce。
 *
 * @author kewen
 * @since 2026-12-05
 */
@Service
public class OidcIdTokenValidator {

    /** 本地 OIDC 客户端配置。 */
    private final AppProperties.Oidc properties;

    /** 用于按 kid 获取 JWKS 公钥的客户端。 */
    private final OidcJwksClient jwksClient;

    @Autowired
    public OidcIdTokenValidator(AppProperties appProperties, OidcJwksClient jwksClient) {
        this(appProperties.getOidc(), jwksClient);
    }

    OidcIdTokenValidator(AppProperties.Oidc properties, OidcJwksClient jwksClient) {
        this.properties = properties;
        this.jwksClient = jwksClient;
    }

    /** 校验 ID Token，全部通过后返回其声明集合。 */
    public JWTClaimsSet validate(String idToken, String expectedNonce) {
        try {
            SignedJWT jwt = SignedJWT.parse(idToken);
            JWSHeader header = jwt.getHeader();
            if (!JWSAlgorithm.RS256.equals(header.getAlgorithm()) || header.getKeyID() == null) {
                throw new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN);
            }
            RSAKey key = jwksClient.getRsaKey(header.getKeyID());
            if (!jwt.verify(new RSASSAVerifier(key))) {
                throw new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN);
            }

            JWTClaimsSet claims = jwt.getJWTClaimsSet();
            Instant now = Instant.now();
            if (!properties.getIssuer().equals(claims.getIssuer())
                    || claims.getAudience() == null
                    || !claims.getAudience().contains(properties.getClientId())
                    || claims.getExpirationTime() == null
                    || claims.getExpirationTime().before(new Date(now.toEpochMilli()))
                    || claims.getSubject() == null
                    || claims.getSubject().isBlank()
                    || !expectedNonce.equals(claims.getStringClaim("nonce"))) {
                throw new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN);
            }
            return claims;
        } catch (BusinessException e) {
            throw e;
        } catch (ParseException | JOSEException | RuntimeException e) {
            throw new BusinessException(ErrorCode.OIDC_INVALID_ID_TOKEN);
        }
    }
}
