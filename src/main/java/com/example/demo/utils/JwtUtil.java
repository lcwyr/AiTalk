package com.example.demo.utils;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;

@Component
public class JwtUtil {

    private final SecretKey secretKey;

    private final long expiration;

    // 构造方法注入配置
    //从配置文件读取数据
    public JwtUtil(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration}") long expiration) {

        this.secretKey = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(secret)
        );

        this.expiration = expiration;
    }

    // 生成 Token（兼容旧调用）
    public String generateToken(Long userId, String email) {
        return generateToken(userId, email, "user");
    }

    // 生成 Token（带角色）
    public String generateToken(Long userId, String email, String role) {

        long now = System.currentTimeMillis();

        return Jwts.builder()

                // 用户 ID
                .subject(userId.toString())

                // 用户邮箱
                .claim("email", email)

                // 用户角色
                .claim("role", role == null ? "user" : role)

                // 签发时间
                .issuedAt(new Date(now))

                // 过期时间
                .expiration(new Date(now + expiration))

                // 签名
                .signWith(secretKey)

                // 生成最终 Token
                .compact();
    }

    // 从 Token 中获取角色
    public String getRoleFromToken(String token) {
        Object role = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .get("role");
        return role == null ? "user" : role.toString();
    }
    // 解析 Token，获取用户 ID
    public Long getUserIdFromToken(String token) {

        String userId = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();

        return Long.valueOf(userId);
    }

    // 验证 Token 是否有效
    public boolean validateToken(String token) {

        try {
            Jwts.parser()
                    .verifyWith(secretKey)
                    .build()
                    .parseSignedClaims(token);

            return true;

        } catch (io.jsonwebtoken.JwtException |
                 IllegalArgumentException e) {

            return false;
        }
    }
}
