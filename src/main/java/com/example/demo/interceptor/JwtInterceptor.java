//
//package com.example.demo.interceptor;
//
//import com.example.demo.utils.JwtUtil;
//import jakarta.servlet.http.HttpServletRequest;
//import jakarta.servlet.http.HttpServletResponse;
//import org.springframework.stereotype.Component;
//import org.springframework.web.servlet.HandlerInterceptor;
//
//@Component
//public class JwtInterceptor implements HandlerInterceptor {
//
//    private final JwtUtil jwtUtil;
//
//    public JwtInterceptor(JwtUtil jwtUtil) {
//        this.jwtUtil = jwtUtil;
//    }
//
//    @Override
//    public boolean preHandle(
//            HttpServletRequest request,
//            HttpServletResponse response,
//            Object handler) throws Exception {
//
//        // 获取请求头中的 Authorization
//        String authorization =
//                request.getHeader("Authorization");
//
//        // 检查 Token 是否存在
//        if (authorization == null ||
//                !authorization.startsWith("Bearer ")) {
//
//            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
//            return false;
//        }
//
//        // 去掉 Bearer 前缀
//        String token = authorization.substring(7);
//
//        // 验证 Token
//        if (!jwtUtil.validateToken(token)) {
//            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
//            return false;
//        }
//
//        // 获取用户 ID
//        Long userId = jwtUtil.getUserIdFromToken(token);
//
//        // 将用户 ID 保存到请求中
//        request.setAttribute("userId", userId);
//
//        return true;
//    }
//}
package com.example.demo.interceptor;

import com.example.demo.utils.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class JwtInterceptor implements HandlerInterceptor {

    private final JwtUtil jwtUtil;

    public JwtInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) throws Exception {

        // 1. 放行浏览器的跨域预检请求
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        // 2. 获取请求头中的 Authorization
        String authorization = request.getHeader("Authorization");

        // 3. 检查 Token 是否存在
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return false;
        }

        // 4. 提取 Token
        String token = authorization.substring(7);

        // 5. 验证 Token
        if (!jwtUtil.validateToken(token)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return false;
        }

        // 6. 从 Token 中解析用户 ID
        Long userId = jwtUtil.getUserIdFromToken(token);

        // 7. 将用户 ID 保存到 request 中
        request.setAttribute("userId", userId);

        return true;
    }
}