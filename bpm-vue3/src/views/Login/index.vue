<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  NButton,
  NCard,
  NForm,
  NFormItem,
  NInput,
  NSpace,
  useMessage,
  type FormInst,
  type FormRules
} from 'naive-ui'
import { useAuthStore } from '@/stores/auth'
import { showError } from '@/utils/feedback'
import { DEV_LOGIN_PASSWORD, DEV_LOGIN_USERNAME } from './constants'

const router = useRouter()
const message = useMessage()
const auth = useAuthStore()

const formRef = ref<FormInst | null>(null)
const model = reactive({ username: DEV_LOGIN_USERNAME, password: DEV_LOGIN_PASSWORD })
const submitting = ref(false)

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: ['input', 'blur'] }],
  password: [{ required: true, message: '请输入密码', trigger: ['input', 'blur'] }]
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return
  await formRef.value?.validate?.()
  // validate 为异步，两次触发都通过校验后需再次确认，避免重复提交
  if (submitting.value) return
  submitting.value = true
  try {
    const result = await auth.login(model.username.trim(), model.password)
    if (result.success) {
      message.success('登录成功')
      // 后端已写 Session，前端接管路由；具体布局由 T-08 提供
      await router.push({ name: 'home' })
    } else {
      showError(message, result.message)
    }
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <n-card class="login-card" title="WorkFlow 流程管理" :bordered="false" size="large">
      <n-form ref="formRef" :model="model" :rules="rules" label-placement="top" @submit.prevent="handleSubmit">
        <n-form-item label="用户名" path="username">
          <n-input
            v-model:value="model.username"
            placeholder="请输入用户名"
            autocomplete="username"
            :disabled="submitting"
            @keyup.enter="handleSubmit"
          />
        </n-form-item>
        <n-form-item label="密码" path="password">
          <n-input
            v-model:value="model.password"
            type="password"
            placeholder="请输入密码"
            autocomplete="current-password"
            show-password-on="click"
            :disabled="submitting"
            @keyup.enter="handleSubmit"
          />
        </n-form-item>
        <n-space vertical :size="12">
          <n-button type="primary" block attr-type="submit" :loading="submitting" @click="handleSubmit">
            登录
          </n-button>
        </n-space>
      </n-form>
    </n-card>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  background: var(--app-bg);
}

/* 登录页光斑背景：与主界面一致（U-20） */
.login-page::before {
  content: "";
  position: absolute;
  width: 680px;
  height: 680px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(99, 102, 241, 0.22), transparent 65%);
  top: -220px;
  left: -120px;
  filter: blur(20px);
  pointer-events: none;
}

.login-page::after {
  content: "";
  position: absolute;
  width: 620px;
  height: 620px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(34, 211, 238, 0.14), transparent 65%);
  bottom: -200px;
  right: -100px;
  filter: blur(20px);
  pointer-events: none;
}

.login-card {
  width: 400px;
  max-width: calc(100vw - 32px);
  position: relative;
  z-index: 1;
  background: var(--app-card);
  border: 1px solid var(--app-border);
  backdrop-filter: blur(18px);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
}

/* 亮色主题（主题 2）：Clean White + 淡蓝紫光晕 */
html[data-theme="light"] .login-page::before {
  background: radial-gradient(circle, rgba(37, 99, 235, 0.1), transparent 65%);
}

html[data-theme="light"] .login-page::after {
  background: radial-gradient(circle, rgba(124, 58, 237, 0.07), transparent 65%);
}

html[data-theme="light"] .login-card {
  background: #ffffff;
  border-color: #e2e8f0;
  box-shadow: 0 18px 48px rgba(15, 23, 42, 0.1);
}
</style>
