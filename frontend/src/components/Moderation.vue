<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {ShieldCheck, Check, X, RotateCw, AlertCircle, Inbox, FileAudio, Play, Pause, Loader2, Undo2,} from '@lucide/vue'

import { audioService } from '../composables/audioService'
import { request, ApiError } from '../composables/api'
import { formatStatus, type Material, type ModerationAction } from '../types/material'

import { Card, CardContent, CardTitle, CardDescription } from '@/components/ui/card'
import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import { Alert, AlertTitle, AlertDescription } from '@/components/ui/alert'
// import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'

const {playPauseAudio, currentAudioId, isPlaying, loading: audioLoading, formatTime,} = audioService()

const materials = ref<Material[]>([])
const loading = ref(false)
const actionLoadingId = ref<number | null>(null)
const errorMessage = ref<string | null>(null)
const conflictMessage = ref<string | null>(null)

async function loadQueue() {
  loading.value = true
  errorMessage.value = null
  conflictMessage.value = null

  try {
    materials.value = await request<Material[]>('/rest-api/moderator/materials')
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : 'Не удалось загрузить очередь.'
  } finally {
    loading.value = false
  }
}

async function handleAction(id: number, action: 'approve' | 'disapprove') {
  actionLoadingId.value = id
  errorMessage.value = null

  try {
    await request(`/rest-api/moderator/${action}/${id}`, { method: 'POST' })
    await loadQueue()
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : 'Ошибка при обработке.'
    if (error instanceof ApiError && error.status === 409) {
      await loadQueue()
    }
  } finally {
    actionLoadingId.value = null
  }
}

onMounted(() => {
  loadQueue()
})

</script>

<template>
  <div class="w-full max-w-4xl mx-auto p-6 md:p-8 space-y-6">
    <div class="flex items-center justify-between gap-4 border-b pb-4">
      <div>
        <div class="text-2xl font-bold tracking-tight flex items-center gap-2">
          <ShieldCheck class="size-6 text-primary" />
          <span>Модерация</span>
        </div>
        <p class="text-sm text-muted-foreground mt-0.5">
          В очереди: <span class="font-medium text-foreground">{{ materials.length }}</span>
        </p>
      </div>

      <Button
          variant="outline"
          size="sm"
          class="gap-2 cursor-pointer"
          :disabled="loading"
          @click="loadQueue"
      >
        <RotateCw class="size-3.5" :class="{ 'animate-spin': loading }" />
        <span>Обновить</span>
      </Button>
    </div>

    <Alert v-if="errorMessage" variant="destructive">
      <AlertCircle class="size-4" />
      <AlertTitle>Внимание</AlertTitle>
      <AlertDescription class="flex items-center justify-between gap-4">
        <span>{{ errorMessage }}</span>
        <Button variant="outline" size="sm" class="border-destructive/40 shrink-0" @click="loadQueue">
          Обновить список
        </Button>
      </AlertDescription>
    </Alert>

    <div v-else-if="loading" class="space-y-3">
      <div v-for="i in 3" :key="i" class="h-24 rounded-lg bg-muted/60 animate-pulse border" />
    </div>

    <Card v-else-if="materials.length === 0" class="border-dashed">
      <CardContent class="flex flex-col items-center justify-center p-8 sm:p-12 text-center space-y-3">
        <Inbox class="size-10 text-muted-foreground stroke-1" />
        <div class="space-y-1">
          <CardTitle class="text-base font-semibold">Очередь модерации пуста</CardTitle>
          <CardDescription>Все поступившие записи уже проверены.</CardDescription>
        </div>
      </CardContent>
    </Card>

    <div v-else class="space-y-3">
      <Card
          v-for="item in materials"
          :key="item.id"
          class="overflow-hidden border hover:border-primary/40 transition-colors"
      >
        <CardContent class="p-4 flex flex-col sm:flex-row gap-4 sm:items-center justify-between">
          <div class="flex items-center gap-4 min-w-0 flex-1">
            <div
                class="relative size-16 rounded-lg overflow-hidden bg-muted flex items-center justify-center shrink-0 border cursor-pointer group"
                @click="playPauseAudio(item.id)"
            >
              <img
                  v-if="item.coverUrl"
                  :src="item.coverUrl"
                  :alt="item.title"
                  class="size-full object-cover transition-transform duration-300 group-hover:scale-105"
              />
              <FileAudio v-else class="size-7 text-muted-foreground" />

              <div
                  class="absolute inset-0 bg-black/40 flex items-center justify-center transition-opacity duration-200"
                  :class="currentAudioId === item.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
              >
                <Loader2
                    v-if="audioLoading && currentAudioId === item.id"
                    class="size-6 text-white animate-spin"
                />
                <Pause
                    v-else-if="isPlaying && currentAudioId === item.id"
                    class="size-6 text-white fill-white"
                />
                <Play
                    v-else
                    class="size-6 text-white fill-white ml-0.5"
                />
              </div>
            </div>

            <div class="min-w-0 space-y-1">
              <div class="flex flex-wrap items-center gap-2">
                <CardTitle class="text-base leading-snug truncate">
                  {{ item.title }}
                </CardTitle>
                <Badge :variant="formatStatus(item.status).variant" class="text-[11px]">
                  {{ formatStatus(item.status).label }}
                </Badge>
                <Badge variant="outline" class="text-[11px]">
                  {{ item.categoryName }}
                </Badge>
              </div>

              <CardDescription class="text-xs flex items-center gap-2">
                <span>{{ item.authorName }}</span>
                <span class="font-mono">
                  {{ formatTime(item.durationMs ? item.durationMs / 1000 : null)}}
                </span>
              </CardDescription>

              <p v-if="item.description" class="text-xs text-muted-foreground line-clamp-1 pt-0.5">
                {{ item.description }}
              </p>
            </div>
          </div>

          <div class="flex items-center gap-2 shrink-0 justify-end pt-2 sm:pt-0 border-t sm:border-t-0">
            <Button
                variant="outline"
                size="sm"
                class="gap-1.5 text-destructive hover:bg-destructive/10 hover:text-destructive cursor-pointer"
                :disabled="actionLoadingId === item.id"
                @click="handleAction(item.id, 'disapprove')"
            >
              <Loader2 v-if="actionLoadingId === item.id" class="size-4 animate-spin" />
              <X v-else class="size-4" />
              <span>Отклонить</span>
            </Button>

            <Button
                size="sm"
                class="gap-1.5 cursor-pointer"
                :disabled="actionLoadingId === item.id"
                @click="handleAction(item.id, 'approve')"
            >
              <Loader2 v-if="actionLoadingId === item.id" class="size-4 animate-spin" />
              <Check v-else class="size-4" />
              <span>Одобрить</span>
            </Button>
          </div>
        </CardContent>
      </Card>
    </div>
  </div>
</template>