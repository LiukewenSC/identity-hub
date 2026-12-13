package com.cu.identityhub.host.userdirectory.internal;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.userdirectory.UpdateUserPolicyCommand;
import com.cu.identityhub.host.userdirectory.UserDirectoryErrors;
import com.cu.identityhub.host.userdirectory.UserPolicy;
import com.cu.identityhub.host.userdirectory.UserPolicyService;
import com.cu.identityhub.host.userdirectory.internal.repository.UdSettingRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 全局用户策略默认实现：从通用配置表解释策略键，
 * 更新时先整组校验（表达式可编译、数值在界内）再单事务写入全部键。
 *
 * @author kewen
 * @since 2026-12-12
 */
public final class DefaultUserPolicyService implements UserPolicyService {

    /** 密码强度表达式配置键。 */
    private static final String KEY_PASSWORD_REGEX = "user.password.regex";

    /** 密码有效期天数配置键。 */
    private static final String KEY_PASSWORD_VALIDITY_DAYS = "user.password.validityDays";

    /** 登录失败窗口分钟数配置键。 */
    private static final String KEY_LOCK_WINDOW_MINUTES = "user.lock.windowMinutes";

    /** 登录失败阈值次数配置键。 */
    private static final String KEY_LOCK_MAX_FAILURES = "user.lock.maxFailures";

    /** 锁定时长分钟数配置键。 */
    private static final String KEY_LOCK_DURATION_MINUTES = "user.lock.durationMinutes";

    /** 默认密码强度表达式：至少 6 位。 */
    private static final String DEFAULT_PASSWORD_REGEX = ".{6,}";

    /** 密码有效期天数上限（10 年）。 */
    private static final int MAX_VALIDITY_DAYS = 3650;

    /** 登录失败窗口分钟数上限（1 天）。 */
    private static final int MAX_WINDOW_MINUTES = 1440;

    /** 登录失败阈值次数上限。 */
    private static final int MAX_FAILURES = 100;

    /** 锁定时长分钟数上限（7 天）。 */
    private static final int MAX_DURATION_MINUTES = 10080;

    /** 密码强度表达式最大长度，避免超长表达式进入匹配路径。 */
    private static final int MAX_REGEX_LENGTH = 1024;

    /** 通用配置仓储。 */
    private final UdSettingRepository settingRepository;

    /** 编程式事务模板，保证整组写入原子性。 */
    private final TransactionTemplate transactionTemplate;

    public DefaultUserPolicyService(UdSettingRepository settingRepository,
                                    PlatformTransactionManager transactionManager) {
        this.settingRepository = settingRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public UserPolicy getPolicy() {
        // 键缺失或内容不可解析时回落到默认值，数值段默认关闭，保证老库与新键共存时行为不变。
        return new UserPolicy(
                settingRepository.findValue(KEY_PASSWORD_REGEX).filter(value -> !value.isBlank())
                        .orElse(DEFAULT_PASSWORD_REGEX),
                parseIntOrDefault(KEY_PASSWORD_VALIDITY_DAYS, 0),
                parseIntOrDefault(KEY_LOCK_WINDOW_MINUTES, 0),
                parseIntOrDefault(KEY_LOCK_MAX_FAILURES, 0),
                parseIntOrDefault(KEY_LOCK_DURATION_MINUTES, 0));
    }

    @Override
    public UserPolicy updatePolicy(UpdateUserPolicyCommand command) {
        if (command == null) {
            throw new BusinessException(UserDirectoryErrors.INVALID_FIELD, "policy: REQUIRED");
        }
        validate(command);
        transactionTemplate.executeWithoutResult(status -> {
            settingRepository.upsertValue(KEY_PASSWORD_REGEX, command.passwordRegex());
            settingRepository.upsertValue(KEY_PASSWORD_VALIDITY_DAYS, String.valueOf(command.passwordValidityDays()));
            settingRepository.upsertValue(KEY_LOCK_WINDOW_MINUTES, String.valueOf(command.lockWindowMinutes()));
            settingRepository.upsertValue(KEY_LOCK_MAX_FAILURES, String.valueOf(command.lockMaxFailures()));
            settingRepository.upsertValue(KEY_LOCK_DURATION_MINUTES, String.valueOf(command.lockDurationMinutes()));
        });
        return getPolicy();
    }

    /** 整组校验：先于任何写入，任一字段非法则整单拒绝，不留下半截策略。 */
    private void validate(UpdateUserPolicyCommand command) {
        String regex = command.passwordRegex();
        if (regex == null || regex.isBlank()) {
            throw new BusinessException(UserDirectoryErrors.INVALID_FIELD, "passwordRegex: REQUIRED");
        }
        if (regex.length() > MAX_REGEX_LENGTH) {
            throw new BusinessException(UserDirectoryErrors.INVALID_FIELD, "passwordRegex: TOO_LONG");
        }
        try {
            Pattern.compile(regex);
        } catch (PatternSyntaxException e) {
            throw new BusinessException(UserDirectoryErrors.INVALID_FIELD, "passwordRegex: INVALID_PATTERN");
        }
        requireRange("passwordValidityDays", command.passwordValidityDays(), 0, MAX_VALIDITY_DAYS);
        requireRange("lockWindowMinutes", command.lockWindowMinutes(), 0, MAX_WINDOW_MINUTES);
        requireRange("lockMaxFailures", command.lockMaxFailures(), 0, MAX_FAILURES);
        requireRange("lockDurationMinutes", command.lockDurationMinutes(), 0, MAX_DURATION_MINUTES);
    }

    private void requireRange(String field, int value, int min, int max) {
        if (value < min || value > max) {
            throw new BusinessException(UserDirectoryErrors.INVALID_FIELD, field + ": OUT_OF_RANGE");
        }
    }

    private int parseIntOrDefault(String key, int defaultValue) {
        return settingRepository.findValue(key)
                .map(value -> {
                    try {
                        return Integer.parseInt(value.trim());
                    } catch (NumberFormatException e) {
                        return defaultValue;
                    }
                })
                .orElse(defaultValue);
    }
}
