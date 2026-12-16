package com.cu.identityhub.core.image;

import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 插件默认图读取测试：合法位图资源命中、缺失与文本资源降级为空。
 *
 * @author kewen
 * @since 2026-12-16
 */
class PluginDefaultImageReaderTest {

    @Test
    void readsPngResourceByBeanClassloader() {
        Optional<PluginDefaultImage> image =
                PluginDefaultImageReader.readDefaultImage(this, "test-image.png");

        assertTrue(image.isPresent());
        assertEquals("image/png", image.get().contentType());
        assertEquals(64, image.get().sha256Hex().length());
        assertEquals(ImageContentSniffer.sha256Hex(image.get().content()), image.get().sha256Hex());
    }

    @Test
    void returnsEmptyForMissingBlankAndNonImageResources() {
        assertTrue(PluginDefaultImageReader.readDefaultImage(this, "no-such-image.png").isEmpty());
        assertTrue(PluginDefaultImageReader.readDefaultImage(this, "test-text.txt").isEmpty());
        assertTrue(PluginDefaultImageReader.readDefaultImage(this, " ").isEmpty());
        assertTrue(PluginDefaultImageReader.readDefaultImage(this, null).isEmpty());
        assertTrue(PluginDefaultImageReader.readDefaultImage(null, "test-image.png").isEmpty());
    }
}
