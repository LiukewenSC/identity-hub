package com.cu.identityhub.core.image;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 位图嗅探与摘要测试：只按魔数判定，文本类内容（SVG/HTML）一律不命中。
 *
 * @author kewen
 * @since 2026-12-16
 */
class ImageContentSnifferTest {

    @Test
    void sniffsPngJpegAndWebpByMagicBytes() {
        assertEquals(Optional.of("image/png"), ImageContentSniffer.sniffContentType(
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00}));
        assertEquals(Optional.of("image/jpeg"), ImageContentSniffer.sniffContentType(
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0}));
        assertEquals(Optional.of("image/webp"), ImageContentSniffer.sniffContentType(
                new byte[]{0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50}));
    }

    @Test
    void rejectsSvgHtmlTextShortAndNullContent() {
        assertTrue(ImageContentSniffer.sniffContentType(
                "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertTrue(ImageContentSniffer.sniffContentType(
                "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8)).isEmpty());
        assertTrue(ImageContentSniffer.sniffContentType(new byte[]{(byte) 0x89, 0x50}).isEmpty());
        assertTrue(ImageContentSniffer.sniffContentType(null).isEmpty());
        assertTrue(ImageContentSniffer.sniffContentType(new byte[0]).isEmpty());
    }

    @Test
    void sha256HexMatchesKnownVector() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ImageContentSniffer.sha256Hex("abc".getBytes(StandardCharsets.UTF_8)));
        assertEquals(64, ImageContentSniffer.sha256Hex(null).length());
    }
}
