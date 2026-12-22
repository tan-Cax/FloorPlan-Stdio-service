<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  deleteAppVersion,
  getAppVersions,
  offlineAppVersion,
  publishAppVersion,
  uploadAppVersion,
} from '../api/admin'
import type { AppPlatform, AppVersionItem } from '../api/admin'

const versions = ref<AppVersionItem[]>([])
const platformFilter = ref('')
const loading = ref(false)
const error = ref('')
const notice = ref('')
const uploading = ref(false)
const busyId = ref<number | null>(null)
const fileInput = ref<HTMLInputElement | null>(null)

const form = reactive({
  platform: 'android' as AppPlatform,
  versionCode: 2,
  versionName: '1.1.0',
  releaseNotes: '',
  forceUpdate: false,
  minSupportedVersion: 0,
  fileName: '',
})
let selectedFile: File | null = null

function formatBytes(bytes: number): string {
  const mb = bytes / 1024 / 1024
  return mb >= 1 ? `${mb.toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`
}

function formatTime(value: number | null | undefined): string {
  return value ? new Date(value).toLocaleString() : '-'
}

function statusLabel(status: AppVersionItem['status']): string {
  if (status === 'PUBLISHED') return '已发布'
  if (status === 'OFFLINE') return '已下线'
  return '草稿'
}

function platformLabel(platform: string): string {
  return platform === 'android' ? 'Android' : platform === 'windows' ? 'Windows PC' : platform
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    versions.value = await getAppVersions(platformFilter.value)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载版本失败'
  } finally {
    loading.value = false
  }
}

function onFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  selectedFile = input.files?.[0] ?? null
  form.fileName = selectedFile?.name ?? ''
}

function resetForm() {
  form.releaseNotes = ''
  form.forceUpdate = false
  form.minSupportedVersion = 0
  form.fileName = ''
  selectedFile = null
  if (fileInput.value) {
    fileInput.value.value = ''
  }
}

async function upload() {
  if (uploading.value) return
  error.value = ''
  notice.value = ''
  if (!Number.isInteger(Number(form.versionCode)) || Number(form.versionCode) <= 0) {
    error.value = 'versionCode 必须是正整数'
    return
  }
  if (!form.versionName.trim()) {
    error.value = '请填写版本名称'
    return
  }
  if (!selectedFile) {
    error.value = '请选择安装包文件'
    return
  }
  uploading.value = true
  try {
    const data = new FormData()
    data.append('platform', form.platform)
    data.append('versionCode', String(form.versionCode))
    data.append('versionName', form.versionName.trim())
    data.append('releaseNotes', form.releaseNotes.trim())
    data.append('forceUpdate', String(form.forceUpdate))
    data.append('minSupportedVersion', String(form.minSupportedVersion || 0))
    data.append('file', selectedFile)
    const created = await uploadAppVersion(data)
    notice.value = `已上传 ${platformLabel(created.platform)} v${created.versionName}（#${created.versionCode}），当前为草稿，请点击“发布”后客户端才会检测到更新`
    form.versionCode = Number(form.versionCode) + 1
    form.versionName = ''
    resetForm()
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '上传失败'
  } finally {
    uploading.value = false
  }
}

async function publish(item: AppVersionItem) {
  if (busyId.value !== null) return
  if (!window.confirm(`确定发布 ${platformLabel(item.platform)} v${item.versionName}（#${item.versionCode}）吗？同平台旧的已发布版本会自动下线。`)) {
    return
  }
  busyId.value = item.id
  error.value = ''
  notice.value = ''
  try {
    await publishAppVersion(item.id)
    notice.value = `已发布 ${platformLabel(item.platform)} v${item.versionName}（#${item.versionCode}）`
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '发布失败'
  } finally {
    busyId.value = null
  }
}

async function offline(item: AppVersionItem) {
  if (busyId.value !== null) return
  if (!window.confirm(`确定下线 ${platformLabel(item.platform)} v${item.versionName}（#${item.versionCode}）吗？下线后客户端不再检测到该版本。`)) {
    return
  }
  busyId.value = item.id
  error.value = ''
  notice.value = ''
  try {
    await offlineAppVersion(item.id)
    notice.value = `已下线 ${platformLabel(item.platform)} v${item.versionName}`
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '下线失败'
  } finally {
    busyId.value = null
  }
}

async function remove(item: AppVersionItem) {
  if (busyId.value !== null) return
  if (!window.confirm(`确定删除 ${platformLabel(item.platform)} v${item.versionName}（#${item.versionCode}）及其安装包吗？`)) {
    return
  }
  busyId.value = item.id
  error.value = ''
  notice.value = ''
  try {
    await deleteAppVersion(item.id)
    notice.value = '版本已删除'
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    busyId.value = null
  }
}

onMounted(load)
</script>

<template>
  <div class="version-page">
    <p v-if="error" class="alert error">{{ error }}</p>
    <p v-if="notice" class="alert success">{{ notice }}</p>

    <section class="panel">
      <div class="panel-header">
        <h2 class="panel-title">上传新版本</h2>
        <span class="hint">发布后客户端进入时自动检测</span>
      </div>
      <div class="panel-body">
        <div class="upload-grid">
          <label class="field">
            <span>平台</span>
            <select v-model="form.platform">
              <option value="android">Android（.apk）</option>
              <option value="windows">Windows PC（.zip / .exe / .msi）</option>
            </select>
          </label>
          <label class="field">
            <span>versionCode（整数递增）</span>
            <input v-model.number="form.versionCode" type="number" min="1" step="1" />
          </label>
          <label class="field">
            <span>版本名称 versionName</span>
            <input v-model="form.versionName" type="text" maxlength="60" placeholder="例如 1.1.0" />
          </label>
          <label class="field">
            <span>最低兼容 versionCode</span>
            <input v-model.number="form.minSupportedVersion" type="number" min="0" step="1" />
          </label>
          <label class="field wide">
            <span>更新说明</span>
            <textarea v-model="form.releaseNotes" rows="3" maxlength="2000" placeholder="1. 新增…；2. 修复…"></textarea>
          </label>
          <label class="field check-field">
            <input v-model="form.forceUpdate" type="checkbox" />
            <span>强制更新（低于最低兼容版本也会强制更新）</span>
          </label>
          <div class="field wide">
            <span>安装包文件：{{ form.fileName || '未选择' }}</span>
            <input ref="fileInput" type="file" accept=".apk,.zip,.exe,.msi,.7z" @change="onFileChange" />
          </div>
        </div>
        <div class="actions">
          <button class="btn btn-primary" type="button" :disabled="uploading" @click="upload">
            {{ uploading ? '上传中...' : '上传为草稿' }}
          </button>
          <span class="hint">上传后自动计算 SHA-256 与大小；需点击“发布”才会对客户端生效。</span>
        </div>
      </div>
    </section>

    <section class="panel">
      <div class="panel-header">
        <h2 class="panel-title">版本列表（{{ versions.length }}）</h2>
        <div class="filter-row">
          <select v-model="platformFilter" @change="load">
            <option value="">全部平台</option>
            <option value="android">Android</option>
            <option value="windows">Windows PC</option>
          </select>
          <button class="btn btn-sm" type="button" :disabled="loading" @click="load">
            {{ loading ? '刷新中...' : '刷新' }}
          </button>
        </div>
      </div>
      <div class="panel-body">
        <p v-if="!versions.length && !loading" class="empty">暂无版本记录，请先上传一个安装包。</p>
        <div v-else class="table-wrap">
          <table class="version-table">
            <thead>
              <tr>
                <th>平台</th>
                <th>版本</th>
                <th>大小 / SHA-256</th>
                <th>策略</th>
                <th>状态</th>
                <th>时间</th>
                <th>说明</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in versions" :key="item.id">
                <td>{{ platformLabel(item.platform) }}</td>
                <td>
                  <strong>v{{ item.versionName }}</strong>
                  <div class="sub">#{{ item.versionCode }}</div>
                </td>
                <td>
                  <div>{{ formatBytes(item.sizeBytes) }}</div>
                  <div class="sub mono" :title="item.sha256">{{ item.sha256.slice(0, 12) }}…</div>
                  <div class="sub" :title="item.fileName">{{ item.fileName }}</div>
                </td>
                <td>
                  <span v-if="item.forceUpdate" class="badge badge-red">强制</span>
                  <span v-else class="badge">可选</span>
                  <div class="sub">最低 #{{ item.minSupportedVersion }}</div>
                </td>
                <td>
                  <span
                    class="badge"
                    :class="{
                      'badge-green': item.status === 'PUBLISHED',
                      'badge-gray': item.status === 'DRAFT',
                      'badge-red': item.status === 'OFFLINE',
                    }"
                  >
                    {{ statusLabel(item.status) }}
                  </span>
                </td>
                <td>
                  <div>创建 {{ formatTime(item.createdAt) }}</div>
                  <div v-if="item.publishedAt" class="sub">发布 {{ formatTime(item.publishedAt) }}</div>
                </td>
                <td class="notes">{{ item.releaseNotes || '-' }}</td>
                <td>
                  <div class="row-actions">
                    <button
                      v-if="item.status !== 'PUBLISHED'"
                      class="btn btn-sm btn-primary"
                      type="button"
                      :disabled="busyId === item.id"
                      @click="publish(item)"
                    >
                      发布
                    </button>
                    <button
                      v-if="item.status === 'PUBLISHED'"
                      class="btn btn-sm"
                      type="button"
                      :disabled="busyId === item.id"
                      @click="offline(item)"
                    >
                      下线
                    </button>
                    <a
                      v-if="item.downloadUrl"
                      class="btn btn-sm"
                      :href="item.downloadUrl"
                      target="_blank"
                      rel="noopener"
                    >
                      下载
                    </a>
                    <button
                      v-if="item.status !== 'PUBLISHED'"
                      class="btn btn-sm btn-danger"
                      type="button"
                      :disabled="busyId === item.id"
                      @click="remove(item)"
                    >
                      删除
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.version-page {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.upload-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px 18px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
  color: var(--muted);
  font-weight: 600;
}

.field.wide {
  grid-column: 1 / -1;
}

.field input[type='text'],
.field input[type='number'],
.field select,
.field textarea,
.filter-row select {
  border: 1px solid var(--line);
  border-radius: 8px;
  padding: 8px 10px;
  font-size: 13px;
  background: #fff;
  color: var(--text);
  font-weight: 400;
}

.field textarea {
  resize: vertical;
}

.check-field {
  grid-column: 1 / -1;
  flex-direction: row;
  align-items: center;
  gap: 8px;
  color: var(--text);
}

.actions {
  margin-top: 16px;
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.hint {
  color: var(--muted);
  font-size: 12px;
  font-weight: 400;
}

.filter-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.table-wrap {
  overflow-x: auto;
}

.version-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.version-table th,
.version-table td {
  text-align: left;
  padding: 10px 8px;
  border-bottom: 1px solid var(--line);
  vertical-align: top;
}

.version-table th {
  color: var(--muted);
  font-size: 12px;
  white-space: nowrap;
}

.sub {
  margin-top: 3px;
  color: var(--muted);
  font-size: 11px;
}

.mono {
  font-family: Consolas, "Courier New", monospace;
}

.notes {
  max-width: 240px;
  white-space: pre-wrap;
  word-break: break-word;
  color: #475569;
  font-size: 12px;
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.badge-gray {
  background: #f1f5f9;
  color: #64748b;
}

.alert {
  margin: 0;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 13px;
}

.alert.error {
  color: #b91c1c;
  background: #fef2f2;
  border: 1px solid #fecaca;
}

.alert.success {
  color: #047857;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
}

.empty {
  color: var(--muted);
  font-size: 13px;
  margin: 0;
}

@media (max-width: 1100px) {
  .upload-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
