package com.cu.identityhub.portal.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.userdirectory.BindAvatarCommand;
import com.cu.identityhub.host.userdirectory.UserDirectory;
import com.cu.identityhub.host.userdirectory.UserManagement;
import com.cu.identityhub.host.userdirectory.UserView;
import com.cu.identityhub.kernel.internalclient.InternalAppEnd;
import com.cu.identityhub.kernel.internalclient.InternalAppLoginClient;
import com.cu.identityhub.kernel.internalclient.InternalAppSession;
import com.cu.identityhub.kernel.web.error.GlobalExceptionHandler;
import com.cu.identityhub.kernel.web.filter.FilterTestSupport;
import com.cu.identityhub.portal.security.PortalSessionFilter;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.util.Optional;

/**
 * 验证门户头像上传绑定、取流响应头与未登录拒绝。
 *
 * @author kewen
 * @since 2026-12-15
 */
class PortalAvatarControllerTest {

    /** 用户目录模拟。 */
    private UserDirectory userDirectory;

    /** 用户管理模拟。 */
    private UserManagement userManagement;

    /** 文件服务模拟。 */
    private FileStorageService fileStorageService;

    /** 登录客户端模拟（会话校验）。 */
    private InternalAppLoginClient loginClient;

    @BeforeEach
    void setUp() {
        userDirectory = mock(UserDirectory.class);
        userManagement = mock(UserManagement.class);
        fileStorageService = mock(FileStorageService.class);
        // 会话 userId 缺失时按工号回查目录（7 号用户，当前无头像）。
        when(userDirectory.findByEmployeeNo("E0002")).thenReturn(Optional.of(
                new UserView(7L, "E0002", "user2", "User Two", null, null, true, false, false, null)));
        when(userDirectory.findById(7L)).thenReturn(Optional.of(
                new UserView(7L, "E0002", "user2", "User Two", null, null, true, false, false, 555L)));

        loginClient = mock(InternalAppLoginClient.class);
        InternalAppSession session = new InternalAppSession();
        session.setSub("E0002");
        session.setName("User Two");
        when(loginClient.validateSession(eq(InternalAppEnd.PORTAL), anyString()))
                .thenAnswer(invocation -> "good-session".equals(invocation.getArgument(1))
                        ? Optional.of(session)
                        : Optional.empty());
    }

    @Test
    void unauthenticatedAvatarRequestIsRejected() throws Exception {
        mvc().perform(get("/api/portal/v1/users/me/avatar"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("PORTAL_SESSION_REQUIRED"));
    }

    @Test
    void otherUserAvatarEndpointDoesNotExist() throws Exception {
        // 门户只提供本人头像读取：按他人用户 ID 的路径不应可达（已删除该端点）。
        mvc().perform(get("/api/portal/v1/users/999/avatar")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isNotFound());
    }

    @Test
    void uploadStoresFileAndBindsAvatarForCurrentUser() throws Exception {
        StoredFileView stored = new StoredFileView(555L, "me.png", "image/png", 4L,
                "abc123", "user-avatar", 7L, "local", 1L);
        when(fileStorageService.store(any(StoreFileCommand.class))).thenReturn(stored);

        MockMultipartFile file = new MockMultipartFile("file", "me.png", "image/png", new byte[]{1, 2, 3, 4});
        mvc().perform(multipart("/api/portal/v1/users/me/avatar")
                        .file(file)
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sub").value("E0002"))
                .andExpect(jsonPath("$.data.avatarFileId").value("555"));

        ArgumentCaptor<BindAvatarCommand> captor = ArgumentCaptor.forClass(BindAvatarCommand.class);
        verify(userManagement).bindAvatar(captor.capture());
        assertThat(captor.getValue().userId()).isEqualTo(7L);
        assertThat(captor.getValue().fileId()).isEqualTo(555L);
        assertThat(captor.getValue().actorUserId()).isEqualTo(7L);
        assertThat(captor.getValue().administrator()).isFalse();
    }

    @Test
    void avatarStreamCarriesSniffedTypeEtagAndNosniff() throws Exception {
        StoredFileView metadata = new StoredFileView(555L, "me.png", "image/png", 4L,
                "abc123", "user-avatar", 7L, "local", 1L);
        when(fileStorageService.getMetadata(555L)).thenReturn(Optional.of(metadata));
        org.mockito.Mockito.doAnswer(invocation -> {
            FileStreamConsumer consumer = invocation.getArgument(1);
            consumer.accept(metadata, new ByteArrayInputStream(new byte[]{9, 8, 7, 6}));
            return null;
        }).when(fileStorageService).read(eq(555L), any(FileStreamConsumer.class));

        var result = mvc().perform(get("/api/portal/v1/users/me/avatar")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andReturn();
        mvc().perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("ETag", "\"abc123\""))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(new byte[]{9, 8, 7, 6}));
    }

    @Test
    void avatarConditionalRequestReturnsNotModified() throws Exception {
        StoredFileView metadata = new StoredFileView(555L, "me.png", "image/png", 4L,
                "abc123", "user-avatar", 7L, "local", 1L);
        when(fileStorageService.getMetadata(555L)).thenReturn(Optional.of(metadata));

        mvc().perform(get("/api/portal/v1/users/me/avatar")
                        .header("If-None-Match", "\"abc123\"")
                        .cookie(new Cookie("ih_portal_session", "good-session")))
                .andExpect(status().isNotModified());
    }

    private MockMvc mvc() {
        PortalAvatarService service = new PortalAvatarService(userDirectory, userManagement, fileStorageService);
        return MockMvcBuilders.standaloneSetup(new PortalAvatarController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(FilterTestSupport.bridge(), new PortalSessionFilter(loginClient))
                .build();
    }
}
