package com.example.logindemo.repository;

import com.example.logindemo.model.EnterpriseAuth;

import java.util.List;
import java.util.Optional;

public interface EnterpriseAuthRepository {

    List<EnterpriseAuth> findAll();

    Optional<EnterpriseAuth> findByEnterpriseAuthId(String enterpriseAuthId);

    Optional<EnterpriseAuth> findByEnterpriseAuthUuid(String enterpriseAuthUuid);
}
