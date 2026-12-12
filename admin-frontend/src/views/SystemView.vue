<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { getSystem } from '../api/admin'
import type { SystemInfo } from '../api/admin'

const system = ref<SystemInfo | null>(null)
const loading = ref(false)
const error = ref('')

function formatBytes(bytes: number): string {
  const mb = bytes / 1024 / 1024
  if (mb >= 1024) {
    return `${(mb / 1024).toFixed(2)} GB`
  }
  return `${mb.toFixed(1)} MB`
}

function formatDuration(ms: number): string {
  const seconds = Math.floor(ms / 1000)
  const days = Math.floor(seconds / 86400)
  const hours = Math.floor((seconds % 86400) / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  if (days > 0) return `${days} 天 ${hours} 小时 ${minutes} 分钟`
  if (hours > 0) return `${hours} 小时 ${minutes} 分钟`
  return `${Math.max(minutes, 1)} 分钟`
}

function formatTime(value: string | undefined): string {
  return value ? new Date(value).toLocaleString() : '-'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    system.value = await getSystem()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <section class="panel">
    <div class="panel-header">
      <h2 class="panel-title">系统信息</h2>
      <button class="btn btn-sm" type="button" :disabled="loading" @click="load">
        {{ loading ? '刷新中...' : '刷新' }}
      </button>
    </div>

    <div class="panel-body">
      <p v-if="error" class="alert error">{{ error }}</p>

      <div class="info-grid">
        <div class="info-item">
          <span>Java 版本</span>
          <strong>{{ system?.javaVersion ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>操作系统</span>
          <strong>{{ system?.osName ?? '-' }} / {{ system?.osArch ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>CPU 核心</span>
          <strong>{{ system?.availableProcessors ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>数据库</span>
          <strong class="mono">{{ system?.dbUrl ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>用户总数</span>
          <strong>{{ system?.totalUsers ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>会话总数</span>
          <strong>{{ system?.totalSessions ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>活跃会话</span>
          <strong>{{ system?.activeSessions ?? '-' }}</strong>
        </div>
        <div class="info-item">
          <span>运行时长</span>
          <strong>{{ system ? formatDuration(system.uptimeMs) : '-' }}</strong>
        </div>
        <div class="info-item">
          <span>已用内存</span>
          <strong>{{ system ? formatBytes(system.usedMemoryBytes) : '-' }}</strong>
        </div>
        <div class="info-item">
          <span>最大内存</span>
          <strong>{{ system ? formatBytes(system.maxMemoryBytes) : '-' }}</strong>
        </div>
        <div class="info-item wide">
          <span>服务器时间</span>
          <strong>{{ formatTime(system?.serverTime) }}</strong>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 1px;
  background: var(--line);
  border: 1px solid var(--line);
  border-radius: 10px;
  overflow: hidden;
}

.info-item {
  background: #fff;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.info-item.wide {
  grid-column: 1 / -1;
}

.info-item span {
  color: var(--muted);
  font-size: 12px;
  font-weight: 600;
}

.info-item strong {
  font-size: 14px;
  word-break: break-all;
}

.mono {
  font-family: Consolas, "Courier New", monospace;
  font-size: 12px;
}

@media (max-width: 900px) {
  .info-grid {
    grid-template-columns: 1fr;
  }
  .info-item.wide {
    grid-column: auto;
  }
}
</style>
