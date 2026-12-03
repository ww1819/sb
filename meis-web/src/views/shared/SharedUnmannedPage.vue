<template>
  <div class="shared-unmanned-page">
    <el-tabs v-model="tab">
      <el-tab-pane label="扫母端开锁/归还" name="scan">
        <el-card shadow="never" class="panel">
          <template #header>
            <div class="hdr">
              <span>无人值守开锁 / 归还</span>
              <el-tag :type="skipEnabled ? 'warning' : 'info'" size="small">
                {{ skipEnabled ? '免审开关已开 · 须在授权名单' : '免审开关关闭 · 须先有批准借出单' }}
              </el-tag>
            </div>
          </template>
          <el-form label-width="108px" @submit.prevent>
            <el-form-item label="母端业务码" required>
              <div class="host-row">
                <el-input
                  v-model="hostCode"
                  placeholder="扫码或手输母端码"
                  clearable
                  @keyup.enter="preview"
                />
                <el-button :loading="previewing" @click="preview">预览</el-button>
              </div>
            </el-form-item>
            <el-form-item v-if="previewData" label="状态">
              <div class="preview-box">
                <p>{{ previewData.message }}</p>
                <p v-if="pairLabel">锁对：{{ pairLabel }}</p>
                <p v-if="deviceLabel">设备：{{ deviceLabel }}</p>
                <p v-if="loanLabel">借调：{{ loanLabel }}</p>
                <p>
                  锁状态：
                  {{ resolveCodedLabel({ dictType: 'lock_status', value: previewData.lock_status }) }}
                </p>
              </div>
            </el-form-item>
            <el-form-item label="操作">
              <el-button
                type="primary"
                :loading="acting === 'unlock'"
                :disabled="!canUnlock"
                @click="doUnlock"
              >
                开锁借出
              </el-button>
              <el-button
                type="success"
                :loading="acting === 'return'"
                :disabled="!canReturn"
                @click="doReturn"
              >
                合扣确认归还
              </el-button>
            </el-form-item>
          </el-form>
          <el-alert
            v-if="lastResult"
            :title="lastResultTitle"
            type="success"
            show-icon
            :closable="false"
            class="result"
          />
        </el-card>
      </el-tab-pane>

      <el-tab-pane label="免审授权（二期）" name="auth">
        <el-card shadow="never" class="panel">
          <div class="auth-toolbar">
            <el-switch
              v-model="skipEnabled"
              active-text="开启免审开锁"
              inactive-text="关闭"
              :loading="settingsSaving"
              @change="saveSettings"
            />
            <el-button type="primary" @click="openAuthForm()">新增授权</el-button>
            <el-button :loading="authLoading" @click="loadAuth">刷新</el-button>
          </div>
          <p class="hint">
            开关默认关闭。开启后，名单内用户可在无批准借出单时直接开锁（系统自动生成已批准借出单）；归还仍合扣扫码。
          </p>
          <el-table v-loading="authLoading" :data="authRows" size="small" stripe>
            <el-table-column prop="user_name" label="用户" min-width="120" />
            <el-table-column label="设备范围" min-width="160">
              <template #default="{ row }">
                {{ row.device_id ? `${row.device_code || ''} ${row.device_name || ''}`.trim() : '全部绑锁设备' }}
              </template>
            </el-table-column>
            <el-table-column prop="is_active" label="启用" width="80">
              <template #default="{ row }">{{ row.is_active ? '是' : '否' }}</template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="120" show-overflow-tooltip />
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button link type="danger" @click="removeAuth(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-tab-pane>
    </el-tabs>

    <AppModal v-model="authFormVisible" title="新增免审授权" size="md">
      <el-form label-width="96px">
        <el-form-item label="用户 ID" required>
          <el-input v-model="authForm.user_id" placeholder="用户 UUID（可从用户管理复制）" />
        </el-form-item>
        <el-form-item label="设备 ID">
          <el-input v-model="authForm.device_id" placeholder="空=全部绑锁设备；否则填设备 UUID" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="authForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="authFormVisible = false">取消</el-button>
        <el-button type="primary" :loading="authSaving" @click="saveAuth">保存</el-button>
      </template>
    </AppModal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '@/api/http'
import AppModal from '@/components/AppModal.vue'
import { resolveCodedLabel } from '@/i18n/resolveCodedLabel'

const tab = ref('scan')
const hostCode = ref('')
const previewing = ref(false)
const acting = ref<'unlock' | 'return' | null>(null)
const previewData = ref<Record<string, unknown> | null>(null)
const lastResult = ref<Record<string, unknown> | null>(null)

const skipEnabled = ref(false)
const settingsSaving = ref(false)
const authLoading = ref(false)
const authRows = ref<Record<string, unknown>[]>([])
const authFormVisible = ref(false)
const authSaving = ref(false)
const authForm = ref({ user_id: '', device_id: '', remark: '' })

const pair = computed(() => (previewData.value?.pair as Record<string, unknown>) || null)
const pairLabel = computed(() => {
  if (!pair.value) return ''
  return `${pair.value.lock_pair_no || ''} ${pair.value.lock_name || ''}`.trim()
})
const deviceLabel = computed(() => {
  if (!pair.value) return ''
  const code = pair.value.device_code || ''
  const name = pair.value.device_name || ''
  if (!code && !name) return ''
  return `${code} ${name}`.trim()
})
const loanLabel = computed(() => {
  const onLoan = previewData.value?.on_loan as Record<string, unknown> | undefined
  const approved = previewData.value?.approved_loan as Record<string, unknown> | undefined
  const loan = onLoan || approved
  if (!loan) return ''
  return `${loan.loan_no || ''}（${loan.status || ''}）`
})
const canUnlock = computed(() => previewData.value?.suggested_action === 'unlock')
const canReturn = computed(() => previewData.value?.suggested_action === 'return')
const lastResultTitle = computed(() => {
  if (!lastResult.value) return ''
  const action = String(lastResult.value.action || '')
  if (action === 'unlocked') return '开锁成功，计费已开始'
  if (action === 'already_on_loan') return '设备已在借出中'
  if (action === 'returned') return '归还成功，计费已结束'
  return `操作完成：${action}`
})

async function loadSettings() {
  try {
    const { data } = await http.get('/shared/unmanned-auth/settings')
    skipEnabled.value = !!data.data?.skip_approval_enabled
  } catch {
    /* 锁能力关闭时忽略 */
  }
}

async function saveSettings(val: string | number | boolean) {
  settingsSaving.value = true
  try {
    const { data } = await http.put('/shared/unmanned-auth/settings', {
      skip_approval_enabled: !!val,
      client: 'web'
    })
    skipEnabled.value = !!data.data?.skip_approval_enabled
    ElMessage.success(skipEnabled.value ? '已开启免审开锁' : '已关闭免审开锁')
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
    await loadSettings()
  } finally {
    settingsSaving.value = false
  }
}

async function loadAuth() {
  authLoading.value = true
  try {
    const { data } = await http.get('/shared/unmanned-auth/page', { params: { page: 1, size: 100 } })
    authRows.value = data.data?.records ?? []
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '加载授权失败')
  } finally {
    authLoading.value = false
  }
}

function openAuthForm() {
  authForm.value = { user_id: '', device_id: '', remark: '' }
  authFormVisible.value = true
}

async function saveAuth() {
  if (!authForm.value.user_id.trim()) {
    ElMessage.warning('请填写用户 ID')
    return
  }
  authSaving.value = true
  try {
    await http.post('/shared/unmanned-auth', {
      user_id: authForm.value.user_id.trim(),
      device_id: authForm.value.device_id.trim() || null,
      remark: authForm.value.remark,
      client: 'web'
    })
    ElMessage.success('已保存')
    authFormVisible.value = false
    await loadAuth()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '保存失败')
  } finally {
    authSaving.value = false
  }
}

async function removeAuth(row: Record<string, unknown>) {
  try {
    await ElMessageBox.confirm('确认删除该授权？', '删除', { type: 'warning' })
  } catch {
    return
  }
  try {
    await http.delete(`/shared/unmanned-auth/${row.id}`, { data: { client: 'web' } })
    ElMessage.success('已删除')
    await loadAuth()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '删除失败')
  }
}

async function preview() {
  const code = hostCode.value.trim()
  if (!code) {
    ElMessage.warning('请输入母端码')
    return
  }
  previewing.value = true
  lastResult.value = null
  try {
    const { data } = await http.get('/shared/lock/unmanned/preview', { params: { hostCode: code } })
    previewData.value = data.data
    if (data.data?.skip_approval_enabled != null) {
      skipEnabled.value = !!data.data.skip_approval_enabled
    }
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '预览失败')
    previewData.value = null
  } finally {
    previewing.value = false
  }
}

async function doUnlock() {
  try {
    await ElMessageBox.confirm('确认开锁借出？计费从开锁时刻起算。', '开锁借出', { type: 'warning' })
  } catch {
    return
  }
  acting.value = 'unlock'
  try {
    const { data } = await http.post('/shared/lock/unlock', {
      host_code: hostCode.value.trim(),
      client: 'web'
    })
    lastResult.value = data.data
    ElMessage.success('开锁成功')
    await preview()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '开锁失败')
  } finally {
    acting.value = null
  }
}

async function doReturn() {
  try {
    await ElMessageBox.confirm('确认合扣后已关锁并归还？', '合扣归还', { type: 'warning' })
  } catch {
    return
  }
  acting.value = 'return'
  try {
    const { data } = await http.post('/shared/lock/return-confirm', {
      host_code: hostCode.value.trim(),
      client: 'web'
    })
    lastResult.value = data.data
    ElMessage.success('归还成功')
    await preview()
  } catch (e: unknown) {
    const err = e as { response?: { data?: { message?: string } } }
    ElMessage.error(err?.response?.data?.message || '归还失败')
  } finally {
    acting.value = null
  }
}

onMounted(async () => {
  await loadSettings()
  await loadAuth()
})
</script>

<style scoped>
.shared-unmanned-page {
  padding: 12px;
}
.panel {
  margin-bottom: 12px;
}
.hdr {
  display: flex;
  align-items: center;
  gap: 10px;
}
.host-row {
  display: flex;
  gap: 8px;
  width: 100%;
}
.preview-box {
  line-height: 1.6;
  color: var(--el-text-color-regular);
}
.result {
  margin-top: 12px;
}
.auth-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 8px;
}
.hint {
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
</style>
