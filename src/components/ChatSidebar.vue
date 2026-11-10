<template>
  <div class="chat-sidebar">
    <!-- 顶部标题和退出登录 -->
    <div class="sidebar-header">
      <h2>AiTalk</h2>

      <button @click="handleLogout">退出登录</button>
    </div>

    <!-- 新建聊天 -->
    <button class="new-chat" @click="handleNewChat">+ 新建聊天</button>

    <!-- 历史聊天 -->
    <div class="chat-history">
      <p class="history-title">最近聊天</p>

      <div class="history-item">如何学习 Java？</div>

      <div class="history-item">Vue 项目开发</div>

      <div class="history-item">计算机网络问题</div>
    </div>
  </div>
</template>

<script setup>
const emit = defineEmits(["logout"], ["new-chat"]);

const handleLogout = () => {
  emit("logout");
};
const handleNewChat = () => {
  emit("new-chat");
};
</script>

<style scoped>
.chat-sidebar {
  width: 260px;
  height: 100%;
  flex-shrink: 0;
  box-sizing: border-box;
  display: flex;
  flex-direction: column;
  padding: 20px 15px;
  background: #f7f7f8;
  border-right: 1px solid #e5e5e5;
}

.sidebar-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 25px;
}

.sidebar-header h2 {
  font-size: 22px;
}

.sidebar-header button {
  border: none;
  background: transparent;
  cursor: pointer;
}

.new-chat {
  padding: 12px;
  text-align: left;
  border: 1px solid #ddd;
  border-radius: 8px;
  background: white;
  cursor: pointer;
}

.chat-history {
  margin-top: 25px;
}

.history-title {
  color: #888;
  font-size: 13px;
}

.history-item {
  padding: 12px;
  border-radius: 7px;
  cursor: pointer;
  font-size: 14px;
}

.history-item:hover {
  background: #e9e9e9;
}
</style>
