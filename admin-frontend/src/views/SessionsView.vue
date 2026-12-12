<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import axios from 'axios'
import { getSessions, revokeSession } from '../api/admin'
import type { AdminSession } from '../api/admin'

const sessions = ref<AdminSession[]>([])
const page = ref(1)
const size = 10
const total = ref(0)
const loading = ref(false)
const actionId = ref<number | null>(null)
const error = ref('')

const totalPages = computed(() => Math.max(Math.ceil(total.value / size), 1))

function errorMessage(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const data = e.response?.data as { message?: string } | undefined
    return data?.message || e.message
  }
  return e instanceof Error ? e.message : '操作失败'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await getSessions(page.value, size)
    sessions.value = result.items
    total.value = result.total
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function prevPage() {
  if (page.value > 1) {
    page.value -= 1
    load()
  }
}

function nextPage() {
  if (page.value < totalPages.value) {
    page.value += 1
    load()
  }
}

function formatTime(value: number | null): string {
  return value ? new Date(value).toLocaleString() : '-'
}

async function revoke(session: AdminSession) {
  if (!window.confirm(`确定撤销「${session.email}」的这条会话吗？`)) {
    return
  }

  actionId.value = session.id
  error.value = ''
  try {
    await revokeSession(session.id)
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    actionId.value = null
  }
}

onMounted(load)
</script>

<template>
  <section class="panel">
    <div class="toolbar">
      <span class="muted">当前活跃会话 {{ total }} 条</span>
      <button class="btn" type="button" :disabled="loading" @click="load">刷新</button>
    </div>

    <div class="panel-body">
      <p v-if="error" class="alert error">{{ error }}</p>

      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>ID</th>
              <th>用户</th>
              <th>IP</th>
              <th>创建时间</th>
              <th>最近活跃</th>
              <th>到期时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="session in sessions" :key="session.id">
              <td>{{ session.id }}</td>
              <td>
                <div class="user-cell">
                  <strong>{{ session.nickname }}</strong>
                  <span class="muted">{{ session.email }}</span>
                </div>
              </td>
              <td class="mono">{{ session.ip || '-' }}</td>
              <td class="muted">{{ formatTime(session.createdAt) }}</td>
              <td class="muted">{{ formatTime(session.lastSeenAt) }}</td>
              <td class="muted">{{ formatTime(session.expiresAt) }}</td>
              <td>
                <button
                  class="btn btn-sm btn-danger"
                  type="button"
                  :disabled="actionId !== null"
                  @click="revoke(session)"
                >
                  撤销
                </button>
              </td>
            </tr>
            <tr v-if="!sessions.length && !loading">
              <td colspan="7" class="empty">暂无活跃会话</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div class="pagination">
      <span>第 {{ page }} / {{ totalPages }} 页</span>
      <div class="pagination-actions">
        <button class="btn btn-sm" type="button" :disabled="page <= 1 || loading" @click="prevPage">
          上一页
        </button>
        <button
          class="btn btn-sm"
          type="button"
          :disabled="page >= totalPages || loading"
          @click="nextPage"
        >
          下一页
        </button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.user-cell {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 180px;
}

.user-cell strong {
  font-size: 13px;
}

.user-cell span {
  font-size: 12px;
}

.mono {
  font-family: Consolas, "Courier New", monospace;
  font-size: 12px;
}
</style>
