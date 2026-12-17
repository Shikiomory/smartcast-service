<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { Client} from "@stomp/stompjs";
import { authService } from '../composables/authService'
import { RouterLink, useRouter, useRoute } from 'vue-router'
import { audioService } from '../composables/audioService'
import { playlistService } from '../composables/playlistService'
import { historyService } from '../composables/historyService'
import { type MaterialDetails, type Playlist, type ListeningHistoryItem, formatStatus } from '../types/material'
import { request } from '../composables/api'

import {
  Mic,
  Plus,
  History,
  AlertCircle,
  RotateCw,
  Clock,
  FileAudio,
  Play,
  Pause,
  Loader2,
  ListMusic,
  Pencil,
  Trash2,
  Check,
  X,
  ArrowUp,
  ArrowDown,
} from '@lucide/vue'

import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card'
import { Avatar, AvatarImage, AvatarFallback } from '@/components/ui/avatar'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { Badge } from '@/components/ui/badge'
import { Separator } from '@/components/ui/separator'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Progress } from '@/components/ui/progress'
import { Skeleton } from '@/components/ui/skeleton'
import { ScrollArea } from '@/components/ui/scroll-area'

const {
  playPauseAudio,
  playPlaylist,
  currentAudioId,
  isPlaying,
  loading: audioLoading,
  queue,
  formatTime,
} = audioService()

const {
  history,
  loading: historyLoading,
  error: historyError,
  loadHistory,
} = historyService()

const {
  playlists,
  loading: playlistsLoading,
  loadPlaylists,
  createPlaylist,
  renamePlaylist,
  updateVisibility,
  deletePlaylist,
  removeItem,
  reorderItems,
} = playlistService()

const router = useRouter()
const route = useRoute()
const { user } = authService()

let stompClient: Client | null = null

const initials = computed(() => {
  if (!user.value.username) return '?'
  return user.value.username.slice(0, 2).toUpperCase()
})

const activeTab = ref((route.query.tab as string) || 'general')

watch(activeTab, (newTab) => {
  router.replace({ query: { ...route.query, tab: newTab } })
  if (newTab === 'history') {
    void loadHistory(history.value.length > 0)
  }
})

watch(
    () => route.query.tab,
    (newTab) => {
      if (typeof newTab === 'string') {
        activeTab.value = newTab
      }
    }
)

// Материалы автора
const materials = ref<MaterialDetails[]>([])
const isLoading = ref(false)
const errorMessage = ref<string | null>(null)
const refreshingId = ref<number | null>(null)

async function loadMaterials() {
  isLoading.value = true
  errorMessage.value = null

  try {
    materials.value = await request<MaterialDetails[]>('/rest-api/author/materials')
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : 'Не удалось загрузить материалы'
  } finally {
    isLoading.value = false
  }
}

async function refreshLinks(id: number) {
  refreshingId.value = id
  try {
    const updated = await request<MaterialDetails>(`/rest-api/author/materials/${id}`)
    const index = materials.value.findIndex((m) => m.id === id)
    if (index !== -1) {
      materials.value[index] = updated
    }
  } catch (error) {
    console.error('Ошибка обновления ссылки:', error)
  } finally {
    refreshingId.value = null
  }
}

function formatExpiration(value: string) {
  return new Date(value).toLocaleTimeString('ru-RU', {
    hour: '2-digit',
    minute: '2-digit',
  })
}

function handleCardClick(item: MaterialDetails) {
  if (!item.audioUrl) return
  playPauseAudio(item.id)
}

// Управление плейлистами
const newPlaylistName = ref('')
const creatingPlaylist = ref(false)
const playlistError = ref<string | null>(null)
const editingPlaylistId = ref<number | null>(null)
const editingPlaylistName = ref('')

const changingVisibilityId = ref<number | null>(null)

async function handleVisibility(playlist: Playlist) {
  if (changingVisibilityId.value !== null) return
  changingVisibilityId.value = playlist.id
  playlistError.value = null
  try {
    await updateVisibility(playlist.id, !playlist.publiclyVisible)
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось изменить видимость плейлиста'
  } finally {
    changingVisibilityId.value = null
  }
}

async function handleCreatePlaylist() {
  const trimmed = newPlaylistName.value.trim()
  if (!trimmed) return

  creatingPlaylist.value = true
  playlistError.value = null
  try {
    await createPlaylist(trimmed)
    newPlaylistName.value = ''
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось создать плейлист'
  } finally {
    creatingPlaylist.value = false
  }
}

function startRename(playlist: Playlist) {
  editingPlaylistId.value = playlist.id
  editingPlaylistName.value = playlist.name
}

function cancelRename() {
  editingPlaylistId.value = null
  editingPlaylistName.value = ''
}

async function saveRename(id: number) {
  const trimmed = editingPlaylistName.value.trim()
  if (!trimmed) return

  playlistError.value = null
  try {
    await renamePlaylist(id, trimmed)
    cancelRename()
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось переименовать плейлист'
  }
}

async function handleDeletePlaylist(id: number) {
  playlistError.value = null
  try {
    await deletePlaylist(id)
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось удалить плейлист'
  }
}

async function handleRemoveTrack(playlistId: number, materialId: number) {
  playlistError.value = null
  try {
    await removeItem(playlistId, materialId)
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось удалить трек из плейлиста'
  }
}

async function moveTrack(playlist: Playlist, index: number, direction: -1 | 1) {
  const targetIndex = index + direction
  if (targetIndex < 0 || targetIndex >= playlist.items.length) return

  const ids = playlist.items.map((item) => item.id)
  const [moved] = ids.splice(index, 1)
  if (moved === undefined) return
  ids.splice(targetIndex, 0, moved)

  playlistError.value = null
  try {
    await reorderItems(playlist.id, ids)
    if (queue.value.length && currentAudioId.value && ids.includes(currentAudioId.value)) {
      queue.value = ids
    }
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось изменить порядок треков'
  }
}

function handlePlayPlaylist(playlist: Playlist, startId?: number) {
  const ids = playlist.items.map((item) => item.id)
  if (!ids.length) return

  if (startId && currentAudioId.value === startId) {
    playPauseAudio(startId)
    return
  }
  playPlaylist(ids, startId)
}

function handlePlayHistory(startId: number) {
  if (currentAudioId.value === startId) {
    playPauseAudio(startId)
    return
  }
  const ids = history.value.map((item) => item.material.id)
  playPlaylist(ids, startId)
}

function connectMaterialSocket() {
  const apiOrigin = import.meta.env.VITE_API_URL || window.location.origin
  const brokerURL = `${apiOrigin.replace('http', 'ws')}/ws`

  stompClient = new Client({
    brokerURL,
    reconnectDelay: 5000,
    onConnect: () => {
      stompClient?.subscribe('/user/queue/materials', (frame) => {
        const event: { id: number; status: string } = JSON.parse(frame.body)

        const target = materials.value.find((m) => m.id === event.id)
        if (target) {
          target.status = event.status as MaterialDetails['status']
        }
      })
    },
  })

  stompClient.activate()
}

//история
function getPercent(item: ListeningHistoryItem) {
  if (!item.material.durationMs) return 0
  return Math.min(100, Math.round((item.positionMs / item.material.durationMs) * 100))
}

function formatDate(value: string) {
  return new Date(value).toLocaleString('ru-RU', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  })
}


onMounted(() => {
  loadMaterials()
  loadPlaylists()
  if (activeTab.value === 'history') loadHistory()
  connectMaterialSocket()
})

onUnmounted(() => {
  stompClient?.deactivate()
})
</script>

<template>
  <div class="w-full max-w-3xl mx-auto py-8 px-4 space-y-6">
    <Card>
      <CardHeader class="flex flex-row items-center gap-4 space-y-0">
        <Avatar class="size-16 border-2">
          <AvatarImage src="" :alt="user.username" />
          <AvatarFallback class="text-lg font-bold">{{ initials }}</AvatarFallback>
        </Avatar>
        <div class="space-y-1">
          <CardTitle class="text-xl">{{ user.username }}</CardTitle>

          <div class="flex flex-wrap gap-1.5 pt-1">
            <Badge v-for="role in user.roles" :key="role" variant="secondary">
              {{ role }}
            </Badge>
          </div>
        </div>
      </CardHeader>
    </Card>

    <Tabs v-model="activeTab" class="w-full">
      <TabsList class="grid w-full grid-cols-4">
        <TabsTrigger value="general" class="cursor-pointer">
          Общие данные
        </TabsTrigger>
        <TabsTrigger value="podcasts" class="cursor-pointer">
          Мои подкасты
        </TabsTrigger>
        <TabsTrigger value="playlists" class="cursor-pointer">
          Плейлисты
        </TabsTrigger>
        <TabsTrigger value="history" class="cursor-pointer">
          История
        </TabsTrigger>
      </TabsList>

      <TabsContent value="general" class="mt-4">
        <Card>
          <CardHeader>
            <CardTitle class="text-lg">Информация об аккаунте</CardTitle>
          </CardHeader>
          <CardContent>
            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">Имя пользователя</span>
              <span class="text-sm font-medium">{{ user.username }}</span>
            </div>

            <Separator />

            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">Личные данные</span>
              <span class="text-sm font-medium">{{ user.lastName }} {{ user.firstName }}</span>
            </div>

            <Separator />

            <div class="flex justify-between items-center py-1">
              <span class="text-sm text-muted-foreground">Email</span>
              <span class="text-sm font-medium">{{ user.email }}</span>
            </div>
          </CardContent>
        </Card>
      </TabsContent>

      <TabsContent value="podcasts" class="mt-4 space-y-4">
        <Alert v-if="errorMessage" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertTitle>Не удалось загрузить записи</AlertTitle>
          <AlertDescription class="flex justify-between items-center">
            <span>{{ errorMessage }}</span>
            <Button size="sm" variant="outline" @click="loadMaterials">Повторить</Button>
          </AlertDescription>
        </Alert>

        <div class="flex items-center justify-between">
          <span class="text-lg font-semibold tracking-tight">
            Загруженные записи ({{ materials.length }})
          </span>
          <div class="flex gap-2">
            <Button
                variant="outline"
                size="sm"
                :disabled="isLoading"
                @click="loadMaterials"
                class="cursor-pointer"
            >
              <RotateCw class="size-3.5 mr-1.5" :class="{ 'animate-spin': isLoading }" />
              Обновить
            </Button>
            <Button size="sm" as-child>
              <RouterLink to="/upload">
                <Plus class="size-3.5 mr-1.5" />
                Загрузить
              </RouterLink>
            </Button>
          </div>
        </div>

        <Card v-if="!isLoading && materials.length === 0">
          <CardContent class="flex flex-col items-center justify-center text-center p-8 sm:p-12 space-y-4">
            <Mic class="size-12 text-muted-foreground stroke-1" />
            <div class="space-y-1">
              <CardTitle class="text-lg">Нет загруженных материалов</CardTitle>
              <CardDescription>
                Вы пока не опубликовали ни одного выпуска подкаста или аудиокниги.
              </CardDescription>
            </div>

            <Button as-child class="mt-2">
              <RouterLink to="/upload">
                <Plus class="mr-2 size-4" />
                Загрузить материал
              </RouterLink>
            </Button>
          </CardContent>
        </Card>

        <div v-else class="space-y-3">
          <Card
              v-for="item in materials"
              :key="item.id"
              class="overflow-hidden transition-all duration-200 group"
              :class="item.audioUrl ? 'cursor-pointer hover:border-primary/50 hover:bg-accent/30' : 'opacity-70'"
              @click="handleCardClick(item)"
          >
            <CardContent class="p-4 sm:p-5 flex gap-4 items-start">
              <div class="relative size-16 sm:size-20 rounded-md overflow-hidden bg-muted flex items-center justify-center shrink-0 border">
                <img
                    v-if="item.coverUrl"
                    :src="item.coverUrl"
                    :alt="item.title"
                    class="size-full object-cover transition-transform duration-300 group-hover:scale-105"
                />
                <FileAudio v-else class="size-7 text-muted-foreground" />

                <div
                    v-if="item.audioUrl"
                    class="absolute inset-0 bg-black/40 flex items-center justify-center transition-opacity duration-200"
                    :class="currentAudioId === item.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
                >
                  <Loader2 v-if="audioLoading && currentAudioId === item.id" class="size-6 text-white animate-spin" />
                  <Pause v-else-if="isPlaying && currentAudioId === item.id" class="size-6 text-white fill-white" />
                  <Play v-else class="size-6 text-white fill-white ml-0.5" />
                </div>
              </div>

              <div class="flex-1 min-w-0 space-y-1.5">
                <div class="flex items-start justify-between gap-3">
                  <h3 class="font-semibold text-base leading-snug line-clamp-2 group-hover:text-primary transition-colors">
                    {{ item.title }}
                  </h3>
                  <div class="flex items-center gap-1.5 shrink-0 pt-0.5">
                    <Badge variant="outline">{{ item.categoryName }}</Badge>
                    <Badge :variant="formatStatus(item.status).variant">
                      {{ formatStatus(item.status).label }}
                    </Badge>
                  </div>
                </div>

                <p v-if="item.description" class="text-sm text-muted-foreground line-clamp-2">
                  {{ item.description }}
                </p>

                <div v-if="item.linksExpireAt" class="flex items-center justify-between text-xs text-muted-foreground pt-1">
                  <span class="flex items-center gap-1">
                    <Clock class="size-3" />
                    Ссылка активна до {{ formatExpiration(item.linksExpireAt) }}
                  </span>

                  <Button
                      variant="ghost"
                      size="sm"
                      class="h-6 px-2 text-xs relative z-10"
                      :disabled="refreshingId === item.id"
                      @click.stop="refreshLinks(item.id)"
                  >
                    <RotateCw
                        class="size-3 mr-1"
                        :class="{ 'animate-spin': refreshingId === item.id }"
                    />
                    {{ refreshingId === item.id ? '...' : 'Обновить' }}
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>
        </div>
      </TabsContent>

      <TabsContent value="playlists" class="mt-4 space-y-4">
        <Alert v-if="playlistError" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertTitle>Ошибка</AlertTitle>
          <AlertDescription>{{ playlistError }}</AlertDescription>
        </Alert>

        <div class="flex gap-2">
          <Input
              v-model="newPlaylistName"
              placeholder="Название нового плейлиста..."
              maxlength="120"
              class="flex-1"
              @keyup.enter="handleCreatePlaylist"
          />
          <Button
              :disabled="!newPlaylistName.trim() || creatingPlaylist"
              class="gap-1.5 cursor-pointer shrink-0"
              @click="handleCreatePlaylist"
          >
            <Loader2 v-if="creatingPlaylist" class="size-4 animate-spin" />
            <Plus v-else class="size-4" />
            <span>Создать</span>
          </Button>
        </div>

        <div v-if="playlistsLoading && playlists.length === 0" class="space-y-3">
          <div v-for="i in 2" :key="i" class="h-28 rounded-xl bg-muted/60 animate-pulse border" />
        </div>

        <Card v-else-if="playlists.length === 0" class="border-dashed">
          <CardContent class="flex flex-col items-center justify-center text-center p-8 sm:p-12 space-y-3">
            <ListMusic class="size-12 text-muted-foreground stroke-1" />
            <div class="space-y-1">
              <CardTitle class="text-lg">У вас пока нет плейлистов</CardTitle>
              <CardDescription>
                Создайте подборку выше и добавляйте понравившиеся записи прямо из каталога.
              </CardDescription>
            </div>
          </CardContent>
        </Card>

        <div v-else class="space-y-4">
          <Card v-for="playlist in playlists" :key="playlist.id">
            <CardHeader class="pb-3">
              <div class="flex items-center justify-between gap-3">
                <div v-if="editingPlaylistId === playlist.id" class="flex items-center gap-2 flex-1">
                  <Input
                      v-model="editingPlaylistName"
                      maxlength="120"
                      class="h-8"
                      @keyup.enter="saveRename(playlist.id)"
                      @keyup.esc="cancelRename"
                  />
                  <Button
                      size="icon"
                      variant="ghost"
                      class="size-8 shrink-0 cursor-pointer text-primary"
                      :disabled="!editingPlaylistName.trim()"
                      @click="saveRename(playlist.id)"
                  >
                    <Check class="size-4" />
                  </Button>
                  <Button
                      size="icon"
                      variant="ghost"
                      class="size-8 shrink-0 cursor-pointer"
                      @click="cancelRename"
                  >
                    <X class="size-4" />
                  </Button>
                </div>

                <div v-else class="min-w-0">
                  <CardTitle class="text-base truncate">{{ playlist.name }}</CardTitle>
                  <CardDescription class="text-xs mt-0.5">
                    Треков: {{ playlist.items.length }}
                  </CardDescription>
                </div>

                <div v-if="editingPlaylistId !== playlist.id" class="flex items-center gap-1.5 shrink-0">
                  <Button
                      size="sm"
                      variant="secondary"
                      class="gap-1.5 cursor-pointer"
                      :disabled="playlist.items.length === 0"
                      @click="handlePlayPlaylist(playlist)"
                  >
                    <Play class="size-3.5 fill-current" />
                    <span class="hidden sm:inline">Слушать</span>
                  </Button>

                  <Button
                      size="icon"
                      variant="ghost"
                      class="size-8 cursor-pointer"
                      title="Переименовать"
                      @click="startRename(playlist)"
                  >
                    <Pencil class="size-4" />
                  </Button>

                  <Button
                      size="icon"
                      variant="ghost"
                      class="size-8 text-destructive hover:text-destructive hover:bg-destructive/10 cursor-pointer"
                      title="Удалить плейлист"
                      @click="handleDeletePlaylist(playlist.id)"
                  >
                    <Trash2 class="size-4" />
                  </Button>
                </div>
              </div>
              <div class="flex flex-wrap items-center justify-between gap-2 pt-2">
                <Badge :variant="playlist.publiclyVisible ? 'secondary' : 'outline'">
                  {{ playlist.publiclyVisible ? 'Публичный' : 'Личный' }}
                </Badge>
                <Button
                    variant="outline"
                    size="sm"
                    class="cursor-pointer"
                    :disabled="changingVisibilityId !== null"
                    @click="handleVisibility(playlist)"
                >
                  <Loader2 v-if="changingVisibilityId === playlist.id" class="size-3.5 animate-spin" />
                  {{ playlist.publiclyVisible ? 'Скрыть с главной' : 'Опубликовать на главной' }}
                </Button>
              </div>
            </CardHeader>

            <CardContent>
              <p v-if="playlist.items.length === 0" class="text-xs text-muted-foreground py-2">
                В этом плейлисте пока нет записей.
              </p>

              <div v-else class="divide-y rounded-lg border">
                <div
                    v-for="(track, index) in playlist.items"
                    :key="track.id"
                    class="flex items-center justify-between gap-3 p-2.5 hover:bg-accent/40 transition-colors"
                >
                  <div
                      class="flex items-center gap-3 min-w-0 flex-1 cursor-pointer group"
                      @click="handlePlayPlaylist(playlist, track.id)"
                  >
                    <div class="relative size-10 rounded overflow-hidden bg-muted flex items-center justify-center shrink-0 border">
                      <img
                          v-if="track.coverUrl"
                          :src="track.coverUrl"
                          :alt="track.title"
                          class="size-full object-cover"
                      />
                      <FileAudio v-else class="size-4 text-muted-foreground" />

                      <div
                          class="absolute inset-0 bg-black/40 flex items-center justify-center transition-opacity"
                          :class="currentAudioId === track.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
                      >
                        <Loader2
                            v-if="audioLoading && currentAudioId === track.id"
                            class="size-4 text-white animate-spin"
                        />
                        <Pause
                            v-else-if="isPlaying && currentAudioId === track.id"
                            class="size-4 text-white fill-white"
                        />
                        <Play v-else class="size-4 text-white fill-white ml-0.5" />
                      </div>
                    </div>

                    <div class="min-w-0">
                      <p
                          class="text-sm font-medium truncate transition-colors"
                          :class="currentAudioId === track.id ? 'text-primary' : 'group-hover:text-primary'"
                      >
                        {{ track.title }}
                      </p>
                      <p class="text-xs text-muted-foreground truncate">
                        {{ track.authorName }}
                      </p>
                    </div>
                  </div>

                  <div class="flex items-center gap-0.5 shrink-0">
                    <Button
                        size="icon"
                        variant="ghost"
                        class="size-7 cursor-pointer"
                        title="Переместить выше"
                        :disabled="index === 0"
                        @click="moveTrack(playlist, index, -1)"
                    >
                      <ArrowUp class="size-3.5" />
                    </Button>
                    <Button
                        size="icon"
                        variant="ghost"
                        class="size-7 cursor-pointer"
                        title="Переместить ниже"
                        :disabled="index === playlist.items.length - 1"
                        @click="moveTrack(playlist, index, 1)"
                    >
                      <ArrowDown class="size-3.5" />
                    </Button>
                    <Button
                        size="icon"
                        variant="ghost"
                        class="size-7 text-muted-foreground hover:text-destructive cursor-pointer"
                        title="Убрать из плейлиста"
                        @click="handleRemoveTrack(playlist.id, track.id)"
                    >
                      <X class="size-3.5" />
                    </Button>
                  </div>
                </div>
              </div>
            </CardContent>
          </Card>
        </div>
      </TabsContent>

      <TabsContent value="history" class="mt-4 space-y-4">
        <Alert v-if="historyError" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertTitle>Ошибка</AlertTitle>
          <AlertDescription>{{ historyError }}</AlertDescription>
        </Alert>

        <Card v-if="historyLoading && history.length === 0">
          <CardContent class="pt-6 space-y-3">
            <div v-for="i in 3" :key="i" class="flex items-center gap-3 p-3 rounded-lg border">
              <Skeleton class="size-12 rounded-md shrink-0" />
              <div class="flex-1 space-y-2">
                <Skeleton class="h-4 w-2/3" />
                <Skeleton class="h-3 w-1/3" />
                <Skeleton class="h-1.5 w-full" />
              </div>
            </div>
          </CardContent>
        </Card>

        <Card v-else-if="history.length === 0">
          <CardContent class="flex flex-col items-center justify-center text-center p-8 sm:p-12 space-y-4">
            <History class="size-12 text-muted-foreground stroke-1" />
            <div class="space-y-1">
              <CardTitle class="text-lg">История прослушиваний пуста</CardTitle>
              <CardDescription>
                Здесь будут отображаться материалы, которые вы воспроизводили.
              </CardDescription>
            </div>
          </CardContent>
        </Card>

        <Card v-else>
          <CardContent class="pt-6">
            <ScrollArea class="max-h-[560px] pr-3">
              <div class="divide-y rounded-lg border">
                <div
                    v-for="item in history"
                    :key="item.material.id"
                    class="flex items-center gap-3.5 p-3 hover:bg-accent/40 transition-colors cursor-pointer group"
                    @click="handlePlayHistory(item.material.id)"
                >
                  <div class="relative size-12 rounded-md overflow-hidden bg-muted flex items-center justify-center shrink-0 border">
                    <img
                        v-if="item.material.coverUrl"
                        :src="item.material.coverUrl"
                        :alt="item.material.title"
                        class="size-full object-cover"
                    />
                    <FileAudio v-else class="size-5 text-muted-foreground" />

                    <div
                        class="absolute inset-0 bg-black/40 flex items-center justify-center transition-opacity"
                        :class="currentAudioId === item.material.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
                    >
                      <Loader2
                          v-if="audioLoading && currentAudioId === item.material.id"
                          class="size-4 text-white animate-spin"
                      />
                      <Pause
                          v-else-if="isPlaying && currentAudioId === item.material.id"
                          class="size-4 text-white fill-white"
                      />
                      <Play v-else class="size-4 text-white fill-white ml-0.5" />
                    </div>
                  </div>

                  <div class="flex-1 min-w-0 space-y-1.5">
                    <div class="flex items-center justify-between gap-2">
                      <p
                          class="text-sm font-medium truncate transition-colors"
                          :class="currentAudioId === item.material.id ? 'text-primary' : 'group-hover:text-primary'"
                      >
                        {{ item.material.title }}
                      </p>

                      <div class="flex items-center gap-2 shrink-0">
                        <Badge v-if="getPercent(item) >= 98" variant="secondary" class="gap-1 text-[11px] px-1.5 py-0">
                          <Check class="size-3" />
                          Прослушано
                        </Badge>
                        <span class="text-xs text-muted-foreground">
                          {{ formatDate(item.lastListenedAt) }}
                        </span>
                      </div>
                    </div>

                    <div class="flex items-center justify-between gap-2 text-xs text-muted-foreground">
                      <span class="truncate">{{ item.material.authorName }}</span>
                      <span class="font-mono shrink-0">
                        {{ formatTime(item.positionMs / 1000) }}
                        <template v-if="item.material.durationMs">
                          / {{ formatTime(item.material.durationMs / 1000) }}
                        </template>
                      </span>
                    </div>

                    <Progress v-if="item.material.durationMs" :model-value="getPercent(item)" class="h-1" />
                  </div>
                </div>
              </div>
            </ScrollArea>
          </CardContent>
        </Card>
      </TabsContent>
    </Tabs>
  </div>
</template>