package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.StoredFileView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 文件存储共享契约：三种后端运行同一套用例，在内容、元数据语义与错误类别上保持一致。
 *
 * @author kewen
 * @since 2026-12-15
 */
abstract class FileStorageContractTest {

    /**
     * 返回被测文件服务。
     *
     * @return 文件服务
     */
    protected abstract FileStorageService service();

    /** 清理后端状态（每个用例前调用）。 */
    protected abstract void resetStorage();

    @BeforeEach
    void resetContractState() {
        resetStorage();
    }

    /** 合法 png 魔数开头的内容。 */
    static byte[] pngContent() {
        byte[] magic = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        byte[] payload = "contract-png-payload".getBytes(StandardCharsets.UTF_8);
        byte[] content = Arrays.copyOf(magic, magic.length + payload.length);
        System.arraycopy(payload, 0, content, magic.length, payload.length);
        return content;
    }

    /** 构造头像写入命令。 */
    StoreFileCommand avatarCommand(byte[] content, String originalName, long uploadedBy) {
        return new StoreFileCommand(
                new ByteArrayInputStream(content), originalName, "user-avatar", uploadedBy, (long) content.length);
    }

    @Test
    void storeAndOpenRoundTripPreservesBytesAndMetadata() throws Exception {
        byte[] content = pngContent();
        StoredFileView view = service().store(avatarCommand(content, "avatar.png", 42L));

        assertThat(view.contentType()).isEqualTo("image/png");
        assertThat(view.sizeBytes()).isEqualTo(content.length);
        assertThat(view.bizType()).isEqualTo("user-avatar");
        assertThat(view.uploadedBy()).isEqualTo(42L);
        assertThat(view.sha256()).isEqualTo(
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)));

        byte[][] captured = new byte[1][];
        StoredFileView[] viewed = new StoredFileView[1];
        service().read(view.id(), (file, input) -> {
            viewed[0] = file;
            captured[0] = readAll(input);
        });
        assertThat(viewed[0]).isEqualTo(view);
        assertThat(captured[0]).isEqualTo(content);
        assertThat(service().getMetadata(view.id())).contains(view);
    }

    @Test
    void disguisedContentIsRejectedBySniffing() {
        byte[] fake = "this is not an image".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service().store(avatarCommand(fake, "photo.png", 1L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("CONTENT_TYPE_NOT_ALLOWED"));
    }

    @Test
    void svgContentIsRejected() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\"></svg>".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service().store(avatarCommand(svg, "icon.svg", 1L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("CONTENT_TYPE_NOT_ALLOWED"));
    }

    @Test
    void unknownBizTypeIsRejected() {
        StoreFileCommand command = new StoreFileCommand(
                new ByteArrayInputStream(pngContent()), "x.png", "no-such-biz", 1L, null);
        assertThatThrownBy(() -> service().store(command))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("BIZ_TYPE_NOT_CONFIGURED"));
    }

    @Test
    void oversizedContentIsRejected() {
        // 头像默认策略上限 5 MiB：构造刚好越界的流（png 魔数开头 + 填充）。
        byte[] oversized = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(pngContent(), 0, oversized, 0, 8);
        assertThatThrownBy(() -> service().store(avatarCommand(oversized, "big.png", 1L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("FILE_TOO_LARGE"));
    }

    @Test
    void traversalOriginalNameIsSanitized() {
        StoredFileView view = service().store(avatarCommand(pngContent(), "../../evil.png", 7L));
        assertThat(view.originalName()).isEqualTo("evil.png");
        assertThat(view.originalName()).doesNotContain("/");
    }

    @Test
    void notFoundSemanticsAreUniformAndDoNotLeakStorageKey() {
        long missingId = 999_999_999L;
        assertThat(service().getMetadata(missingId)).isEmpty();
        assertThatThrownBy(() -> service().read(missingId, (file, input) -> { }))
                .isInstanceOfSatisfying(BusinessException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("FILE_NOT_FOUND");
                    assertThat(e.getMessage()).doesNotContain("files/");
                });
        assertThatThrownBy(() -> service().delete(missingId))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("FILE_NOT_FOUND"));
    }

    @Test
    void deleteMakesFileUnreadableAndSecondDeleteFails() throws Exception {
        StoredFileView view = service().store(avatarCommand(pngContent(), "a.png", 3L));
        service().delete(view.id());

        assertThat(service().getMetadata(view.id())).isEmpty();
        assertThatThrownBy(() -> service().read(view.id(), (file, input) -> { }))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("FILE_NOT_FOUND"));
        assertThatThrownBy(() -> service().delete(view.id()))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getCode()).isEqualTo("FILE_NOT_FOUND"));
    }

    /** 读尽流并返回字节。 */
    private byte[] readAll(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        input.transferTo(out);
        return out.toByteArray();
    }
}
