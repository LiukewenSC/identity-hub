package com.example.logindemo.application;

import com.example.logindemo.model.CrossSiteRedirectDirective;
import com.example.logindemo.model.LoginState;

public interface ApplicationPlugin {

    String getPluginId();

    boolean supportResponseCsrd();

    CrossSiteRedirectDirective generateCsrd(LoginState loginState,
                                            String applicationUserUuid,
                                            String redirectUri,
                                            String state);
}
