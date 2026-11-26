package com.example.logindemo.repository;

import com.example.logindemo.model.OAuthApplication;

import java.util.Optional;

public interface OAuthApplicationRepository {

    Optional<OAuthApplication> findByClientId(String clientId);

    Optional<OAuthApplication> findByApplicationId(String applicationId);
}
