package com.cu.identityhub.plugin.application.saml;

import java.util.concurrent.atomic.AtomicBoolean;
import org.opensaml.core.config.InitializationException;
import org.opensaml.core.config.InitializationService;

/**
 * OpenSAML 全局初始化引导：Builder、Marshaller、Unmarshaller 与签名校验
 * 都必须先完成 OpenSAML 初始化。该方法幂等，可供插件启动与测试复用。
 *
 * @author kewen
 * @since 2026-12-07
 */
public final class SamlOpenSamlBootstrap {

    /** 是否已完成初始化。 */
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    private SamlOpenSamlBootstrap() {
    }

    /**
     * 幂等地完成 OpenSAML 全局初始化。
     *
     * @throws IllegalStateException OpenSAML 初始化失败时抛出
     */
    public static void initialize() {
        if (INITIALIZED.get()) {
            return;
        }
        synchronized (SamlOpenSamlBootstrap.class) {
            if (INITIALIZED.get()) {
                return;
            }
            try {
                InitializationService.initialize();
                INITIALIZED.set(true);
            } catch (InitializationException e) {
                throw new IllegalStateException("Unable to initialize OpenSAML", e);
            }
        }
    }
}
