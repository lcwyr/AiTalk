<template>
  <div class="chat-main">
    <div v-if="messages.length === 0" class="welcome">
      <h2>有什么可以帮忙的？</h2>
      <p>向 AiTalk 发送消息，开始你的对话。</p>
    </div>

    <div v-else class="message-list">
      <div
        v-for="message in messages"
        :key="message.id"
        class="message-row"
        :class="message.role"
      >
        <div class="message-bubble">
          {{ message.content }}
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
defineProps({
  messages: {
    type: Array,
    default: () => [],
  },
});
</script>

<style scoped>
.chat-main {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 30px 15%;
}

.welcome {
  height: 100%;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
}

.welcome h2 {
  font-size: 25px;
  font-weight: 500;
}

.welcome p {
  color: #888;
  font-size: 14px;
}

.message-list {
  display: flex;
  flex-direction: column;
  gap: 25px;
}

.message-row {
  display: flex;
}

.message-row.user {
  justify-content: flex-end;
}

.message-row.assistant {
  justify-content: flex-start;
}

.message-bubble {
  max-width: 75%;
  padding: 13px 17px;
  border-radius: 12px;
  line-height: 1.7;
  word-break: break-word;
  white-space: pre-wrap;
}

.user .message-bubble {
  background: #e9e9e9;
}

.assistant .message-bubble {
  background: #f7f7f8;
}
</style>
