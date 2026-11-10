package com.example.demo.service;


import com.example.demo.dto.request.LoginRequest;
import com.example.demo.dto.request.RegisterRequest;
import com.example.demo.entity.User;

public interface UserService {

    boolean register(RegisterRequest request);
    User login(LoginRequest request);
}