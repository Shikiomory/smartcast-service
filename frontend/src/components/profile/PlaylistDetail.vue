<script setup lang="ts">
import { ref } from 'vue'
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
  Trash2,
  X,
} from '@lucide/vue'

import { audioService } from '../../composables/audioService'
import { playlistService } from '../../composables/playlistService'
import type { Playlist } from '../../types/material'

import EqualizerBars from '../EqualizerBars.vue'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/card'
import { Input } from '@/components/ui/input'

const props = defineProps<{
  playlist: Playlist
}>()

const emit = defineEmits<{
  back: []
  deleted: []
}>()

const {
  playPauseAudio,
  playPlaylist,
  currentAudioId,
  isPlaying,
  loading: audioLoading,
  queue,
  formatTime,
} = audioService()

const { renamePlaylist, deletePlaylist, removeItem, reorderItems } = playlistService()

const playlistError = ref<string | null>(null)
const isEditing = ref(false)
const editingName = ref('')

function isPlaylistActive() {
  return (
      currentAudioId.value !== null &&
      props.playlist.items.some((item) => item.id === currentAudioId.value)
  )
}

function startRename() {
  isEditing.value = true
  editingName.value = props.playlist.name
}

function cancelRename() {
  isEditing.value = false
  editingName.value = ''
}

async function saveRename() {
  const trimmed = editingName.value.trim()
  if (!trimmed) return

  playlistError.value = null
  try {
    await renamePlaylist(props.playlist.id, trimmed)
    cancelRename()
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось переименовать плейлист'
  }
}

async function handleDeletePlaylist() {
  playlistError.value = null
  try {
    await deletePlaylist(props.playlist.id)
    emit('deleted')
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось удалить плейлист'
  }
}

async function handleRemoveTrack(materialId: number) {
  playlistError.value = null
  try {
    await removeItem(props.playlist.id, materialId)
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось удалить трек из плейлиста'
  }
}

async function moveTrack(index: number, direction: -1 | 1) {
  const targetIndex = index + direction
  if (targetIndex < 0 || targetIndex >= props.playlist.items.length) return

  const ids = props.playlist.items.map((item) => item.id)
  const [moved] = ids.splice(index, 1)
  if (moved === undefined) return
  ids.splice(targetIndex, 0, moved)

  playlistError.value = null
  try {
    await reorderItems(props.playlist.id, ids)
    if (queue.value.length && currentAudioId.value && ids.includes(currentAudioId.value)) {
      queue.value = ids
    }
  } catch (error) {
    playlistError.value = error instanceof Error ? error.message : 'Не удалось изменить порядок треков'
  }
}

function handlePlay(startId?: number) {
  const ids = props.playlist.items.map((item) => item.id)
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
</script>

<template>
  <div class="space-y-4">
    <Alert v-if="playlistError" variant="destructive">
      <AlertCircle class="size-4" />
      <AlertTitle>Ошибка</AlertTitle>
      <AlertDescription>{{ playlistError }}</AlertDescription>
    </Alert>

    <Button
        variant="ghost"
        size="sm"
        class="-ml-2 gap-1.5 text-muted-foreground hover:text-foreground cursor-pointer"
        @click="emit('back')"
    >
      <ArrowLeft class="size-4" />
      <span>Все плейлисты</span>
    </Button>

    <Card class="py-0 gap-0 overflow-hidden">
      <div class="p-4 sm:p-6 border-b flex flex-col sm:flex-row sm:items-end gap-4 sm:gap-6">
        <div class="relative size-28 sm:size-36 rounded-xl bg-muted overflow-hidden flex items-center justify-center shrink-0 ring-1 ring-border">
          <template v-if="playlist.items[0]?.coverUrl">
            <img
                :src="playlist.items[0]?.coverUrl"
                alt=""
                aria-hidden="true"
                class="absolute inset-0 size-full object-cover scale-150 blur-xl saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
            />
            <img
                :src="playlist.items[0]?.coverUrl"
                :alt="playlist.name"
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

            <div v-if="isEditing" class="flex items-center gap-2 mt-1.5 max-w-md">
              <Input
                  v-model="editingName"
                  maxlength="120"
                  class="h-9"
                  @keyup.enter="saveRename"
                  @keyup.esc="cancelRename"
              />
              <Button
                  size="icon"
                  variant="ghost"
                  class="size-9 shrink-0 cursor-pointer text-primary"
                  :disabled="!editingName.trim()"
                  @click="saveRename"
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
                {{ playlist.name }}
              </h2>
              <p class="text-sm text-muted-foreground tabular-nums mt-0.5">
                Треков: {{ playlist.items.length }}
              </p>
            </template>
          </div>

          <div v-if="!isEditing" class="flex items-center gap-2">
            <Button
                class="rounded-full px-5 gap-2 cursor-pointer"
                :disabled="playlist.items.length === 0"
                @click="handlePlay()"
            >
              <Loader2 v-if="audioLoading && isPlaylistActive()" class="size-4 animate-spin" />
              <Pause v-else-if="isPlaying && isPlaylistActive()" class="size-4 fill-current" />
              <Play v-else class="size-4 fill-current" />
              <span>{{ isPlaying && isPlaylistActive() ? 'Пауза' : 'Слушать' }}</span>
            </Button>

            <Button
                size="icon"
                variant="ghost"
                class="size-9 rounded-full text-muted-foreground hover:text-foreground cursor-pointer"
                title="Переименовать"
                @click="startRename"
            >
              <Pencil class="size-4" />
            </Button>

            <Button
                size="icon"
                variant="ghost"
                class="size-9 rounded-full text-muted-foreground hover:text-destructive hover:bg-destructive/10 cursor-pointer"
                title="Удалить плейлист"
                @click="handleDeletePlaylist"
            >
              <Trash2 class="size-4" />
            </Button>
          </div>
        </div>
      </div>

      <div v-if="playlist.items.length === 0" class="px-4 py-10 sm:px-6 text-center space-y-1">
        <p class="text-sm font-medium">В этом плейлисте пока нет записей</p>
        <p class="text-xs text-muted-foreground">
          Добавляйте понравившиеся выпуски из каталога или плеера.
        </p>
      </div>

      <div v-else class="divide-y divide-border">
        <div
            v-for="(track, index) in playlist.items"
            :key="track.id"
            class="flex items-center justify-between gap-3 px-4 py-2.5 sm:px-5 transition-colors"
            :class="currentAudioId === track.id ? 'bg-primary/5' : 'hover:bg-accent/40'"
        >
          <div
              class="flex items-center gap-3 min-w-0 flex-1 cursor-pointer group"
              @click="handlePlay(track.id)"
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
                @click="moveTrack(index, -1)"
            >
              <ArrowUp class="size-3.5" />
            </Button>
            <Button
                size="icon"
                variant="ghost"
                class="size-7 text-muted-foreground hover:text-foreground cursor-pointer"
                title="Переместить ниже"
                :disabled="index === playlist.items.length - 1"
                @click="moveTrack(index, 1)"
            >
              <ArrowDown class="size-3.5" />
            </Button>
            <Button
                size="icon"
                variant="ghost"
                class="size-7 text-muted-foreground hover:text-destructive hover:bg-destructive/10 cursor-pointer"
                title="Убрать из плейлиста"
                @click="handleRemoveTrack(track.id)"
            >
              <X class="size-3.5" />
            </Button>
          </div>
        </div>
      </div>
    </Card>
  </div>
</template>