<template>
  <div class="register-page">
    <div class="register-card">
      <h1>注册</h1>
      <form class="register-form" @submit.prevent="handleRegister">
        <input
          v-model="email"
          placeholder="邮箱"
          class="register-input"
          autocomplete="email"
          type="email"
        />
        <input
          v-model="password"
          placeholder="密码"
          class="register-input"
          autocomplete="password"
          type="password"
        />
        <input
          v-model="confirmpassword"
          placeholder="确认密码"
          class="register-input"
          autocomplete="password"
          type="password"
        />
        <button class="register-button" type="submit" :disabled="loading">
          {{ loading ? "注册中..." : "注册" }}
        </button>
        <p class="auth-switch">
          已有账号？

          <RouterLink class="link" to="/">去登录</RouterLink>
        </p>
      </form>
    </div>
  </div>
</template>
<script setup>
import { ref } from "vue";

const email = ref("");
const password = ref("");
const loading = ref(false);
const confirmpassword = ref("");

const handleRegister = async () => {
  if (password.value !== confirmpassword.value) {
    alert("密码和确认密码不一致");
    return;
  }
  loading.value = true;
  try {
    const response = await fetch("http://localhost:8080/api/auth/register", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        email: email.value,
        password: password.value,
      }),
    });

    const data = await response.json();

    if (!response.ok) {
      throw new Error(data.message || "登录失败");
    }

    console.log("登录成功", data);
  } catch (error) {
    console.error("登录失败", error);
    errorMessage.value = error.message;
  } finally {
    loading.value = false;
  }
};
</script>
<style lang="css">
.register-page {
  height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  background-color: #f5f5f5;
}
.register-card {
  width: 400px;
  padding: 40px;
  background-color: #fff;
  border-radius: 8px;
  box-shadow: 0 2px 10px rgba(0, 0, 0, 0.1);
}
.register-form {
  display: flex;
  flex-direction: column;
}
.register-input {
  margin-bottom: 20px;
  padding: 10px;
  font-size: 16px;
  border: 1px solid #ccc;
  border-radius: 4px;
}
.register-button {
  padding: 10px;
  font-size: 16px;
  background-color: #42b983;
  color: white;
  border: none;
  border-radius: 4px;
  cursor: pointer;
}
.register-button:hover:not(:disabled) {
  background-color: #35a470;
}
.link {
  color: #42b983;
  text-decoration: none;
}
</style>
