<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAdminAuthStore } from '../stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAdminAuthStore()

const title = computed(() => (route.meta.title as string) || '管理后台')

async function handleLogout() {
  await auth.logout()
  router.push('/login')
}
</script>

<template>
  <div class="admin-shell">
    <aside class="sidebar">
      <div class="brand">
        <span class="brand-main">FloorPlan</span>
        <span class="brand-sub">Admin</span>
      </div>

      <nav class="nav">
        <RouterLink class="nav-link" to="/dashboard">概览</RouterLink>
        <RouterLink class="nav-link" to="/users">用户管理</RouterLink>
        <RouterLink class="nav-link" to="/sessions">会话管理</RouterLink>
        <RouterLink class="nav-link" to="/versions">版本管理</RouterLink>
        <RouterLink class="nav-link" to="/system">系统信息</RouterLink>
      </nav>

      <div class="sidebar-footer">
        <div class="admin-name">{{ auth.user?.nickname || auth.user?.email }}</div>
        <div class="admin-email">{{ auth.user?.email }}</div>
        <button class="logout" type="button" :disabled="auth.loading" @click="handleLogout">
          退出登录
        </button>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <h1>{{ title }}</h1>
        <span class="topbar-tag">管理后台</span>
      </header>

      <main class="content">
        <RouterView />
      </main>
    </div>
  </div>
</template>

<style scoped>
.admin-shell {
  min-height: 100vh;
}

.sidebar {
  position: fixed;
  inset: 0 auto 0 0;
  width: 220px;
  background: var(--sidebar);
  color: #e2e8f0;
  display: flex;
  flex-direction: column;
  padding: 22px 16px;
}

.brand {
  display: flex;
  align-items: baseline;
  gap: 6px;
  padding: 0 8px 22px;
}

.brand-main {
  font-size: 20px;
  font-weight: 800;
  letter-spacing: 0.3px;
}

.brand-sub {
  font-size: 12px;
  color: #93c5fd;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 1px;
}

.nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.nav-link {
  padding: 10px 12px;
  border-radius: 8px;
  color: #cbd5e1;
  font-size: 14px;
  font-weight: 600;
  transition: background 0.15s, color 0.15s;
}

.nav-link:hover {
  background: var(--sidebar-soft);
  color: #fff;
}

.nav-link.router-link-active {
  background: #1d4ed8;
  color: #fff;
}

.sidebar-footer {
  margin-top: auto;
  padding: 16px 8px 0;
  border-top: 1px solid rgba(148, 163, 184, 0.2);
}

.admin-name {
  font-size: 14px;
  font-weight: 700;
  color: #f8fafc;
}

.admin-email {
  margin-top: 3px;
  font-size: 12px;
  color: #94a3b8;
  word-break: break-all;
}

.logout {
  width: 100%;
  margin-top: 12px;
  border: 1px solid rgba(248, 113, 113, 0.35);
  background: rgba(127, 29, 29, 0.25);
  color: #fecaca;
  border-radius: 8px;
  padding: 8px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.logout:hover {
  background: rgba(127, 29, 29, 0.45);
}

.logout:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.main {
  margin-left: 220px;
  min-height: 100vh;
}

.topbar {
  height: 64px;
  background: var(--surface);
  border-bottom: 1px solid var(--line);
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 28px;
  position: sticky;
  top: 0;
  z-index: 5;
}

.topbar h1 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
}

.topbar-tag {
  font-size: 12px;
  color: var(--muted);
  background: #f8fafc;
  border: 1px solid var(--line);
  border-radius: 999px;
  padding: 4px 10px;
}

.content {
  padding: 24px 28px 40px;
}
</style>
