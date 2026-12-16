<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { request } from '../composables/api'
import {
  type AdminUserDto,
  type ContentStatisticsDto,
  type HttpMetrics,
  type MetricSeries,
  type RoleName,
  formatBytes,
} from '../types/admin'

import {
  Activity,
  AlertCircle,
  BarChart3,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  EyeOff,
  FileAudio,
  HardDrive,
  Image as ImageIcon,
  KeyRound,
  Loader2,
  Lock,
  RotateCw,
  Search,
  Unlock,
  Users,
  X,
  XCircle,
} from '@lucide/vue'

import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { Badge } from '@/components/ui/badge'
import { Separator } from '@/components/ui/separator'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'

type Tab = 'overview' | 'users' | 'monitoring'
type UserFilter = 'all' | 'clients' | 'authors' | 'moderators'

const activeTab = ref<Tab>('overview')

const stats = ref<ContentStatisticsDto | null>(null)
const statsLoading = ref(false)
const statsError = ref<string | null>(null)

const searchReadonly = ref(true)
const passwordReadonly = ref(true)

async function loadStats() {
  statsLoading.value = true
  statsError.value = null
  try {
    stats.value = await request<ContentStatisticsDto>('/rest-api/admin/stats')
  } catch (e) {
    statsError.value = e instanceof Error ? e.message : 'Не удалось загрузить статистику'
  } finally {
    statsLoading.value = false
  }
}

// --- Пользователи ---
const users = ref<AdminUserDto[]>([])
const usersLoading = ref(false)
const usersError = ref<string | null>(null)
const userFilter = ref<UserFilter>('all')
const userSearch = ref('')
const offset = ref(0)
const limit = 20
const actionLoadingId = ref<string | null>(null)

// Модалка сброса пароля
const passwordModalUser = ref<AdminUserDto | null>(null)
const newPassword = ref('')
const passwordError = ref<string | null>(null)
const passwordSaving = ref(false)

// Модалка статистики пользователя
const userStatsModalUser = ref<AdminUserDto | null>(null)
const userStatsData = ref<ContentStatisticsDto | null>(null)
const userStatsLoading = ref(false)
const userStatsError = ref<string | null>(null)

let searchDebounce: ReturnType<typeof setTimeout> | null = null

async function loadUsers() {
  usersLoading.value = true
  usersError.value = null
  try {
    const q = userSearch.value.trim()
    let url: string
    if (q) {
      url = `/rest-api/admin/users?search=${encodeURIComponent(q)}&offset=${offset.value}&limit=${limit}`
    } else if (userFilter.value === 'all') {
      url = `/rest-api/admin/users?offset=${offset.value}&limit=${limit}`
    } else {
      url = `/rest-api/admin/${userFilter.value}?offset=${offset.value}&limit=${limit}`
    }
    users.value = await request<AdminUserDto[]>(url)
  } catch (e) {
    usersError.value = e instanceof Error ? e.message : 'Ошибка загрузки пользователей'
  } finally {
    usersLoading.value = false
  }
}

watch(userFilter, () => {
  userSearch.value = ''
  offset.value = 0
  void loadUsers()
})

watch(userSearch, () => {
  if (searchDebounce) clearTimeout(searchDebounce)
  searchDebounce = setTimeout(() => {
    offset.value = 0
    void loadUsers()
  }, 300)
})

function prevPage() {
  if (offset.value === 0) return
  offset.value = Math.max(0, offset.value - limit)
  void loadUsers()
}

function nextPage() {
  if (users.value.length < limit) return
  offset.value += limit
  void loadUsers()
}

async function toggleBlockUser(user: AdminUserDto) {
  actionLoadingId.value = user.id
  usersError.value = null
  try {
    const endpoint = user.blocked
        ? `/rest-api/admin/unblock/${user.id}`
        : `/rest-api/admin/block/${user.id}`
    await request<void>(endpoint, { method: 'POST' })
    user.blocked = !user.blocked
  } catch (e) {
    usersError.value = e instanceof Error ? e.message : 'Не удалось изменить статус блокировки'
  } finally {
    actionLoadingId.value = null
  }
}

function openPasswordModal(user: AdminUserDto) {
  passwordModalUser.value = user
  newPassword.value = ''
  passwordError.value = null
  passwordReadonly.value = true
}

async function submitPasswordReset() {
  if (!passwordModalUser.value) return
  if (!newPassword.value.trim() || newPassword.value.length > 256) {
    passwordError.value = 'Введите пароль от 1 до 256 символов'
    return
  }

  passwordSaving.value = true
  passwordError.value = null
  try {
    await request<void>(`/rest-api/admin/users/${passwordModalUser.value.id}/password`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ password: newPassword.value }),
    })
    passwordModalUser.value = null
    newPassword.value = ''
  } catch (e) {
    passwordError.value = e instanceof Error ? e.message : 'Ошибка при сбросе пароля'
  } finally {
    passwordSaving.value = false
  }
}

async function openUserStats(user: AdminUserDto) {
  userStatsModalUser.value = user
  userStatsData.value = null
  userStatsError.value = null
  userStatsLoading.value = true
  try {
    userStatsData.value = await request<ContentStatisticsDto>(`/rest-api/admin/users/${user.id}/stats`)
  } catch (e) {
    userStatsError.value = e instanceof Error ? e.message : 'Не удалось загрузить статистику автора'
  } finally {
    userStatsLoading.value = false
  }
}

function roleLabel(role: RoleName): string {
  const map: Record<RoleName, string> = {
    USER: 'Слушатель',
    AUTHOR: 'Автор',
    MODERATOR: 'Модератор',
    ADMIN: 'Админ',
  }
  return map[role] ?? role
}

// --- Мониторинг (Prometheus) ---
const metricMinutes = ref(60)
const metricNames = ref<string[]>([])
const selectedMetric = ref('jvm_memory_used_bytes')
const metricFilter = ref('')
const httpMetrics = ref<HttpMetrics | null>(null)
const metricSeries = ref<MetricSeries | null>(null)
const monitoringLoading = ref(false)
const seriesLoading = ref(false)
const monitoringError = ref<string | null>(null)

const PRESET_METRICS = [
  { name: 'jvm_memory_used_bytes', label: 'Память JVM' },
  { name: 'process_cpu_usage', label: 'CPU процесса' },
  { name: 'hikaricp_connections_active', label: 'БД пул (активные)' },
  { name: 'http_server_requests_seconds_count', label: 'HTTP запросы' },
]

const SERIES_COLORS = ['#2563eb', '#16a34a', '#d97706', '#dc2626', '#9333ea', '#0891b2']

const filteredMetricNames = computed(() => {
  const q = metricFilter.value.trim().toLowerCase()
  if (!q) return metricNames.value
  return metricNames.value.filter((n) => n.toLowerCase().includes(q))
})

async function loadMonitoring() {
  monitoringLoading.value = true
  monitoringError.value = null
  try {
    const [names, http] = await Promise.all([
      request<string[]>('/rest-api/admin/metrics'),
      request<HttpMetrics>(`/rest-api/admin/metrics/http?minutes=${metricMinutes.value}`),
    ])
    metricNames.value = names
    httpMetrics.value = http
    if (names.length && !names.includes(selectedMetric.value)) {
      selectedMetric.value = names[0]
    }
    await loadSeries()
  } catch (e) {
    monitoringError.value = e instanceof Error ? e.message : 'Prometheus недоступен'
  } finally {
    monitoringLoading.value = false
  }
}

async function loadSeries() {
  if (!selectedMetric.value) return
  seriesLoading.value = true
  try {
    metricSeries.value = await request<MetricSeries>(
        `/rest-api/admin/metrics/series?name=${encodeURIComponent(selectedMetric.value)}&minutes=${metricMinutes.value}`
    )
  } catch (e) {
    monitoringError.value = e instanceof Error ? e.message : 'Не удалось загрузить график метрики'
  } finally {
    seriesLoading.value = false
  }
}

watch(metricMinutes, () => {
  if (activeTab.value === 'monitoring') {
    void loadMonitoring()
  }
})

watch(selectedMetric, () => {
  if (activeTab.value === 'monitoring' && !monitoringError.value) {
    void loadSeries()
  }
})

watch(activeTab, (tab) => {
  if (tab === 'overview' && !stats.value) void loadStats()
  if (tab === 'users' && !users.value.length) void loadUsers()
  if (tab === 'monitoring' && !httpMetrics.value) void loadMonitoring()
})

const isCurrentTabLoading = computed(() => {
  if (activeTab.value === 'overview') return statsLoading.value
  if (activeTab.value === 'users') return usersLoading.value
  return monitoringLoading.value
})

function refreshCurrentTab() {
  if (activeTab.value === 'overview') void loadStats()
  else if (activeTab.value === 'users') void loadUsers()
  else void loadMonitoring()
}

// Подготовка данных для SVG-графика
const chartData = computed(() => {
  const raw = metricSeries.value?.series?.slice(0, 6) ?? []
  if (!raw.length) return null

  const parsed = raw.map((item, idx) => {
    const points = item.values
        .map(([ts, val]) => ({ ts, val: Number(val) }))
        .filter((p) => Number.isFinite(p.val))

    const labels = Object.entries(item.metric)
        .filter(([k]) => k !== '__name__' && k !== 'job' && k !== 'instance')
        .map(([k, v]) => `${k}=${v}`)
        .join(', ')

    return {
      label: labels || selectedMetric.value,
      color: SERIES_COLORS[idx % SERIES_COLORS.length],
      points,
      lastValue: points[points.length - 1]?.val ?? null,
    }
  })

  const allPoints = parsed.flatMap((s) => s.points)
  if (!allPoints.length) return null

  const minTs = Math.min(...allPoints.map((p) => p.ts))
  const maxTs = Math.max(...allPoints.map((p) => p.ts))
  const minVal = Math.min(...allPoints.map((p) => p.val))
  const maxVal = Math.max(...allPoints.map((p) => p.val))

  const width = 760
  const height = 220
  const padX = 12
  const padY = 16
  const tsSpan = maxTs - minTs || 1
  const valSpan = maxVal - minVal || 1

  const lines = parsed.map((s) => {
    const coords = s.points.map((p) => {
      const x = padX + ((p.ts - minTs) / tsSpan) * (width - padX * 2)
      const y =
          maxVal === minVal
              ? height / 2
              : height - padY - ((p.val - minVal) / valSpan) * (height - padY * 2)
      return `${x.toFixed(1)},${y.toFixed(1)}`
    })
    return {
      ...s,
      polyline: coords.join(' '),
    }
  })

  return { width, height, minVal, maxVal, lines }
})

function formatMetricVal(val: number | null): string {
  if (val === null || !Number.isFinite(val)) return '—'
  if (selectedMetric.value.includes('bytes')) return formatBytes(val)
  if (Math.abs(val) >= 1000) return Math.round(val).toLocaleString('ru-RU')
  if (Math.abs(val) < 1 && val !== 0) return val.toFixed(4)
  return val.toFixed(2)
}

function statusBadgeVariant(code: string): 'default' | 'secondary' | 'destructive' | 'outline' {
  if (code.startsWith('2')) return 'default'
  if (code.startsWith('5')) return 'destructive'
  if (code.startsWith('4')) return 'secondary'
  return 'outline'
}

onMounted(() => {
  void loadStats()
})
</script>

<template>
  <div class="w-full max-w-5xl mx-auto py-8 px-4 space-y-6 text-foreground">
    <div class="flex items-center justify-between gap-4">
      <div class="flex items-start gap-3">
        <div class="text-left">
          <h1
              class="text-2xl font-bold tracking-tight"
              style="color: var(--foreground); font-size: 1.5rem; line-height: 2rem;"
          >
            Панель администратора
          </h1>
          <p class="text-sm text-muted-foreground">
            Статистика контента, управление пользователями и метрики сервера
          </p>
        </div>
      </div>

      <Button
          variant="outline"
          size="sm"
          class="cursor-pointer shrink-0"
          :disabled="isCurrentTabLoading"
          @click="refreshCurrentTab"
      >
        <RotateCw class="size-3.5 mr-1.5" :class="{ 'animate-spin': isCurrentTabLoading }" />
        Обновить
      </Button>
    </div>

    <Separator />

    <!-- Табы в едином стиле с Профилем -->
    <Tabs v-model="activeTab" class="w-full">
      <TabsList class="grid w-full grid-cols-3">
        <TabsTrigger value="overview" class="cursor-pointer gap-1.5">
          <BarChart3 class="size-4" />
          <span>Обзор</span>
        </TabsTrigger>
        <TabsTrigger value="users" class="cursor-pointer gap-1.5">
          <Users class="size-4" />
          <span>Пользователи</span>
        </TabsTrigger>
        <TabsTrigger value="monitoring" class="cursor-pointer gap-1.5">
          <Activity class="size-4" />
          <span>Мониторинг</span>
        </TabsTrigger>
      </TabsList>

      <!-- ==================== ВКЛАДКА 1: ОБЗОР ==================== -->
      <TabsContent value="overview" class="mt-4 space-y-4">
        <Alert v-if="statsError" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertTitle>Ошибка загрузки</AlertTitle>
          <AlertDescription class="flex items-center justify-between">
            <span>{{ statsError }}</span>
            <Button size="sm" variant="outline" @click="loadStats">Повторить</Button>
          </AlertDescription>
        </Alert>

        <div v-else-if="statsLoading && !stats" class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-4">
          <div v-for="i in 5" :key="i" class="h-28 rounded-xl bg-muted/60 animate-pulse border" />
        </div>

        <template v-else-if="stats">
          <!-- Карточки материалов -->
          <div class="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-4">
            <Card>
              <CardHeader class="pb-2">
                <CardDescription class="flex items-center justify-between text-xs">
                  <span>Всего материалов</span>
                  <BarChart3 class="size-4 text-muted-foreground" />
                </CardDescription>
              </CardHeader>
              <CardContent>
                <div class="text-3xl font-bold tracking-tight text-foreground">
                  {{ stats.materialsTotal }}
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader class="pb-2">
                <CardDescription class="flex items-center justify-between text-xs">
                  <span>Опубликовано</span>
                  <CheckCircle2 class="size-4 text-green-600" />
                </CardDescription>
              </CardHeader>
              <CardContent>
                <div class="text-3xl font-bold tracking-tight text-foreground">
                  {{ stats.publishedMaterials }}
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader class="pb-2">
                <CardDescription class="flex items-center justify-between text-xs">
                  <span>На модерации</span>
                  <Clock class="size-4 text-amber-500" />
                </CardDescription>
              </CardHeader>
              <CardContent>
                <div class="text-3xl font-bold tracking-tight text-foreground">
                  {{ stats.pendingMaterials }}
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader class="pb-2">
                <CardDescription class="flex items-center justify-between text-xs">
                  <span>Отклонено</span>
                  <XCircle class="size-4 text-destructive" />
                </CardDescription>
              </CardHeader>
              <CardContent>
                <div class="text-3xl font-bold tracking-tight text-foreground">
                  {{ stats.rejectedMaterials }}
                </div>
              </CardContent>
            </Card>

            <Card>
              <CardHeader class="pb-2">
                <CardDescription class="flex items-center justify-between text-xs">
                  <span>Скрыто</span>
                  <EyeOff class="size-4 text-muted-foreground" />
                </CardDescription>
              </CardHeader>
              <CardContent>
                <div class="text-3xl font-bold tracking-tight text-foreground">
                  {{ stats.hiddenMaterials }}
                </div>
              </CardContent>
            </Card>
          </div>

          <!-- Хранилище S3 в стиле блока аккаунта из Профиля -->
          <Card>
            <CardHeader>
              <CardTitle class="text-lg">Хранилище медиафайлов (S3)</CardTitle>
              <CardDescription>Сводка загруженных аудиозаписей и обложек</CardDescription>
            </CardHeader>
            <CardContent class="space-y-2">
              <div class="flex justify-between items-center py-1">
                <span class="text-sm text-muted-foreground flex items-center gap-2">
                  <FileAudio class="size-4" />
                  Аудиофайлов
                </span>
                <span class="text-sm font-semibold text-foreground">{{ stats.audioFiles }}</span>
              </div>

              <Separator />

              <div class="flex justify-between items-center py-1">
                <span class="text-sm text-muted-foreground flex items-center gap-2">
                  <ImageIcon class="size-4" />
                  Обложек
                </span>
                <span class="text-sm font-semibold text-foreground">{{ stats.coverFiles }}</span>
              </div>

              <Separator />

              <div class="flex justify-between items-center py-1">
                <span class="text-sm text-muted-foreground flex items-center gap-2">
                  <HardDrive class="size-4" />
                  Занято места
                </span>
                <span class="text-sm font-semibold text-foreground">
                  {{ formatBytes(stats.uploadedBytes) }}
                </span>
              </div>
            </CardContent>
          </Card>
        </template>
      </TabsContent>

      <!-- ==================== ВКЛАДКА 2: ПОЛЬЗОВАТЕЛИ ==================== -->
      <TabsContent value="users" class="mt-4 space-y-4">
        <Alert v-if="usersError" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertTitle>Ошибка</AlertTitle>
          <AlertDescription>{{ usersError }}</AlertDescription>
        </Alert>

        <Card>
          <CardHeader class="pb-4">
            <div class="flex flex-col md:flex-row md:items-center justify-between gap-3">
              <div class="flex flex-wrap items-center gap-1.5">
                <Button
                    v-for="tab in [
                    { id: 'all', label: 'Все' },
                    { id: 'clients', label: 'Слушатели' },
                    { id: 'authors', label: 'Авторы' },
                    { id: 'moderators', label: 'Модераторы' },
                  ]"
                    :key="tab.id"
                    :variant="userFilter === tab.id && !userSearch.trim() ? 'default' : 'outline'"
                    size="sm"
                    class="text-xs cursor-pointer"
                    @click="userFilter = tab.id as UserFilter"
                >
                  {{ tab.label }}
                </Button>
              </div>

              <div class="relative w-full md:w-72">
                <Search class="absolute left-3 top-1/2 -translate-y-1/2 size-4 text-muted-foreground" />
                <Input
                    v-model="userSearch"
                    type="search"
                    name="admin-users-filter"
                    autocomplete="off"
                    :readonly="searchReadonly"
                    placeholder="Поиск по логину или email..."
                    class="pl-9 h-9"
                    @focus="searchReadonly = false"
                    @blur="searchReadonly = true"
                />
              </div>
            </div>
          </CardHeader>

          <CardContent class="p-0">
            <div v-if="usersLoading" class="flex items-center justify-center py-14 text-muted-foreground gap-2">
              <Loader2 class="size-5 animate-spin" />
              <span class="text-sm">Загрузка пользователей...</span>
            </div>

            <div v-else-if="!users.length" class="text-center py-14 text-sm text-muted-foreground">
              Пользователи не найдены
            </div>

            <div v-else class="overflow-x-auto border-t">
              <table class="w-full text-sm text-left">
                <thead class="border-b bg-muted/40 text-xs text-muted-foreground uppercase">
                <tr>
                  <th class="px-4 py-3 font-medium">Пользователь</th>
                  <th class="px-4 py-3 font-medium">Роли</th>
                  <th class="px-4 py-3 font-medium">Статус</th>
                  <th class="px-4 py-3 font-medium text-right">Действия</th>
                </tr>
                </thead>
                <tbody class="divide-y">
                <tr v-for="user in users" :key="user.id" class="hover:bg-accent/30 transition-colors">
                  <td class="px-4 py-3.5">
                    <div class="font-medium text-foreground">{{ user.username }}</div>
                    <div class="text-xs text-muted-foreground">
                      {{ [user.firstName, user.lastName].filter(Boolean).join(' ') }}
                      <span v-if="user.email">· {{ user.email }}</span>
                    </div>
                  </td>

                  <td class="px-4 py-3.5">
                    <div class="flex flex-wrap gap-1">
                      <Badge
                          v-for="role in user.roles"
                          :key="role"
                          :variant="role === 'ADMIN' || role === 'MODERATOR' ? 'default' : 'secondary'"
                      >
                        {{ roleLabel(role) }}
                      </Badge>
                    </div>
                  </td>

                  <td class="px-4 py-3.5">
                    <Badge :variant="user.blocked ? 'destructive' : 'outline'">
                      {{ user.blocked ? 'Заблокирован' : 'Активен' }}
                    </Badge>
                  </td>

                  <td class="px-4 py-3.5">
                    <div class="flex items-center justify-end gap-1.5">
                      <Button
                          variant="ghost"
                          size="sm"
                          class="h-8 text-xs gap-1 cursor-pointer"
                          title="Статистика контента автора"
                          @click="openUserStats(user)"
                      >
                        <BarChart3 class="size-3.5" />
                        <span class="hidden sm:inline">Контент</span>
                      </Button>

                      <Button
                          variant="ghost"
                          size="sm"
                          class="h-8 text-xs gap-1 cursor-pointer"
                          title="Сбросить пароль"
                          @click="openPasswordModal(user)"
                      >
                        <KeyRound class="size-3.5" />
                        <span class="hidden sm:inline">Пароль</span>
                      </Button>

                      <Button
                          :variant="user.blocked ? 'outline' : 'destructive'"
                          size="sm"
                          class="h-8 text-xs gap-1 cursor-pointer"
                          :disabled="actionLoadingId === user.id"
                          @click="toggleBlockUser(user)"
                      >
                        <Loader2 v-if="actionLoadingId === user.id" class="size-3.5 animate-spin" />
                        <Unlock v-else-if="user.blocked" class="size-3.5" />
                        <Lock v-else class="size-3.5" />
                        <span>{{ user.blocked ? 'Разблокировать' : 'Блок' }}</span>
                      </Button>
                    </div>
                  </td>
                </tr>
                </tbody>
              </table>
            </div>

            <div class="border-t px-4 py-3 flex items-center justify-between text-xs text-muted-foreground">
              <span>Показаны {{ users.length ? offset + 1 : 0 }}–{{ offset + users.length }}</span>
              <div class="flex items-center gap-2">
                <Button
                    variant="outline"
                    size="sm"
                    class="h-8 gap-1 cursor-pointer"
                    :disabled="offset === 0 || usersLoading"
                    @click="prevPage"
                >
                  <ChevronLeft class="size-3.5" />
                  <span>Назад</span>
                </Button>
                <Button
                    variant="outline"
                    size="sm"
                    class="h-8 gap-1 cursor-pointer"
                    :disabled="users.length < limit || usersLoading"
                    @click="nextPage"
                >
                  <span>Вперёд</span>
                  <ChevronRight class="size-3.5" />
                </Button>
              </div>
            </div>
          </CardContent>
        </Card>
      </TabsContent>

      <!-- ==================== ВКЛАДКА 3: МОНИТОРИНГ ==================== -->
      <TabsContent value="monitoring" class="mt-4 space-y-4">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div class="flex items-center gap-1.5">
            <Button
                v-for="m in [15, 60, 360, 1440]"
                :key="m"
                :variant="metricMinutes === m ? 'default' : 'outline'"
                size="sm"
                class="h-8 text-xs cursor-pointer"
                @click="metricMinutes = m"
            >
              {{ m < 60 ? `${m} мин` : `${m / 60} ч` }}
            </Button>
          </div>
        </div>

        <Alert v-if="monitoringError" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertTitle>Prometheus недоступен</AlertTitle>
          <AlertDescription class="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
            <span>{{ monitoringError }}. Запустите контейнер мониторинга (`--profile monitoring`).</span>
            <Button size="sm" variant="outline" class="shrink-0" @click="loadMonitoring">
              Повторить
            </Button>
          </AlertDescription>
        </Alert>

        <template v-else>
          <!-- HTTP-статистика -->
          <Card v-if="httpMetrics">
            <CardHeader class="pb-3">
              <div class="flex items-center justify-between gap-2">
                <CardTitle class="text-base">
                  HTTP-запросы за последние {{ httpMetrics.minutes }} мин
                </CardTitle>
                <span class="text-sm font-mono text-muted-foreground">
                  Всего:
                  <strong class="text-foreground">
                    {{ httpMetrics.estimatedRequests !== null ? Math.round(httpMetrics.estimatedRequests) : 0 }}
                  </strong>
                </span>
              </div>
            </CardHeader>
            <CardContent>
              <div v-if="Object.keys(httpMetrics.requestsByStatus).length" class="flex flex-wrap gap-2">
                <div
                    v-for="(count, code) in httpMetrics.requestsByStatus"
                    :key="code"
                    class="flex items-center gap-2 rounded-lg border px-3 py-1.5 text-xs"
                >
                  <Badge :variant="statusBadgeVariant(code)">{{ code }}</Badge>
                  <span class="font-mono font-semibold text-foreground">{{ Math.round(count) }}</span>
                </div>
              </div>
              <p v-else class="text-xs text-muted-foreground">
                За выбранный период HTTP-запросов не зафиксировано
              </p>
            </CardContent>
          </Card>

          <!-- Выбор метрики и график -->
          <div class="grid grid-cols-1 lg:grid-cols-12 gap-4">
            <Card class="lg:col-span-4">
              <CardHeader class="pb-3">
                <CardTitle class="text-base">Метрики</CardTitle>
                <CardDescription class="text-xs">Выберите показатель для графика</CardDescription>
              </CardHeader>
              <CardContent class="space-y-3">
                <div class="flex flex-wrap gap-1.5">
                  <Button
                      v-for="preset in PRESET_METRICS"
                      :key="preset.name"
                      :variant="selectedMetric === preset.name ? 'default' : 'outline'"
                      size="sm"
                      class="h-7 text-xs cursor-pointer"
                      @click="selectedMetric = preset.name"
                  >
                    {{ preset.label }}
                  </Button>
                </div>

                <Input
                    v-model="metricFilter"
                    placeholder="Фильтр метрик..."
                    class="h-8 text-xs"
                />

                <div class="max-h-64 overflow-y-auto divide-y border rounded-lg">
                  <button
                      v-for="name in filteredMetricNames"
                      :key="name"
                      type="button"
                      class="w-full text-left px-3 py-2 text-xs font-mono truncate transition-colors cursor-pointer"
                      :class="
                      selectedMetric === name
                        ? 'bg-primary text-primary-foreground font-medium'
                        : 'hover:bg-accent text-foreground'
                    "
                      @click="selectedMetric = name"
                  >
                    {{ name }}
                  </button>
                </div>
              </CardContent>
            </Card>

            <Card class="lg:col-span-8 flex flex-col justify-between">
              <CardHeader class="pb-3">
                <div class="flex flex-wrap items-center justify-between gap-2">
                  <CardTitle class="font-mono text-sm break-all">{{ selectedMetric }}</CardTitle>
                  <Badge v-if="metricSeries?.truncated" variant="secondary">
                    Показаны первые 100 серий
                  </Badge>
                </div>
              </CardHeader>

              <CardContent class="space-y-4">
                <div v-if="seriesLoading" class="flex items-center justify-center py-20 text-muted-foreground gap-2">
                  <Loader2 class="size-5 animate-spin" />
                  <span class="text-sm">Загрузка графика...</span>
                </div>

                <div v-else-if="!chartData" class="flex items-center justify-center py-20 text-sm text-muted-foreground">
                  Нет точек данных за выбранный интервал
                </div>

                <template v-else>
                  <div class="w-full overflow-x-auto">
                    <svg
                        :viewBox="`0 0 ${chartData.width} ${chartData.height}`"
                        class="w-full h-56 overflow-visible"
                    >
                      <line
                          x1="0"
                          :y1="chartData.height - 16"
                          :x2="chartData.width"
                          :y2="chartData.height - 16"
                          stroke="currentColor"
                          class="text-border"
                          stroke-dasharray="4 4"
                      />
                      <line
                          x1="0"
                          y1="16"
                          :x2="chartData.width"
                          y2="16"
                          stroke="currentColor"
                          class="text-border"
                          stroke-dasharray="4 4"
                      />
                      <polyline
                          v-for="(line, i) in chartData.lines"
                          :key="i"
                          fill="none"
                          :stroke="line.color"
                          stroke-width="2"
                          stroke-linecap="round"
                          stroke-linejoin="round"
                          :points="line.polyline"
                      />
                    </svg>
                  </div>

                  <div class="flex items-center justify-between text-[11px] font-mono text-muted-foreground">
                    <span>Мин: {{ formatMetricVal(chartData.minVal) }}</span>
                    <span>Макс: {{ formatMetricVal(chartData.maxVal) }}</span>
                  </div>

                  <Separator />

                  <div class="space-y-1.5 max-h-36 overflow-y-auto">
                    <div
                        v-for="(line, i) in chartData.lines"
                        :key="i"
                        class="flex items-center justify-between gap-2 text-xs"
                    >
                      <div class="flex items-center gap-2 min-w-0">
                        <span
                            class="size-2.5 rounded-full shrink-0"
                            :style="{ backgroundColor: line.color }"
                        />
                        <span class="font-mono text-muted-foreground truncate">{{ line.label }}</span>
                      </div>
                      <span class="font-mono font-semibold text-foreground shrink-0">
                        {{ formatMetricVal(line.lastValue) }}
                      </span>
                    </div>
                  </div>
                </template>
              </CardContent>
            </Card>
          </div>
        </template>
      </TabsContent>
    </Tabs>

    <!-- ==================== МОДАЛКА: СБРОС ПАРОЛЯ ==================== -->
    <div
        v-if="passwordModalUser"
        class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
        @click.self="passwordModalUser = null"
    >
      <Card class="w-full max-w-md shadow-xl">
        <CardHeader class="pb-3">
          <div class="flex items-center justify-between">
            <CardTitle class="text-lg">Сброс пароля</CardTitle>
            <Button variant="ghost" size="icon" class="size-8" @click="passwordModalUser = null">
              <X class="size-4" />
            </Button>
          </div>
          <CardDescription>
            Для пользователя <strong class="text-foreground">{{ passwordModalUser.username }}</strong> будет
            установлен временный пароль, а все активные сессии завершатся.
          </CardDescription>
        </CardHeader>

        <CardContent class="space-y-4">
          <Input
              v-model="newPassword"
              type="password"
              name="admin-reset-password"
              autocomplete="new-password"
              :readonly="passwordReadonly"
              placeholder="Новый временный пароль"
              @focus="passwordReadonly = false"
              @blur="passwordReadonly = true"
              @keydown.enter="submitPasswordReset"
          />

          <p v-if="passwordError" class="text-xs text-destructive">
            {{ passwordError }}
          </p>

          <div class="flex justify-end gap-2">
            <Button variant="outline" size="sm" @click="passwordModalUser = null">Отмена</Button>
            <Button size="sm" :disabled="passwordSaving" @click="submitPasswordReset">
              <Loader2 v-if="passwordSaving" class="size-4 animate-spin mr-1.5" />
              Сохранить
            </Button>
          </div>
        </CardContent>
      </Card>
    </div>

    <!-- ==================== МОДАЛКА: СТАТИСТИКА ПОЛЬЗОВАТЕЛЯ ==================== -->
    <div
        v-if="userStatsModalUser"
        class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
        @click.self="userStatsModalUser = null"
    >
      <Card class="w-full max-w-md shadow-xl">
        <CardHeader class="pb-3">
          <div class="flex items-center justify-between">
            <CardTitle class="text-lg">{{ userStatsModalUser.username }}</CardTitle>
            <Button variant="ghost" size="icon" class="size-8" @click="userStatsModalUser = null">
              <X class="size-4" />
            </Button>
          </div>
          <CardDescription>Статистика загруженных материалов автора</CardDescription>
        </CardHeader>

        <CardContent>
          <div v-if="userStatsLoading" class="flex items-center justify-center py-8 text-muted-foreground gap-2">
            <Loader2 class="size-4 animate-spin" />
            <span class="text-sm">Загрузка...</span>
          </div>

          <p v-else-if="userStatsError" class="text-sm text-destructive py-4">
            {{ userStatsError }}
          </p>

          <div v-else-if="userStatsData" class="space-y-2">
            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">Всего материалов</span>
              <span class="text-sm font-semibold text-foreground">{{ userStatsData.materialsTotal }}</span>
            </div>
            <Separator />
            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">Опубликовано</span>
              <span class="text-sm font-semibold text-foreground">{{ userStatsData.publishedMaterials }}</span>
            </div>
            <Separator />
            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">На модерации</span>
              <span class="text-sm font-semibold text-foreground">{{ userStatsData.pendingMaterials }}</span>
            </div>
            <Separator />
            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">Занято в S3</span>
              <span class="text-sm font-semibold text-foreground">
                {{ formatBytes(userStatsData.uploadedBytes) }}
              </span>
            </div>
          </div>
        </CardContent>
      </Card>
    </div>
  </div>
</template>