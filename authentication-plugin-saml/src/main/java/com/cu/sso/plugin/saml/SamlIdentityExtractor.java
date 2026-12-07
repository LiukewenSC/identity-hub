package com.cu.sso.plugin.saml;

import com.cu.sso.plugin.core.host.ExternalIdentityResolver;
import com.cu.sso.plugin.core.model.AuthenticatedPrincipal;
import com.cu.sso.plugin.core.model.AuthenticationPluginException;
import com.cu.sso.plugin.core.model.AuthenticationPluginInstanceView;
import com.cu.sso.plugin.core.model.PluginErrorCode;
import org.opensaml.core.xml.XMLObject;
import org.opensaml.saml.saml2.core.Assertion;
import org.opensaml.saml.saml2.core.Attribute;
import org.opensaml.saml.saml2.core.AttributeStatement;
import org.opensaml.saml.saml2.core.Subject;

import java.util.Optional;

/**
 * SAML 身份提取：NameID 是本地账号映射的唯一协议主体；
 * 展示名只作为认证结果的展示增强。
 *
 * @author kewen
 * @since 2026-12-07
 */
public class SamlIdentityExtractor {

    /**
     * 读取断言中的 NameID，作为本地账号映射的协议主体。
     *
     * @param assertion 已通过签名与协议校验的断言
     * @return 非空的 NameID 值
     * @throws AuthenticationPluginException NameID 缺失或为空白时抛出
     */
    public String extractNameId(Assertion assertion) {
        Subject subject = assertion.getSubject();
        if (subject == null || subject.getNameID() == null
                || subject.getNameID().getValue() == null
                || subject.getNameID().getValue().isBlank()) {
            throw invalidNameId();
        }
        return subject.getNameID().getValue();
    }

    /** 读取指定 SAML 属性的第一个非空文本值；不存在时返回 null。 */
    public String extractAttribute(Assertion assertion, String attributeName) {
        if (attributeName == null || attributeName.isBlank()) {
            return null;
        }
        for (AttributeStatement statement : assertion.getAttributeStatements()) {
            for (Attribute attribute : statement.getAttributes()) {
                if (!attributeName.equals(attribute.getName())) {
                    continue;
                }
                for (XMLObject value : attribute.getAttributeValues()) {
                    if (value.getDOM() == null) {
                        continue;
                    }
                    String text = value.getDOM().getTextContent();
                    if (text != null && !text.isBlank()) {
                        return text.trim();
                    }
                }
            }
        }
        return null;
    }

    /**
     * 把 NameID 解析为本地账号；映射关系由宿主统一维护，插件不做兜底注册。
     *
     * @param instanceView 当前认证源实例视图
     * @param nameId       断言携带的协议主体
     * @param resolver     宿主提供的本地账号解析器
     * @return 认证产出的本地账号引用
     * @throws AuthenticationPluginException 本地账号不存在或不可用时抛出
     */
    public AuthenticatedPrincipal resolveLocalUser(AuthenticationPluginInstanceView instanceView,
                                                   String nameId,
                                                   ExternalIdentityResolver resolver) {
        Optional<AuthenticatedPrincipal> principal = resolver.resolve(instanceView, nameId);
        return principal.orElseThrow(() -> new AuthenticationPluginException(
                PluginErrorCode.AUTHENTICATION_FAILED, "AUTHENTICATION_FAILED"));
    }

    private AuthenticationPluginException invalidNameId() {
        return new AuthenticationPluginException(
                PluginErrorCode.AUTHENTICATION_FAILED, "SAML_INVALID_NAME_ID");
    }
}
