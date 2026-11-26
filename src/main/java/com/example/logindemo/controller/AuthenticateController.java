package com.example.logindemo.controller;

import com.example.logindemo.controller.dto.ValidatePasswordRequest;
import com.example.logindemo.exception.BusinessException;
import com.example.logindemo.exception.ErrorCode;
import com.example.logindemo.model.ApiResult;
import com.example.logindemo.model.EnterpriseAuth;
import com.example.logindemo.plugin.AuthRequest;
import com.example.logindemo.plugin.AuthResult;
import com.example.logindemo.plugin.AuthenticationPlugin;
import com.example.logindemo.plugin.InlineAuthenticationPlugin;
import com.example.logindemo.plugin.PluginRegistry;
import com.example.logindemo.repository.AuthTraceRepository;
import com.example.logindemo.repository.EnterpriseAuthRepository;
import com.example.logindemo.repository.UdAccountRepository;
import com.example.logindemo.model.UdAccount;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/bff/v2.0/public/authenticate")
public class AuthenticateController {

    private final PluginRegistry pluginRegistry;
    private final EnterpriseAuthRepository enterpriseAuthRepository;
    private final AuthTraceRepository authTraceRepository;
    private final UdAccountRepository udAccountRepository;

    public AuthenticateController(PluginRegistry pluginRegistry,
                                  EnterpriseAuthRepository enterpriseAuthRepository,
                                  AuthTraceRepository authTraceRepository,
                                  UdAccountRepository udAccountRepository) {
        this.pluginRegistry = pluginRegistry;
        this.enterpriseAuthRepository = enterpriseAuthRepository;
        this.authTraceRepository = authTraceRepository;
        this.udAccountRepository = udAccountRepository;
    }

    @PostMapping("/{enterpriseAuthId}/validate_password")
    public ApiResult<AuthResult> validatePassword(
            @PathVariable String enterpriseAuthId,
            @RequestBody ValidatePasswordRequest request) {
        EnterpriseAuth auth = enterpriseAuthRepository.findByEnterpriseAuthId(enterpriseAuthId)
                .orElseThrow(() -> new BusinessException(ErrorCode.AUTH_SOURCE_NOT_FOUND,
                        "Enterprise auth not found: " + enterpriseAuthId));

        AuthenticationPlugin plugin = pluginRegistry.findByAuthId(auth.getAuthId())
                .orElseThrow(() -> new BusinessException(ErrorCode.PLUGIN_NOT_FOUND,
                        "Plugin not found: " + auth.getAuthId()));

        if (!(plugin instanceof InlineAuthenticationPlugin inlinePlugin)) {
            throw new BusinessException(ErrorCode.PLUGIN_TYPE_MISMATCH);
        }

        AuthRequest authRequest = new AuthRequest(
                request.getTraceId(),
                enterpriseAuthId,
                request.getUsername(),
                request.getPassword(),
                request.getClientId()
        );

        AuthResult result = inlinePlugin.authenticate(authRequest);
        if (!result.isSuccess()) {
            return ApiResult.error(result.getErrorCode(), result.getErrorMessage());
        }
        return ApiResult.ok(result);
    }

    @PostMapping("/{enterpriseAuthId}/mock_oidc_login")
    public ApiResult<AuthResult> mockOidcLogin(
            @PathVariable String enterpriseAuthId,
            @RequestBody Map<String, String> request) {
        String username = request.get("username");
        String traceId = request.get("traceId");

        if (username == null || traceId == null) {
            throw new BusinessException(ErrorCode.MISSING_PARAMS, "username and traceId are required");
        }

        Optional<UdAccount> accountOpt = udAccountRepository.findByUsername(username);
        if (accountOpt.isEmpty()) {
            return ApiResult.ok(AuthResult.failure(ErrorCode.USER_NOT_FOUND.getCode(), "User not found: " + username));
        }

        UdAccount account = accountOpt.get();

        // Update trace as authenticated
        int updated = authTraceRepository.updateAuthResult(
                traceId, account.getUsername(), account.getUuid(), account.getDisplayName(), true);

        if (updated == 0) {
            return ApiResult.ok(AuthResult.failure("TRACE_NOT_FOUND", "Trace not found or already used"));
        }

        return ApiResult.ok(AuthResult.success(account.getUsername(), account.getUuid(), account.getDisplayName()));
    }
}
