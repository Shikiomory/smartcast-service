<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { ChevronDown, FileAudio, ListMusic, Loader2, Pause, Play } from '@lucide/vue'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle, CardDescription } from '@/components/ui/card'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { audioService } from '../composables/audioService'
import { request } from '../composables/api'
import { playlistRevision } from '../composables/playlistService'
import type { PublicPlaylist } from '../types/material'

const playlists = ref<PublicPlaylist[]>([])
const loading = ref(false)
const errorMessage = ref<string | null>(null)
const expandedId = ref<number | null>(null)
let requestNumber = 0

const { playPlaylist, playPauseAudio, currentAudioId, isPlaying, loading: audioLoading, queue, formatTime } = audioService()

async function loadPublicPlaylists() {
  const sequence = ++requestNumber
  loading.value = true
  errorMessage.value = null
  try {
    const result = await request<PublicPlaylist[]>('/rest-api/public/playlists')
    if (sequence !== requestNumber) return
    playlists.value = result
    if (!result.some(playlist => playlist.id === expandedId.value)) expandedId.value = null
  } catch (error) {
    if (sequence !== requestNumber) return
    playlists.value = []
    errorMessage.value = error instanceof Error ? error.message : 'Не удалось загрузить плейлисты'
  } finally {
    if (sequence === requestNumber) loading.value = false
  }
}

function toggleExpanded(id: number) {
  expandedId.value = expandedId.value === id ? null : id
}

function cover(playlist: PublicPlaylist) {
  return playlist.items.find(item => item.coverUrl)?.coverUrl
}

function matchesQueue(playlist: PublicPlaylist) {
  const ids = playlist.items.map(item => item.id)
  return currentAudioId.value !== null && ids.includes(currentAudioId.value)
      && queue.value.length === ids.length && queue.value.every((id, index) => id === ids[index])
}

function play(playlist: PublicPlaylist, startId?: number) {
  const ids = playlist.items.map(item => item.id)
  if (!ids.length || audioLoading.value) return
  if (matchesQueue(playlist) && (startId === undefined || currentAudioId.value === startId)) {
    playPauseAudio()
    return
  }
  playPlaylist(ids, startId)
}

function isPlaylistPlaying(playlist: PublicPlaylist) {
  return isPlaying.value && matchesQueue(playlist)
}

onMounted(loadPublicPlaylists)
watch(playlistRevision, loadPublicPlaylists)
</script>

<template>
  <section class="space-y-4" aria-labelledby="public-playlists-heading">
    <div class="flex items-center justify-between gap-3">
      <h2 id="public-playlists-heading" class="text-xl font-semibold tracking-tight">Плейлисты</h2>
      <Button variant="outline" size="sm" :disabled="loading" @click="loadPublicPlaylists">
        Обновить
      </Button>
    </div>

    <Alert v-if="errorMessage" variant="destructive">
      <AlertTitle>Не удалось загрузить плейлисты</AlertTitle>
      <AlertDescription>{{ errorMessage }}</AlertDescription>
    </Alert>

    <div v-else-if="loading && !playlists.length" class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
      <div v-for="i in 3" :key="i" class="h-24 animate-pulse rounded-xl border bg-muted" />
    </div>

    <div v-else-if="!playlists.length" class="rounded-xl border border-dashed p-6 text-center text-sm text-muted-foreground">
      Публичных плейлистов пока нет.
    </div>

    <div v-else class="grid items-start gap-4 sm:grid-cols-2 lg:grid-cols-3">
      <Card v-for="playlist in playlists" :key="playlist.id" class="gap-3 overflow-hidden py-4">
        <CardHeader class="flex flex-row items-center gap-3 px-4 text-left">
          <div class="size-16 shrink-0 overflow-hidden rounded-md bg-muted flex items-center justify-center">
            <img v-if="cover(playlist)" :src="cover(playlist) ?? undefined" alt="" class="size-full object-cover" />
            <ListMusic v-else class="size-7 text-muted-foreground" />
          </div>
          <div class="min-w-0 flex-1 space-y-1">
            <CardTitle class="line-clamp-2 text-base">{{ playlist.name }}</CardTitle>
            <CardDescription class="truncate">{{ playlist.ownerName }}</CardDescription>
            <p class="text-xs text-muted-foreground">Записей: {{ playlist.items.length }}</p>
          </div>
          <Button
              size="icon"
              variant="outline"
              class="shrink-0 rounded-full"
              :disabled="!playlist.items.length || audioLoading"
              :aria-label="isPlaylistPlaying(playlist) ? 'Пауза' : 'Слушать плейлист'"
              @click="play(playlist)"
          >
            <Pause v-if="isPlaylistPlaying(playlist)" class="size-4" />
            <Play v-else class="size-4" />
          </Button>
        </CardHeader>
        <CardContent class="px-4 text-left">
          <Button
              variant="ghost"
              size="sm"
              class="w-full justify-between"
              :aria-expanded="expandedId === playlist.id"
              :aria-controls="'public-playlist-items-' + playlist.id"
              @click="toggleExpanded(playlist.id)"
          >
            {{ expandedId === playlist.id ? 'Скрыть записи' : 'Показать записи' }}
            <ChevronDown class="size-4 transition-transform" :class="{ 'rotate-180': expandedId === playlist.id }" />
          </Button>

          <div v-if="expandedId === playlist.id" :id="'public-playlist-items-' + playlist.id" class="mt-2 divide-y">
            <p v-if="!playlist.items.length" class="py-2 text-sm text-muted-foreground">В плейлисте пока нет записей.</p>
            <button
                v-for="track in playlist.items"
                :key="track.id"
                type="button"
                class="flex w-full items-center gap-2 rounded-md p-2 text-left hover:bg-muted focus-visible:outline-2 focus-visible:outline-primary"
                :disabled="audioLoading"
                @click="play(playlist, track.id)"
            >
              <div class="size-9 rounded-sm bg-muted overflow-hidden flex items-center justify-center shrink-0">
                <img v-if="track.coverUrl" :src="track.coverUrl" alt="" class="size-full object-cover" />
                <FileAudio v-else class="size-4 text-muted-foreground" />
              </div>
              <div class="min-w-0 flex-1">
                <p class="truncate text-sm font-medium">{{ track.title }}</p>
                <p class="truncate text-xs text-muted-foreground">{{ track.authorName }}</p>
              </div>
              <span v-if="track.durationMs" class="shrink-0 text-xs tabular-nums text-muted-foreground">
                {{ formatTime(track.durationMs / 1000) }}
              </span>
              <Loader2 v-if="audioLoading && currentAudioId === track.id" class="size-4 shrink-0 animate-spin" />
              <Pause v-else-if="currentAudioId === track.id && isPlaylistPlaying(playlist)" class="size-4 shrink-0" />
              <Play v-else class="size-4 shrink-0" />
            </button>
          </div>
        </CardContent>
      </Card>
    </div>
  </section>
</template>
