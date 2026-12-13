<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import axios from 'axios'
import { getUsers, unlockUser, updateUserRole, updateUserStatus } from '../api/admin'
import type { AdminUser } from '../api/admin'
import { useAdminAuthStore } from '../stores/auth'

const auth = useAdminAuthStore()

const users = ref<AdminUser[]>([])
const page = ref(1)
const size = 10
const total = ref(0)
const keyword = ref('')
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
    const result = await getUsers(page.value, size, keyword.value)
    users.value = result.items
    total.value = result.total
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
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

function isSelf(user: AdminUser): boolean {
  return user.id === auth.user?.id
}

async function toggleStatus(user: AdminUser) {
  const nextStatus = user.status === 1 ? 0 : 1
  const action = nextStatus === 0 ? '禁用' : '启用'
  if (!window.confirm(`确定${action}用户「${user.email}」吗？`)) {
    return
  }

  actionId.value = user.id
  error.value = ''
  try {
    await updateUserStatus(user.id, nextStatus)
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    actionId.value = null
  }
}

async function toggleRole(user: AdminUser) {
  const nextRole = user.role === 'ADMIN' ? 'USER' : 'ADMIN'
  const action = nextRole === 'ADMIN' ? '设为管理员' : '取消管理员'
  if (!window.confirm(`确定将「${user.email}」${action}吗？`)) {
    return
  }

  actionId.value = user.id
  error.value = ''
  try {
    await updateUserRole(user.id, nextRole)
    await load()
  } catch (e) {
    error.value = errorMessage(e)
  } finally {
    actionId.value = null
  }
}

async function unlock(user: AdminUser) {
  if (!window.confirm(`确定解除「${user.email}」的登录锁定吗？解除后该账号可以立即尝试登录。`)) {
    return
  }

  actionId.value = user.id
  error.value = ''
  try {
    await unlockUser(user.id)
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
      <form @submit.prevent="search">
        <input
          v-model="keyword"
          class="input search-input"
          type="search"
          placeholder="搜索邮箱或昵称"
        />
        <button class="btn btn-primary" type="submit" :disabled="loading">搜索</button>
        <button class="btn" type="button" :disabled="loading" @click="load">刷新</button>
      </form>
      <span class="muted">共 {{ total }} 个用户</span>
    </div>

    <div class="panel-body">
      <p v-if="error" class="alert error">{{ error }}</p>

      <div class="table-wrap">
        <table class="table">
          <thead>
            <tr>
              <th>ID</th>
              <th>邮箱</th>
              <th>昵称</th>
              <th>角色</th>
              <th>状态</th>
              <th>登录锁定</th>
              <th>最近登录</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in users" :key="user.id">
              <td>{{ user.id }}</td>
              <td class="email-cell">
                {{ user.email }}
                <span v-if="isSelf(user)" class="self-tag">当前账号</span>
              </td>
              <td>{{ user.nickname }}</td>
              <td>
                <span class="badge" :class="user.role === 'ADMIN' ? 'badge-purple' : 'badge-gray'">
                  {{ user.role === 'ADMIN' ? '管理员' : '普通用户' }}
                </span>
              </td>
              <td>
                <span class="badge" :class="user.status === 1 ? 'badge-green' : 'badge-red'">
                  {{ user.status === 1 ? '正常' : '已禁用' }}
                </span>
              </td>
              <td>
                <span class="badge" :class="user.locked ? 'badge-orange' : 'badge-green'">
                  {{ user.locked ? '已锁定' : '未锁定' }}
                </span>
                <div v-if="user.locked" class="lock-detail">
                  至 {{ formatTime(user.lockedUntil) }}
                </div>
                <div v-if="user.failedLoginCount > 0" class="lock-detail">
                  失败 {{ user.failedLoginCount }} 次
                </div>
              </td>
              <td class="muted">{{ formatTime(user.lastLoginAt) }}</td>
              <td>
                <div class="row-actions">
                  <button
                    v-if="user.locked"
                    class="btn btn-sm btn-primary"
                    type="button"
                    :disabled="actionId !== null"
                    @click="unlock(user)"
                  >
                    解除锁定
                  </button>
                  <button
                    class="btn btn-sm"
                    type="button"
                    :disabled="isSelf(user) || actionId !== null"
                    @click="toggleRole(user)"
                  >
                    {{ user.role === 'ADMIN' ? '取消管理员' : '设为管理员' }}
                  </button>
                  <button
                    class="btn btn-sm"
                    :class="user.status === 1 ? 'btn-danger' : 'btn-primary'"
                    type="button"
                    :disabled="isSelf(user) || actionId !== null"
                    @click="toggleStatus(user)"
                  >
                    {{ user.status === 1 ? '禁用' : '启用' }}
                  </button>
                </div>
              </td>
            </tr>
            <tr v-if="!users.length && !loading">
              <td colspan="8" class="empty">暂无用户</td>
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
.search-input {
  width: 240px;
}

.email-cell {
  min-width: 160px;
  white-space: normal;
  word-break: break-all;
}

.table th,
.table td {
  padding-left: 8px;
  padding-right: 8px;
}

.self-tag {
  display: inline-block;
  margin-left: 8px;
  padding: 2px 6px;
  border-radius: 999px;
  background: #eff6ff;
  color: #1d4ed8;
  font-size: 11px;
  font-weight: 600;
}

.badge-orange {
  background: #fff7ed;
  color: #c2410c;
}

.lock-detail {
  margin-top: 4px;
  color: #64748b;
  font-size: 11px;
  white-space: normal;
}

.row-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
</style>
