<script setup lang="ts">
import { computed } from 'vue'
import { FileAudio, Loader2, Pause, Play } from '@lucide/vue'

import { audioService } from '../../composables/audioService.ts'
import type { ListeningHistoryItem } from '../../types/material.ts'
import EqualizerBars from '../EqualizerBars.vue'

const props = defineProps<{
  entry: ListeningHistoryItem
}>()

const { playPauseAudio, formatTime, currentAudioId, loading: audioLoading, isPlaying } = audioService()

const isCurrent = computed(() => currentAudioId.value === props.entry.material.id)
const isActivePlaying = computed(() => isCurrent.value && isPlaying.value)
const isActiveLoading = computed(() => isCurrent.value && audioLoading.value)

const progressPercent = computed(() => {
  const duration = props.entry.material.durationMs
  if (!duration || duration <= 0) return 0
  return Math.min(100, Math.max(0, Math.round((props.entry.positionMs / duration) * 100)))
})

const remainingLabel = computed(() => {
  const duration = props.entry.material.durationMs
  if (!duration || duration <= props.entry.positionMs) return null
  return `осталось ${formatTime((duration - props.entry.positionMs) / 1000)}`
})
</script>

<template>
  <button
      type="button"
      class="group text-left flex flex-col gap-3 p-3 rounded-2xl border bg-card transition-all duration-200 cursor-pointer shadow-xs dark:shadow-none"
      :class="isCurrent
      ? 'border-primary ring-1 ring-inset ring-primary/30 bg-primary/5 dark:bg-primary/10'
      : 'border-zinc-200/80 dark:border-white/10 hover:border-primary/50 hover:shadow-md dark:hover:bg-zinc-900'"
      @click="playPauseAudio(entry.material.id)"
  >
    <div class="flex items-center gap-3 min-w-0">
      <div class="relative size-14 rounded-xl bg-muted overflow-hidden flex items-center justify-center shrink-0">
        <template v-if="entry.material.coverUrl">
          <img
              :src="entry.material.coverUrl"
              alt=""
              aria-hidden="true"
              class="absolute inset-0 size-full object-cover scale-150 blur-lg saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none transform-gpu"
          />
          <img
              :src="entry.material.coverUrl"
              :alt="entry.material.title"
              class="relative size-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
        </template>
        <FileAudio v-else class="size-6 text-muted-foreground/70" />

        <div
            class="absolute inset-0 flex items-center justify-center transition-opacity duration-200"
            :class="isCurrent
            ? 'opacity-100 bg-primary/85 text-primary-foreground'
            : 'opacity-0 group-hover:opacity-100 bg-black/45 text-white'"
        >
          <Loader2 v-if="isActiveLoading" class="size-5 animate-spin" />
          <span v-else-if="isActivePlaying" class="relative flex items-center justify-center size-6">
            <span class="flex items-center justify-center transition-opacity duration-150 sm:group-hover:opacity-0">
              <EqualizerBars :active="true" size="md" />
            </span>
            <Pause
                class="size-5 fill-current absolute inset-0 m-auto opacity-0 transition-opacity duration-150 sm:group-hover:opacity-100"
            />
          </span>
          <Play v-else class="size-5 fill-current ml-0.5" />
        </div>
      </div>

      <div class="flex-1 min-w-0">
        <h3
            class="text-sm font-semibold truncate transition-colors"
            :class="isCurrent ? 'text-primary' : 'text-foreground group-hover:text-primary'"
        >
          {{ entry.material.title }}
        </h3>
        <p class="mt-0.5 text-xs text-muted-foreground truncate">
          {{ entry.material.authorName }}
        </p>
      </div>
    </div>

    <div class="space-y-1.5">
      <div class="h-1.5 w-full rounded-full bg-zinc-200 dark:bg-white/15 overflow-hidden">
        <div
            class="h-full rounded-full bg-primary transition-all duration-300"
            :style="{ width: `${progressPercent}%` }"
        />
      </div>

      <div class="flex items-center justify-between gap-2 text-[11px] text-muted-foreground tabular-nums">
        <span class="font-mono">
          {{ formatTime(entry.positionMs / 1000) }}
        </span>
        <span v-if="remainingLabel" class="truncate">
          {{ remainingLabel }}
        </span>
      </div>
    </div>
  </button>
</template>