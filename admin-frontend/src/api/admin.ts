import { http } from './http'
import type { ApiResponse } from './auth'

export interface PageResponse<T> {
  page: number
  size: number
  total: number
  items: T[]
}

export interface AdminUser {
  id: number
  email: string
  nickname: string
  role: 'ADMIN' | 'USER'
  status: number
  locked: boolean
  lockedUntil: number | null
  failedLoginCount: number
  createdAt: number
  lastLoginAt: number | null
}

export interface AdminSession {
  id: number
  userId: number
  email: string
  nickname: string
  createdAt: number
  expiresAt: number
  lastSeenAt: number | null
  ip: string | null
  userAgent: string | null
}

export interface Overview {
  totalUsers: number
  activeUsers: number
  disabledUsers: number
  adminUsers: number
  activeSessions: number
  uptimeMs: number
  serverTime: string
}

export interface SystemInfo {
  javaVersion: string
  osName: string
  osArch: string
  availableProcessors: number
  dbUrl: string
  totalUsers: number
  totalSessions: number
  activeSessions: number
  uptimeMs: number
  usedMemoryBytes: number
  maxMemoryBytes: number
  serverTime: string
}

export type AppPlatform = 'android' | 'windows'

export interface AppVersionItem {
  id: number
  platform: AppPlatform
  versionCode: number
  versionName: string
  fileName: string
  sizeBytes: number
  sha256: string
  releaseNotes: string
  forceUpdate: boolean
  minSupportedVersion: number
  status: 'DRAFT' | 'PUBLISHED' | 'OFFLINE'
  createdAt: number
  publishedAt: number | null
  downloadUrl: string | null
}

async function getData<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const { data } = await http.get<ApiResponse<T>>(url, { params })
  return data.data
}

export function getOverview(): Promise<Overview> {
  return getData<Overview>('/admin/overview')
}

export function getUsers(page = 1, size = 10, keyword = ''): Promise<PageResponse<AdminUser>> {
  return getData<PageResponse<AdminUser>>('/admin/users', { page, size, keyword })
}

export async function updateUserStatus(id: number, status: number): Promise<void> {
  await http.patch<ApiResponse<null>>(`/admin/users/${id}/status`, { status })
}

export async function updateUserRole(id: number, role: 'ADMIN' | 'USER'): Promise<void> {
  await http.patch<ApiResponse<null>>(`/admin/users/${id}/role`, { role })
}

export async function unlockUser(id: number): Promise<void> {
  await http.post<ApiResponse<null>>(`/admin/users/${id}/unlock`)
}

export function getSessions(page = 1, size = 10): Promise<PageResponse<AdminSession>> {
  return getData<PageResponse<AdminSession>>('/admin/sessions', { page, size })
}

export async function revokeSession(id: number): Promise<void> {
  await http.delete<ApiResponse<null>>(`/admin/sessions/${id}`)
}

export function getSystem(): Promise<SystemInfo> {
  return getData<SystemInfo>('/admin/system')
}

export function getAppVersions(platform = ''): Promise<AppVersionItem[]> {
  return getData<AppVersionItem[]>('/admin/app-versions', platform ? { platform } : undefined)
}

export async function uploadAppVersion(formData: FormData): Promise<AppVersionItem> {
  const { data } = await http.post<ApiResponse<AppVersionItem>>('/admin/app-versions', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 300000,
  })
  return data.data
}

export async function publishAppVersion(id: number): Promise<AppVersionItem> {
  const { data } = await http.patch<ApiResponse<AppVersionItem>>(`/admin/app-versions/${id}/publish`)
  return data.data
}

export async function offlineAppVersion(id: number): Promise<AppVersionItem> {
  const { data } = await http.patch<ApiResponse<AppVersionItem>>(`/admin/app-versions/${id}/offline`)
  return data.data
}

export async function deleteAppVersion(id: number): Promise<void> {
  await http.delete<ApiResponse<null>>(`/admin/app-versions/${id}`)
}
