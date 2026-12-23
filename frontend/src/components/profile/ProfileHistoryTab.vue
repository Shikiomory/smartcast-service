<script setup lang="ts">
import { onMounted } from 'vue'
import {
  AlertCircle,
  Check,
  FileAudio,
  History,
  Loader2,
  Pause,
  Play,
  RotateCw,
} from '@lucide/vue'

import { audioService } from '../../composables/audioService'
import { historyService } from '../../composables/historyService'
import type { ListeningHistoryItem } from '../../types/material'

import EqualizerBars from '../EqualizerBars.vue'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardTitle } from '@/components/ui/card'
import { ScrollArea } from '@/components/ui/scroll-area'
import { Skeleton } from '@/components/ui/skeleton'
import { Progress } from '@/components/ui/progress'

const {
  playPauseAudio,
  playPlaylist,
  currentAudioId,
  isPlaying,
  loading: audioLoading,
  formatTime,
} = audioService()

const {
  history,
  loading: historyLoading,
  error: historyError,
  loadHistory,
} = historyService()

function handlePlayHistory(startId: number) {
  if (currentAudioId.value === startId) {
    playPauseAudio(startId)
    return
  }
  const ids = history.value.map((item) => item.material.id)
  playPlaylist(ids, startId)
}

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
  void loadHistory(history.value.length > 0)
})
</script>

<template>
  <div class="space-y-4">
    <Alert v-if="historyError" variant="destructive">
      <AlertCircle class="size-4" />
      <AlertTitle>Ошибка</AlertTitle>
      <AlertDescription class="flex justify-between items-center gap-3">
        <span>{{ historyError }}</span>
        <Button size="sm" variant="outline" class="shrink-0 cursor-pointer" @click="loadHistory()">
          Повторить
        </Button>
      </AlertDescription>
    </Alert>

    <div class="flex items-center justify-between gap-3">
      <span class="text-lg font-semibold tracking-tight">
        История прослушиваний ({{ history.length }})
      </span>
      <Button
          variant="outline"
          size="sm"
          class="cursor-pointer"
          :disabled="historyLoading"
          @click="loadHistory()"
      >
        <RotateCw class="size-3.5 mr-1.5" :class="{ 'animate-spin': historyLoading }" />
        Обновить
      </Button>
    </div>

    <Card v-if="historyLoading && history.length === 0" class="py-0 gap-0 overflow-hidden">
      <div class="divide-y divide-border">
        <div v-for="i in 3" :key="i" class="flex items-center gap-3.5 px-4 py-3 sm:px-5">
          <Skeleton class="size-12 rounded-lg shrink-0" />
          <div class="flex-1 space-y-2">
            <Skeleton class="h-4 w-2/5" />
            <Skeleton class="h-3 w-1/4" />
            <Skeleton class="h-1 w-full" />
          </div>
        </div>
      </div>
    </Card>

    <Card v-else-if="history.length === 0" class="py-0 gap-0 border-dashed">
      <CardContent class="flex flex-col items-center justify-center text-center p-8 sm:p-12 space-y-3">
        <History class="size-12 text-muted-foreground stroke-1" />
        <div class="space-y-1">
          <CardTitle class="text-lg">История прослушиваний пуста</CardTitle>
          <CardDescription>
            Здесь будут отображаться материалы, которые вы воспроизводили.
          </CardDescription>
        </div>
      </CardContent>
    </Card>

    <Card v-else class="py-0 gap-0 overflow-hidden">
      <ScrollArea class="max-h-[560px]">
        <div class="divide-y divide-border">
          <div
              v-for="item in history"
              :key="item.material.id"
              class="flex items-center gap-3.5 px-4 py-3 sm:px-5 transition-colors cursor-pointer group"
              :class="currentAudioId === item.material.id ? 'bg-primary/5' : 'hover:bg-accent/40'"
              @click="handlePlayHistory(item.material.id)"
          >
            <div class="relative size-12 rounded-lg overflow-hidden bg-muted flex items-center justify-center shrink-0">
              <template v-if="item.material.coverUrl">
                <img
                    :src="item.material.coverUrl"
                    alt=""
                    aria-hidden="true"
                    class="absolute inset-0 size-full object-cover scale-150 blur-lg saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
                />
                <img
                    :src="item.material.coverUrl"
                    :alt="item.material.title"
                    class="relative size-full object-cover transition-transform duration-300 group-hover:scale-105"
                />
              </template>
              <FileAudio v-else class="size-5 text-muted-foreground" />

              <div
                  class="absolute inset-0 flex items-center justify-center transition-opacity duration-200"
                  :class="currentAudioId === item.material.id
                  ? 'opacity-100 bg-primary/85 text-primary-foreground'
                  : 'opacity-0 group-hover:opacity-100 bg-black/45 text-white'"
              >
                <Loader2
                    v-if="audioLoading && currentAudioId === item.material.id"
                    class="size-4 animate-spin"
                />
                <span
                    v-else-if="isPlaying && currentAudioId === item.material.id"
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

            <div class="flex-1 min-w-0 space-y-1.5">
              <div class="flex items-center justify-between gap-2">
                <p
                    class="text-sm font-medium truncate transition-colors"
                    :class="currentAudioId === item.material.id ? 'text-primary' : 'group-hover:text-primary'"
                >
                  {{ item.material.title }}
                </p>

                <div class="flex items-center gap-2 shrink-0">
                  <Badge
                      v-if="getPercent(item) >= 98"
                      variant="outline"
                      class="gap-1 text-[11px] px-2 py-0 rounded-full bg-emerald-500/15 text-emerald-700 dark:text-emerald-400 border-emerald-500/25"
                  >
                    <Check class="size-3" />
                    <span class="hidden sm:inline">Прослушано</span>
                  </Badge>
                  <span class="text-xs text-muted-foreground tabular-nums">
                    {{ formatDate(item.lastListenedAt) }}
                  </span>
                </div>
              </div>

              <div class="flex items-center justify-between gap-2 text-xs text-muted-foreground">
                <span class="truncate">{{ item.material.authorName }}</span>
                <span class="font-mono tabular-nums shrink-0">
                  {{ formatTime(item.positionMs / 1000) }}
                  <template v-if="item.material.durationMs">
                    / {{ formatTime(item.material.durationMs / 1000) }}
                  </template>
                </span>
              </div>

              <div
                  v-if="item.material.durationMs"
                  class="h-1 w-full rounded-full bg-muted overflow-hidden"
              >
                <Progress
                    v-if="item.material.durationMs"
                    :model-value="getPercent(item)"
                    class="h-1"
                    :class="getPercent(item) >= 98 ? 'bg-emerald-500/15 [&>div]:bg-emerald-500/80' : ''"
                />
              </div>
            </div>
          </div>
        </div>
      </ScrollArea>
    </Card>
  </div>
</template>