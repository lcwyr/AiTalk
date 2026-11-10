<template>
  <div class="chat-page">
    <ChatSidebar @logout="handleLogout" @new-chat="handleNewChat" />

    <div class="chat-container">
      <ChatMain :messages="messages" />
      <ChatFooter @send="handleSend" />
    </div>
  </div>
</template>

<script setup>
import { ref } from "vue";
import { useRouter } from "vue-router";

import ChatSidebar from "../components/ChatSidebar.vue";
import ChatMain from "../components/ChatMain.vue";
import ChatFooter from "../components/ChatFooter.vue";

const router = useRouter();

const messages = ref([]);
const sessionId = ref(null);
const loading = ref(false);

// 创建聊天会话
const handleNewChat = async () => {
  try {
    const token = localStorage.getItem("token");

    const response = await fetch("http://localhost:8080/api/sessions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
    });

    if (!response.ok) {
      throw new Error(`创建会话失败：HTTP ${response.status}`);
    }

    const result = await response.json();

    sessionId.value = result.data.id;
    messages.value = [];

    console.log("创建会话成功：", result.data);
  } catch (error) {
    console.error("创建会话失败：", error);
    alert("创建会话失败");
  }
};

// 发送消息
const handleSend = async (content) => {
  if (loading.value) return;

  // 如果还没有会话，先创建会话
  if (!sessionId.value) {
    await handleNewChat();
  }

  if (!sessionId.value) return;

  // 先显示用户消息
  messages.value.push({
    id: Date.now(),
    role: "user",
    content: content,
  });

  loading.value = true;

  try {
    const token = localStorage.getItem("token");

    // 向后端发送聊天请求
    const response = await fetch("http://localhost:8080/api/chat", {
      method: "POST",

      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },

      body: JSON.stringify({
        sessionId: sessionId.value,
        content: content,
      }),
    });

    if (!response.ok) {
      throw new Error(`请求失败：HTTP ${response.status}`);
    }

    // 将后端返回的 JSON 转换为 JavaScript 对象
    const result = await response.json();

    // 获取 AI 回复
    const aiContent = result.data.content;

    // 显示 AI 回复
    messages.value.push({
      id: Date.now() + 1,
      role: "assistant",
      content: aiContent,
    });
  } catch (error) {
    console.error("发送消息失败：", error);
    alert("发送失败，请检查后端服务");
  } finally {
    loading.value = false;
  }
};

// 退出登录
const handleLogout = () => {
  localStorage.removeItem("token");
  localStorage.removeItem("userId");
  localStorage.removeItem("email");

  router.push("/");
};
</script>

<style scoped>
.chat-page {
  display: flex;
  width: 100%;
  height: 100vh;
  overflow: hidden;
}

.chat-container {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}
</style>
