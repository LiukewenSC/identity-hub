package com.example.logindemo.repository;

import com.example.logindemo.model.UdAccount;

import java.util.Optional;

public interface UdAccountRepository {

    Optional<UdAccount> findByUsername(String username);

    Optional<UdAccount> findByUuid(String uuid);

    int updatePasswordHash(String uuid, String newHash);
}
