<template>
  <div class="login-page">
    <div class="login-card">
      <h1>登录</h1>
      <form class="login-form" @submit.prevent="handleLogin">
        <input
          v-model="email"
          placeholder="邮箱"
          class="login-input"
          autocomplete="email"
          type="email"
        />
        <input
          v-model="password"
          placeholder="密码"
          class="login-input"
          autocomplete="password"
          type="password"
        />
        <p v-if="errorMessage" class="error-message">
          {{ errorMessage }}
        </p>
        <button class="login-button" type="submit" :disabled="loading">
          {{ loading ? "登录中..." : "登录" }}
        </button>
        <p class="auth-switch">
          没有账号？
          <RouterLink class="link" to="/register">去注册</RouterLink>
        </p>
      </form>
    </div>
  </div>
</template>
<script setup>
import { ref } from "vue";
import { useRouter } from "vue-router";

const router = useRouter();
const email = ref("");
const password = ref("");
const loading = ref(false);
const errorMessage = ref("");

const handleLogin = async () => {
  loading.value = true;
  errorMessage.value = ""; // 重置错误信息

  try {
    // 1. 发送登录请求
    const response = await fetch("http://localhost:8080/api/auth/login", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        email: email.value,
        password: password.value,
      }),
    });

    // 2. 将后端返回的数据解析为 JSON
    const data = await response.json();

    // 3. 判断 HTTP 请求是否成功
    if (!response.ok) {
      throw new Error(data.msg || "请求失败");
    }

    if (data.code !== 200) {
      throw new Error(data.message || "请求登录失败");
    }
    const user = data.data;

    const token = user.token;
    const userId = user.userId;
    const userEmail = user.email;
    //保存token
    localStorage.setItem("token", token);
    //保存用户信息
    localStorage.setItem("userId", userId);
    localStorage.setItem("email", userEmail);
    console.log("登录成功", user);
    //跳转到首页
    router.push("/chat");
    // 4. 登录成功
  } catch (error) {
    // 5. 处理错误
    console.error("登录失败", error);
    errorMessage.value = error.message;
  } finally {
    // 6. 无论成功还是失败，都结束加载状态
    loading.value = false;
  }
};
</script>
<style lang="css">
.login-page {
  height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  background-color: #f5f5f5;
}
.login-card {
  width: 400px;
  padding: 40px;
  background-color: #fff;
  border-radius: 8px;
  box-shadow: 0 4px 6px rgba(0, 0, 0, 0.1);
}
.login-form {
  display: flex;
  flex-direction: column;
}
.login-input {
  margin-bottom: 20px;
  padding: 10px;
  font-size: 16px;
  border: 1px solid #ccc;
  border-radius: 4px;
}
.login-button {
  padding: 10px;
  font-size: 16px;
  background-color: #007bff;
  color: #fff;
  border: none;
  border-radius: 4px;
  cursor: pointer;
}
.login-button:hover:not(:disabled) {
  background-color: #0056b3;
}
.login-button:disabled {
  background-color: #ccc;
  cursor: not-allowed;
}
.link {
  color: #007bff;
  text-decoration: none;
}
.error-message {
  color: #e53935;
  font-size: 14px;
  margin-top: -10px;
  margin-bottom: 15px;
}
</style>
