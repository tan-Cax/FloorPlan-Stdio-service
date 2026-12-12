<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { getOverview, getSystem } from '../api/admin'
import type { Overview, SystemInfo } from '../api/admin'

const overview = ref<Overview | null>(null)
const system = ref<SystemInfo | null>(null)
const loading = ref(false)
const error = ref('')

function formatDuration(ms: number): string {
  const seconds = Math.floor(ms / 1000)
  const days = Math.floor(seconds / 86400)
  const hours = Math.floor((seconds % 86400) / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分钟`
  return `${Math.max(minutes, 1)} 分钟`
}

function formatBytes(bytes: number): string {
  const mb = bytes / 1024 / 1024
  return `${mb.toFixed(1)} MB`
}

function formatTime(value: string | undefined): string {
  return value ? new Date(value).toLocaleString() : '-'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [o, s] = await Promise.all([getOverview(), getSystem()])
    overview.value = o
    system.value = s
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <p v-if="error" class="alert error">{{ error }}</p>

    <div class="stats">
      <section class="stat-card">
        <span class="stat-label">用户总数</span>
        <strong class="stat-value">{{ overview?.totalUsers ?? '-' }}</strong>
      </section>
      <section class="stat-card">
        <span class="stat-label">可用用户</span>
        <strong class="stat-value">{{ overview?.activeUsers ?? '-' }}</strong>
      </section>
      <section class="stat-card">
        <span class="stat-label">管理员</span>
        <strong class="stat-value">{{ overview?.adminUsers ?? '-' }}</strong>
      </section>
      <section class="stat-card">
        <span class="stat-label">活跃会话</span>
        <strong class="stat-value">{{ overview?.activeSessions ?? '-' }}</strong>
      </section>
      <section class="stat-card">
        <span class="stat-label">运行时长</span>
        <strong class="stat-value small">{{ system ? formatDuration(system.uptimeMs) : '-' }}</strong>
      </section>
      <section class="stat-card">
        <span class="stat-label">已用内存</span>
        <strong class="stat-value small">{{ system ? formatBytes(system.usedMemoryBytes) : '-' }}</strong>
      </section>
    </div>

    <div class="grid">
      <section class="panel">
        <div class="panel-header">
          <h2 class="panel-title">快捷入口</h2>
        </div>
        <div class="panel-body quick-links">
          <RouterLink class="quick-link" to="/users">
            <strong>用户管理</strong>
            <span>查看用户、启用/禁用、调整角色</span>
          </RouterLink>
          <RouterLink class="quick-link" to="/sessions">
            <strong>会话管理</strong>
            <span>查看当前登录设备并撤销会话</span>
          </RouterLink>
          <RouterLink class="quick-link" to="/system">
            <strong>系统信息</strong>
            <span>Java、操作系统、数据库与内存</span>
          </RouterLink>
        </div>
      </section>

      <section class="panel">
        <div class="panel-header">
          <h2 class="panel-title">服务器状态</h2>
          <button class="btn btn-sm" type="button" :disabled="loading" @click="load">
            {{ loading ? '刷新中...' : '刷新' }}
          </button>
        </div>
        <div class="panel-body status-list">
          <div class="status-row"><span>服务器时间</span><strong>{{ formatTime(overview?.serverTime) }}</strong></div>
          <div class="status-row"><span>Java 版本</span><strong>{{ system?.javaVersion ?? '-' }}</strong></div>
          <div class="status-row"><span>操作系统</span><strong>{{ system?.osName ?? '-' }} / {{ system?.osArch ?? '-' }}</strong></div>
          <div class="status-row"><span>CPU 核心</span><strong>{{ system?.availableProcessors ?? '-' }}</strong></div>
          <div class="status-row"><span>数据库</span><strong class="mono">{{ system?.dbUrl ?? '-' }}</strong></div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.stats {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 20px;
}

.stat-card {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 16px;
}

.stat-label {
  display: block;
  color: var(--muted);
  font-size: 12px;
  font-weight: 600;
}

.stat-value {
  display: block;
  margin-top: 8px;
  font-size: 26px;
  line-height: 1.1;
}

.stat-value.small {
  font-size: 15px;
  margin-top: 12px;
}

.grid {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 20px;
}

.quick-links {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.quick-link {
  display: flex;
  flex-direction: column;
  gap: 4px;
  border: 1px solid var(--line);
  border-radius: 9px;
  padding: 12px 14px;
  transition: border-color 0.15s, background 0.15s;
}

.quick-link:hover {
  border-color: #bfdbfe;
  background: #f8fbff;
}

.quick-link strong {
  font-size: 14px;
}

.quick-link span {
  color: var(--muted);
  font-size: 12px;
}

.status-list {
  display: flex;
  flex-direction: column;
  gap: 0;
}

.status-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  padding: 10px 0;
  border-bottom: 1px dashed var(--line);
  font-size: 13px;
}

.status-row:last-child {
  border-bottom: 0;
}

.status-row span {
  color: var(--muted);
  flex-shrink: 0;
}

.status-row strong {
  text-align: right;
  word-break: break-all;
}

.mono {
  font-family: Consolas, "Courier New", monospace;
  font-size: 12px;
}

@media (max-width: 1200px) {
  .stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 900px) {
  .grid {
    grid-template-columns: 1fr;
  }
  .stats {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
