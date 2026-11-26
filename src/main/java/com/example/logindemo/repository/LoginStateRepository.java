package com.example.logindemo.repository;

import com.example.logindemo.model.LoginState;

import java.util.Optional;

public interface LoginStateRepository {

    void save(LoginState state);

    Optional<LoginState> findById(String loginStateId);

    void update(LoginState state);

    void deleteById(String loginStateId);
}
