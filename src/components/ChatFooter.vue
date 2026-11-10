<template>
  <div class="chat-footer">
    <div class="input-container">
      <textarea
        v-model="message"
        placeholder="向 AiTalk 发送消息..."
        rows="1"
        @keydown.enter.exact.prevent="handleSend"
      ></textarea>

      <button
        class="send-button"
        :disabled="!message.trim()"
        @click="handleSend"
      >
        发送
      </button>
    </div>

    <p class="footer-tip">AI 生成的内容可能存在错误，请注意核实。</p>
  </div>
</template>

<script setup>
import { ref } from "vue";

const emit = defineEmits(["send"]);

const message = ref("");

const handleSend = () => {
  const content = message.value.trim();

  if (!content) return;

  emit("send", content);

  message.value = "";
};
</script>

<style scoped>
.chat-footer {
  padding: 15px 15% 20px;
  flex-shrink: 0;
}

.input-container {
  display: flex;
  align-items: flex-end;
  gap: 10px;
  padding: 12px;
  border: 1px solid #ddd;
  border-radius: 12px;
  background: white;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.05);
}

textarea {
  flex: 1;
  resize: none;
  outline: none;
  border: none;
  font-size: 15px;
  line-height: 1.6;
  font-family: inherit;
  max-height: 150px;
}

.send-button {
  padding: 9px 17px;
  color: white;
  background: #222;
  border: none;
  border-radius: 7px;
  cursor: pointer;
}

.send-button:disabled {
  background: #aaa;
  cursor: not-allowed;
}

.footer-tip {
  text-align: center;
  font-size: 12px;
  color: #999;
  margin-bottom: 0;
}
</style>
