package com.example.demo.service;


import com.example.demo.dto.request.RegisterRequest;

public interface UserService {

    boolean register(RegisterRequest request);

}