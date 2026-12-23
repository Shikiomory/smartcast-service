<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  AlertCircle,
  ArrowDown,
  ArrowLeft,
  ArrowUp,
  Check,
  FileAudio,
  ListMusic,
  Loader2,
  Pause,
  Pencil,
  Play,
  Plus,
  Trash2,
  X,
} from '@lucide/vue'

import { audioService } from '../../composables/audioService'
import { playlistService } from '../../composables/playlistService'
import type { Playlist } from '../../types/material'

import EqualizerBars from '../EqualizerBars.vue'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'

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
  playlists,
  loading: playlistsLoading,
  loadPlaylists,
  createPlaylist,
  renamePlaylist,
  deletePlaylist,
  removeItem,
  reorderItems,
} = playlistService()

const selectedPlaylistId = ref<number | null>(null)
const selectedPlaylist = computed(
    () => playlists.value.find((p) => p.id === selectedPlaylistId.value) ?? null,
)

const newPlaylistName = ref('')
const creatingPlaylist = ref(false)
const playlistError = ref<string | null>(null)
const editingPlaylistId = ref<number | null>(null)
const editingPlaylistName = ref('')

function isPlaylistActive(playlist: Playlist) {
  return (
      currentAudioId.value !== null &&
      playlist.items.some((item) => item.id === currentAudioId.value)
  )
}

function openPlaylist(id: number) {
  cancelRename()
  selectedPlaylistId.value = id
}

function closePlaylist() {
  cancelRename()
  selectedPlaylistId.value = null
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
    if (selectedPlaylistId.value === id) {
      closePlaylist()
    }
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
  if (!startId && currentAudioId.value !== null && ids.includes(currentAudioId.value)) {
    playPauseAudio(currentAudioId.value)
    return
  }
  playPlaylist(ids, startId)
}

onMounted(() => {
  loadPlaylists()
})
</script>

<template>
  <div class="space-y-4">
    <Alert v-if="playlistError" variant="destructive">
      <AlertCircle class="size-4" />
      <AlertTitle>Ошибка</AlertTitle>
      <AlertDescription>{{ playlistError }}</AlertDescription>
    </Alert>

    <!-- Открытый плейлист -->
    <template v-if="selectedPlaylist">
      <Button
          variant="ghost"
          size="sm"
          class="-ml-2 gap-1.5 text-muted-foreground hover:text-foreground cursor-pointer"
          @click="closePlaylist"
      >
        <ArrowLeft class="size-4" />
        <span>Все плейлисты</span>
      </Button>

      <Card class="py-0 gap-0 overflow-hidden">
        <div class="p-4 sm:p-6 border-b flex flex-col sm:flex-row sm:items-end gap-4 sm:gap-6">
          <div class="relative size-28 sm:size-36 rounded-xl bg-muted overflow-hidden flex items-center justify-center shrink-0 ring-1 ring-border">
            <template v-if="selectedPlaylist.items[0]?.coverUrl">
              <img
                  :src="selectedPlaylist.items[0].coverUrl"
                  alt=""
                  aria-hidden="true"
                  class="absolute inset-0 size-full object-cover scale-150 blur-xl saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
              />
              <img
                  :src="selectedPlaylist.items[0].coverUrl"
                  :alt="selectedPlaylist.name"
                  class="relative size-full object-cover"
              />
            </template>
            <ListMusic v-else class="size-10 text-muted-foreground/70 stroke-1" />
          </div>

          <div class="flex-1 min-w-0 space-y-3">
            <div>
              <p class="text-xs font-medium text-muted-foreground uppercase tracking-wider">
                Плейлист
              </p>

              <div v-if="editingPlaylistId === selectedPlaylist.id" class="flex items-center gap-2 mt-1.5 max-w-md">
                <Input
                    v-model="editingPlaylistName"
                    maxlength="120"
                    class="h-9"
                    @keyup.enter="saveRename(selectedPlaylist.id)"
                    @keyup.esc="cancelRename"
                />
                <Button
                    size="icon"
                    variant="ghost"
                    class="size-9 shrink-0 cursor-pointer text-primary"
                    :disabled="!editingPlaylistName.trim()"
                    @click="saveRename(selectedPlaylist.id)"
                >
                  <Check class="size-4" />
                </Button>
                <Button
                    size="icon"
                    variant="ghost"
                    class="size-9 shrink-0 cursor-pointer"
                    @click="cancelRename"
                >
                  <X class="size-4" />
                </Button>
              </div>

              <template v-else>
                <h2 class="text-2xl sm:text-3xl font-bold tracking-tight truncate mt-0.5">
                  {{ selectedPlaylist.name }}
                </h2>
                <p class="text-sm text-muted-foreground tabular-nums mt-0.5">
                  Треков: {{ selectedPlaylist.items.length }}
                </p>
              </template>
            </div>

            <div v-if="editingPlaylistId !== selectedPlaylist.id" class="flex items-center gap-2">
              <Button
                  class="rounded-full px-5 gap-2 cursor-pointer"
                  :disabled="selectedPlaylist.items.length === 0"
                  @click="handlePlayPlaylist(selectedPlaylist)"
              >
                <Loader2 v-if="audioLoading && isPlaylistActive(selectedPlaylist)" class="size-4 animate-spin" />
                <Pause v-else-if="isPlaying && isPlaylistActive(selectedPlaylist)" class="size-4 fill-current" />
                <Play v-else class="size-4 fill-current" />
                <span>{{ isPlaying && isPlaylistActive(selectedPlaylist) ? 'Пауза' : 'Слушать' }}</span>
              </Button>

              <Button
                  size="icon"
                  variant="ghost"
                  class="size-9 rounded-full text-muted-foreground hover:text-foreground cursor-pointer"
                  title="Переименовать"
                  @click="startRename(selectedPlaylist)"
              >
                <Pencil class="size-4" />
              </Button>

              <Button
                  size="icon"
                  variant="ghost"
                  class="size-9 rounded-full text-muted-foreground hover:text-destructive hover:bg-destructive/10 cursor-pointer"
                  title="Удалить плейлист"
                  @click="handleDeletePlaylist(selectedPlaylist.id)"
              >
                <Trash2 class="size-4" />
              </Button>
            </div>
          </div>
        </div>

        <div v-if="selectedPlaylist.items.length === 0" class="px-4 py-10 sm:px-6 text-center space-y-1">
          <p class="text-sm font-medium">В этом плейлисте пока нет записей</p>
          <p class="text-xs text-muted-foreground">
            Добавляйте понравившиеся выпуски из каталога или плеера.
          </p>
        </div>

        <div v-else class="divide-y divide-border">
          <div
              v-for="(track, index) in selectedPlaylist.items"
              :key="track.id"
              class="flex items-center justify-between gap-3 px-4 py-2.5 sm:px-5 transition-colors"
              :class="currentAudioId === track.id ? 'bg-primary/5' : 'hover:bg-accent/40'"
          >
            <div
                class="flex items-center gap-3 min-w-0 flex-1 cursor-pointer group"
                @click="handlePlayPlaylist(selectedPlaylist, track.id)"
            >
              <div class="relative size-11 rounded-lg overflow-hidden bg-muted flex items-center justify-center shrink-0">
                <template v-if="track.coverUrl">
                  <img
                      :src="track.coverUrl"
                      alt=""
                      aria-hidden="true"
                      class="absolute inset-0 size-full object-cover scale-150 blur-lg saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
                  />
                  <img
                      :src="track.coverUrl"
                      :alt="track.title"
                      class="relative size-full object-cover"
                  />
                </template>
                <FileAudio v-else class="size-4 text-muted-foreground" />

                <div
                    class="absolute inset-0 flex items-center justify-center transition-opacity duration-200"
                    :class="currentAudioId === track.id
                    ? 'opacity-100 bg-primary/85 text-primary-foreground'
                    : 'opacity-0 group-hover:opacity-100 bg-black/45 text-white'"
                >
                  <Loader2
                      v-if="audioLoading && currentAudioId === track.id"
                      class="size-4 animate-spin"
                  />
                  <span
                      v-else-if="isPlaying && currentAudioId === track.id"
                      class="relative flex items-center justify-center size-5"
                  >
                    <span class="flex items-center justify-center transition-opacity duration-150 sm:group-hover:opacity-0">
                      <EqualizerBars :active="true" size="sm" />
                    </span>
                    <Pause
                        class="size-4 fill-current absolute inset-0 m-auto opacity-0 transition-opacity duration-150 sm:group-hover:opacity-100"
                    />
                  </span>
                  <Play v-else class="size-4 fill-current ml-0.5" />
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
              <span
                  v-if="track.durationMs"
                  class="hidden sm:inline-flex items-center text-xs text-muted-foreground font-mono tabular-nums mr-2"
              >
                {{ formatTime(track.durationMs / 1000) }}
              </span>

              <Button
                  size="icon"
                  variant="ghost"
                  class="size-7 text-muted-foreground hover:text-foreground cursor-pointer"
                  title="Переместить выше"
                  :disabled="index === 0"
                  @click="moveTrack(selectedPlaylist, index, -1)"
              >
                <ArrowUp class="size-3.5" />
              </Button>
              <Button
                  size="icon"
                  variant="ghost"
                  class="size-7 text-muted-foreground hover:text-foreground cursor-pointer"
                  title="Переместить ниже"
                  :disabled="index === selectedPlaylist.items.length - 1"
                  @click="moveTrack(selectedPlaylist, index, 1)"
              >
                <ArrowDown class="size-3.5" />
              </Button>
              <Button
                  size="icon"
                  variant="ghost"
                  class="size-7 text-muted-foreground hover:text-destructive hover:bg-destructive/10 cursor-pointer"
                  title="Убрать из плейлиста"
                  @click="handleRemoveTrack(selectedPlaylist.id, track.id)"
              >
                <X class="size-3.5" />
              </Button>
            </div>
          </div>
        </div>
      </Card>
    </template>

    <!-- Сетка плейлистов -->
    <template v-else>
      <div class="flex gap-2">
        <Input
            v-model="newPlaylistName"
            placeholder="Название нового плейлиста..."
            maxlength="120"
            class="flex-1 bg-card"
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

      <div v-if="playlistsLoading && playlists.length === 0" class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-4">
        <Card v-for="i in 4" :key="i" class="py-0 gap-0 overflow-hidden">
          <Skeleton class="aspect-square w-full rounded-none" />
          <div class="p-3 space-y-2">
            <Skeleton class="h-4 w-3/4" />
            <Skeleton class="h-3 w-1/3" />
          </div>
        </Card>
      </div>

      <Card v-else-if="playlists.length === 0" class="py-0 gap-0 border-dashed">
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

      <div v-else class="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-4">
        <Card
            v-for="playlist in playlists"
            :key="playlist.id"
            class="py-0 gap-0 overflow-hidden cursor-pointer group transition-all duration-200"
            :class="isPlaylistActive(playlist)
            ? 'border-primary ring-1 ring-inset ring-primary/30 bg-primary/5'
            : 'hover:border-primary/50 hover:bg-accent/30 hover:shadow-sm'"
            @click="openPlaylist(playlist.id)"
        >
          <div class="relative aspect-square bg-muted overflow-hidden flex items-center justify-center">
            <template v-if="playlist.items[0]?.coverUrl">
              <img
                  :src="playlist.items[0].coverUrl"
                  alt=""
                  aria-hidden="true"
                  class="absolute inset-0 size-full object-cover scale-150 blur-xl saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
              />
              <img
                  :src="playlist.items[0].coverUrl"
                  :alt="playlist.name"
                  class="relative size-full object-cover transition-transform duration-300 group-hover:scale-105"
              />
            </template>
            <ListMusic v-else class="size-12 text-muted-foreground/60 stroke-1" />

            <button
                v-if="playlist.items.length > 0"
                type="button"
                class="absolute right-2.5 bottom-2.5 z-10 size-10 rounded-full bg-primary text-primary-foreground shadow-lg flex items-center justify-center cursor-pointer transition-all duration-200 hover:scale-105"
                :class="isPlaylistActive(playlist)
                ? 'opacity-100 translate-y-0'
                : 'opacity-0 translate-y-1.5 group-hover:opacity-100 group-hover:translate-y-0'"
                :title="isPlaying && isPlaylistActive(playlist) ? 'Пауза' : 'Слушать'"
                @click.stop="handlePlayPlaylist(playlist)"
            >
              <Loader2 v-if="audioLoading && isPlaylistActive(playlist)" class="size-4 animate-spin" />
              <span
                  v-else-if="isPlaying && isPlaylistActive(playlist)"
                  class="relative flex items-center justify-center size-5"
              >
                <span class="flex items-center justify-center transition-opacity duration-150 sm:group-hover:opacity-0">
                  <EqualizerBars :active="true" size="sm" />
                </span>
                <Pause
                    class="size-4 fill-current absolute inset-0 m-auto opacity-0 transition-opacity duration-150 sm:group-hover:opacity-100"
                />
              </span>
              <Play v-else class="size-4 fill-current ml-0.5" />
            </button>
          </div>

          <div class="p-3 space-y-0.5">
            <h3
                class="font-semibold text-sm truncate transition-colors"
                :class="isPlaylistActive(playlist) ? 'text-primary' : 'group-hover:text-primary'"
            >
              {{ playlist.name }}
            </h3>
            <p class="text-xs text-muted-foreground tabular-nums">
              Треков: {{ playlist.items.length }}
            </p>
          </div>
        </Card>
      </div>
    </template>
  </div>
</template>