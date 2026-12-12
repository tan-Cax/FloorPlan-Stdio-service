<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAdminAuthStore } from '../stores/auth'

const router = useRouter()
const auth = useAdminAuthStore()

const email = ref('')
const password = ref('')

async function handleLogin() {
  const ok = await auth.login(email.value.trim(), password.value)
  if (ok) {
    router.push('/dashboard')
  }
}
</script>

<template>
  <div class="page">
    <div class="card">
      <div class="brand">
        <h1>FloorPlan Studio</h1>
        <p>管理后台</p>
      </div>

      <form @submit.prevent="handleLogin">
        <div class="form-field">
          <label for="email">管理员邮箱</label>
          <input
            id="email"
            v-model="email"
            class="input"
            type="email"
            autocomplete="username"
            placeholder="admin@example.com"
            required
            @input="auth.clearError"
          />
        </div>

        <div class="form-field">
          <label for="password">密码</label>
          <input
            id="password"
            v-model="password"
            class="input"
            type="password"
            autocomplete="current-password"
            placeholder="请输入密码"
            required
            @input="auth.clearError"
          />
        </div>

        <p v-if="auth.error" class="alert error login-error">{{ auth.error }}</p>

        <button class="submit" type="submit" :disabled="auth.loading">
          {{ auth.loading ? '登录中...' : '登录' }}
        </button>
      </form>

      <p class="hint">仅管理员账号可进入</p>
    </div>
  </div>
</template>

<style scoped>
.page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background:
    radial-gradient(circle at 15% 10%, rgba(37, 99, 235, 0.22), transparent 35%),
    radial-gradient(circle at 85% 90%, rgba(14, 165, 233, 0.18), transparent 40%),
    #0f172a;
}

.card {
  width: 100%;
  max-width: 400px;
  background: #fff;
  border-radius: 16px;
  padding: 30px;
  box-shadow: 0 24px 60px rgba(2, 6, 23, 0.4);
}

.brand {
  text-align: center;
  margin-bottom: 24px;
}

.brand h1 {
  margin: 0;
  font-size: 22px;
  letter-spacing: 0.3px;
}

.brand p {
  margin: 7px 0 0;
  color: var(--muted);
  font-size: 13px;
}

form {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.login-error {
  margin: 0;
}

.submit {
  width: 100%;
  border: 0;
  border-radius: 9px;
  padding: 11px;
  background: var(--primary);
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
}

.submit:hover {
  background: var(--primary-hover);
}

.submit:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.hint {
  margin: 18px 0 0;
  text-align: center;
  color: var(--muted);
  font-size: 12px;
}
</style>
