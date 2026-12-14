package com.cu.identityhub.core.mq;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证消息主题的格式约束与版本段要求。
 *
 * @author kewen
 * @since 2026-12-14
 */
class TopicNamesTest {

    @Test
    void acceptsLowercaseVersionedTopic() {
        assertEquals("audit.login.v1", TopicNames.requireValid("audit.login.v1"));
        assertEquals("audit-login-v2", TopicNames.requireValid("audit-login-v2"));
        assertEquals("mail.v1", TopicNames.requireValid("mail.v1"));
    }

    @Test
    void rejectsMissingTopic() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid(null));
    }

    @Test
    void rejectsBlankTopic() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("  "));
    }

    @Test
    void rejectsTooLongTopic() {
        String topic = "a".repeat(198) + ".v1";
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid(topic));
    }

    @Test
    void rejectsSingleSegmentTopic() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("v1"));
    }

    @Test
    void rejectsUppercaseTopic() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("Audit.login.v1"));
    }

    @Test
    void rejectsUnderscore() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("audit_login.v1"));
    }

    @Test
    void rejectsEmptySegment() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("audit..login.v1"));
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid(".audit.v1"));
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("audit.v1."));
    }

    @Test
    void rejectsMissingVersionSegment() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("audit.login"));
    }

    @Test
    void rejectsNonNumericVersion() {
        assertThrows(IllegalArgumentException.class, () -> TopicNames.requireValid("audit.login.va"));
    }
}
