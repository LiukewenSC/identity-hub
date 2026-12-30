package com.cu.identityhub.host.dictionary.internal.strategy;

import com.cu.identityhub.host.dictionary.DictionaryErrors;
import com.cu.identityhub.host.dictionary.DictionaryException;
import com.cu.identityhub.host.dictionary.DictionaryMaskConfig;
import com.cu.identityhub.host.dictionary.DictionaryMaskStrategy;
import org.springframework.core.annotation.AnnotationAwareOrderComparator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 展示脱敏规则解析组件：按顺序收集规则策略，负责规则类型查找、配置规范化与脱敏调用；
 * 未注册规则类型、配置缺失或执行失败时抛出业务异常，不回退明文。
 *
 * @author kewen
 * @since 2026-12-31
 */
public final class DictionaryMaskResolver {

    /** 按优先级排序的规则策略，高优先级在前。 */
    private final List<DictionaryMaskStrategy> strategies;

    /**
     * 创建解析组件并排序策略。
     *
     * @param strategies 容器内全部规则策略
     */
    public DictionaryMaskResolver(List<DictionaryMaskStrategy> strategies) {
        List<DictionaryMaskStrategy> collected = new ArrayList<>();
        if (strategies != null) {
            for (DictionaryMaskStrategy strategy : strategies) {
                if (strategy != null) {
                    collected.add(strategy);
                }
            }
        }
        AnnotationAwareOrderComparator.sort(collected);
        this.strategies = Collections.unmodifiableList(collected);
    }

    /**
     * 校验并规范化写入的规则配置；规则类型去空白转大写并匹配已注册策略。
     *
     * @param config 原始规则配置
     * @return 规范化后的规则配置
     * @throws DictionaryException 规则类型缺失、未注册或配置不合法时抛出
     */
    public DictionaryMaskConfig normalize(DictionaryMaskConfig config) {
        if (config == null) {
            throw displayInvalid("MISSING");
        }
        String type = normalizeType(config.type());
        if (type == null) {
            throw displayInvalid("TYPE_REQUIRED");
        }
        DictionaryMaskStrategy strategy = findStrategy(type);
        if (strategy == null) {
            throw displayInvalid("UNSUPPORTED_RULE");
        }
        try {
            DictionaryMaskConfig normalized = strategy.normalize(
                    new DictionaryMaskConfig(type, config.prefix(), config.suffix()));
            if (normalized == null) {
                throw displayInvalid("INVALID");
            }
            return new DictionaryMaskConfig(type, normalized.prefix(), normalized.suffix());
        } catch (DictionaryException e) {
            if (DictionaryErrors.DISPLAY_CONFIG_INVALID.code().equals(e.getCode())) {
                throw e;
            }
            throw displayInvalid("INVALID");
        } catch (RuntimeException e) {
            throw displayInvalid("INVALID");
        }
    }

    /**
     * 对真实值执行脱敏；读取路径的配置缺失、配置损坏、规则未注册或策略异常统一按脱敏失败关闭。
     *
     * @param config 规则配置
     * @param value  原始明文
     * @return 脱敏字符串
     * @throws DictionaryException 脱敏不可用时抛出
     */
    public String mask(DictionaryMaskConfig config, String value) {
        if (config == null) {
            throw maskFailed();
        }
        try {
            DictionaryMaskConfig normalized = normalize(config);
            DictionaryMaskStrategy strategy = findStrategy(normalized.type());
            if (strategy == null) {
                throw maskFailed();
            }
            return strategy.mask(normalized, value);
        } catch (DictionaryException e) {
            if (DictionaryErrors.MASK_FAILED.code().equals(e.getCode())) {
                throw e;
            }
            throw maskFailed();
        } catch (RuntimeException e) {
            throw maskFailed();
        }
    }

    private DictionaryMaskStrategy findStrategy(String normalizedType) {
        for (DictionaryMaskStrategy strategy : strategies) {
            String strategyType = normalizeType(strategy.type());
            if (normalizedType.equals(strategyType)) {
                return strategy;
            }
        }
        return null;
    }

    private static String normalizeType(String rawType) {
        if (rawType == null || rawType.trim().isEmpty()) {
            return null;
        }
        return rawType.trim().toUpperCase(Locale.ROOT);
    }

    private static DictionaryException displayInvalid(String code) {
        return new DictionaryException(DictionaryErrors.DISPLAY_CONFIG_INVALID, "maskConfig",
                "maskConfig: " + code);
    }

    private static DictionaryException maskFailed() {
        return new DictionaryException(DictionaryErrors.MASK_FAILED, "maskConfig", "mask operation failed");
    }
}
