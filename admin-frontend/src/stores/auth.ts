import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import axios from 'axios'
import * as authApi from '../api/auth'
import type { User } from '../api/auth'

function extractMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const data = error.response?.data as { message?: string } | undefined
    return data?.message || error.message || '请求失败'
  }
  if (error instanceof Error) {
    return error.message
  }
  return '请求失败'
}

export const useAdminAuthStore = defineStore('adminAuth', () => {
  const user = ref<User | null>(null)
  const initialized = ref(false)
  const loading = ref(false)
  const error = ref('')

  const isAdmin = computed(() => user.value?.role === 'ADMIN')

  function clearError() {
    error.value = ''
  }

  async function restore() {
    try {
      const response = await authApi.me()
      if (response.data.role === 'ADMIN') {
        user.value = response.data
      } else {
        user.value = null
      }
    } catch (e) {
      user.value = null
      if (!(axios.isAxiosError(e) && e.response?.status === 401)) {
        error.value = extractMessage(e)
      }
    } finally {
      initialized.value = true
    }
  }

  async function login(email: string, password: string): Promise<boolean> {
    loading.value = true
    error.value = ''

    try {
      const response = await authApi.login(email, password)
      if (response.data.user.role !== 'ADMIN') {
        await authApi.logout().catch(() => undefined)
        throw new Error('该账号不是管理员')
      }
      user.value = response.data.user
      return true
    } catch (e) {
      error.value = extractMessage(e)
      user.value = null
      return false
    } finally {
      loading.value = false
    }
  }

  async function logout(): Promise<void> {
    loading.value = true
    try {
      await authApi.logout().catch(() => undefined)
    } finally {
      user.value = null
      loading.value = false
    }
  }

  return {
    user,
    initialized,
    loading,
    error,
    isAdmin,
    clearError,
    restore,
    login,
    logout,
  }
})
