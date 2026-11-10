//package com.example.demo.service.impl;
//
//
//
//import com.example.demo.entity.User;
//import com.example.demo.mapper.UserMapper;
//import com.example.demo.service.UserService;
//import org.springframework.stereotype.Service;
//import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
//
//@Service
//public class UserServiceImpl implements UserService {
//
//    private final UserMapper userMapper;
//
//    private final BCryptPasswordEncoder passwordEncoder;
//
//    public UserServiceImpl(UserMapper userMapper) {
//        this.userMapper = userMapper;
//        this.passwordEncoder = new BCryptPasswordEncoder();
//    }
//
//    @Override
//    public boolean register(User user) {
//
//        // 1. 检查邮箱是否重复
//        if (userMapper.exists(
//                new com.baomidou.mybatisplus.core.conditions.query
//                        .LambdaQueryWrapper<User>()
//                        .eq(User::getEmail, user.getEmail()))) {
//            return false;
//        }
//
//        // 2. 密码加密
//        user.setPassword(
//                passwordEncoder.encode(user.getPassword())
//        );
//
//        // 3. 保存用户
//        return userMapper.insert(user) > 0;
//    }
//}
package com.example.demo.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.demo.dto.request.LoginRequest;
import com.example.demo.dto.request.RegisterRequest;
import com.example.demo.entity.User;
import com.example.demo.mapper.UserMapper;
import com.example.demo.service.UserService;

import org.springframework.stereotype.Service;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Service
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;

    private final BCryptPasswordEncoder passwordEncoder;

    public UserServiceImpl(UserMapper userMapper) {
        this.userMapper = userMapper;
        this.passwordEncoder = new BCryptPasswordEncoder();
    }

    @Override
    public boolean register(RegisterRequest request) {

        // 第一步：检查邮箱是否已经注册
        LambdaQueryWrapper<User> wrapper =
                new LambdaQueryWrapper<>();

        wrapper.eq(User::getEmail, request.getEmail());

        if (userMapper.selectCount(wrapper) > 0) {
            return false;
        }

        // 第二步：将 DTO 转换成 Entity
        User user = new User();

        user.setEmail(request.getEmail());

        // 第三步：对密码进行加密
        user.setPassword(
                passwordEncoder.encode(request.getPassword())
        );

        // 第四步：保存到数据库
        return userMapper.insert(user) > 0;
    }


    @Override
    public User login(LoginRequest request) {
        // 第一步：根据邮箱查询用户
        LambdaQueryWrapper<User> wrapper =
                new LambdaQueryWrapper<>();

        wrapper.eq(User::getEmail, request.getEmail());

        User user = userMapper.selectOne(wrapper);

        // 第二步：判断用户是否存在
        if (user == null) {
            return null;
        }

        // 第三步：验证密码是否正确
        boolean matches = passwordEncoder.matches(
                request.getPassword(),
                user.getPassword()
        );

        // 第四步：密码错误返回 null
        if (!matches) {
            return null;
        }

        // 第五步：返回用户对象
        return user;
    }
}