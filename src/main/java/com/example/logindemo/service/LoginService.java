package com.example.logindemo.service;

import com.example.logindemo.controller.dto.FetchResultResponse;
import com.example.logindemo.controller.dto.FinishAuthResult;
import com.example.logindemo.controller.dto.LogoutResponse;
import com.example.logindemo.model.LoginState;
import com.example.logindemo.model.LoginSteps;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public interface LoginService {

    LoginInitResult initLoginState(String spCode, HttpServletRequest request, HttpServletResponse response);

    LoginSteps querySteps(LoginState loginState);

    LoginSteps undoStep1Authn(LoginState loginState);

    ListAuthResult listFirstAuthns(LoginState loginState);

    BeginAuthResult beginFirstAuth(LoginState loginState, String enterpriseAuthId, String redirectUri);

    FinishAuthResult finishFirstAuth(LoginState loginState, String traceId,
                                     HttpServletRequest request, HttpServletResponse response);

    FetchResultResponse fetchResult(LoginState loginState,
                                    HttpServletRequest request, HttpServletResponse response);

    LogoutResponse logout(HttpServletRequest request, HttpServletResponse response);
}
