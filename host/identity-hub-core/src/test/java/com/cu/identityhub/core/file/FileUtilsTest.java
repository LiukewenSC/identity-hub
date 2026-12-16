package com.cu.identityhub.core.file;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件公共工具测试：classpath 图片读取、位图魔数嗅探（含拒绝文本类内容）与摘要。
 *
 * @author kewen
 * @since 2026-12-16
 */
class FileUtilsTest {

    @Test
    void readsPngResourceByAnchorClassloader() {
        Optional<ImageContent> image = FileUtils.readClasspathImage(FileUtilsTest.class, "test-image.png");

        assertTrue(image.isPresent());
        assertEquals("image/png", image.get().contentType());
        assertEquals(64, image.get().sha256Hex().length());
        assertEquals(FileUtils.sha256Hex(image.get().content()), image.get().sha256Hex());
    }

    @Test
    void returnsEmptyForMissingBlankAndNonImageResources() {
        assertTrue(FileUtils.readClasspathImage(FileUtilsTest.class, "no-such-image.png").isEmpty());
        assertTrue(FileUtils.readClasspathImage(FileUtilsTest.class, "test-text.txt").isEmpty());
        assertTrue(FileUtils.readClasspathImage(FileUtilsTest.class, " ").isEmpty());
        assertTrue(FileUtils.readClasspathImage(FileUtilsTest.class, null).isEmpty());
        assertTrue(FileUtils.readClasspathImage(null, "test-image.png").isEmpty());
        assertTrue(FileUtils.readClasspathResource(null, "test-image.png").isEmpty());
    }

    @Test
    void sniffsPngJpegAndWebpByMagicBytes() {
        assertEquals(Optional.of("image/png"), FileUtils.sniffImageContentType(
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00}));
        assertEquals(Optional.of("image/jpeg"), FileUtils.sniffImageContentType(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}));
        assertEquals(Optional.of("image/webp"), FileUtils.sniffImageContentType(
                new byte[]{0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50}));
    }

    @Test
    void rejectsSvgHtmlTextShortAndNullContent() {
        assertTrue(FileUtils.sniffImageContentType(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertTrue(FileUtils.sniffImageContentType(
                "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertTrue(FileUtils.sniffImageContentType(new byte[]{(byte) 0x89, 0x50}).isEmpty());
        assertTrue(FileUtils.sniffImageContentType(null).isEmpty());
        assertTrue(FileUtils.sniffImageContentType(new byte[0]).isEmpty());
    }

    @Test
    void sha256HexMatchesKnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                FileUtils.sha256Hex("abc".getBytes(StandardCharsets.UTF_8)));
        assertEquals(64, FileUtils.sha256Hex(null).length());
    }
}
