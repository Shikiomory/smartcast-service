<script setup lang="ts">
import { computed, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  FileAudio,
  Play,
  Pause,
  Loader2,
  ListPlus,
  Check,
  Clock,
  Mic,
  BookOpen,
} from '@lucide/vue'

import { audioService } from '../../composables/audioService.ts'
import { authService } from '../../composables/authService.ts'
import { playlistService } from '../../composables/playlistService.ts'
import type { Material } from '../../types/material.ts'
import MaterialTags from './MaterialTags.vue'

import { Button } from '@/components/ui/button'
import { Badge } from '@/components/ui/badge'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'

import EqualizerBars from '../EqualizerBars.vue'

const props = withDefaults(
    defineProps<{
      item: Material
      showType?: boolean
    }>(),
    {
      showType: true,
    },
)

const { playPauseAudio, formatTime, currentAudioId, loading: audioLoading, isPlaying } = audioService()
const { isAuthenticated } = authService()
const { playlists, hasItem, toggleItem } = playlistService()

const isMenuOpen = ref(false)

const isCurrent = computed(() => currentAudioId.value === props.item.id)
const isActivePlaying = computed(() => isCurrent.value && isPlaying.value)
const isActiveLoading = computed(() => isCurrent.value && audioLoading.value)
const isAudiobook = computed(() => props.item.type === 'AUDIOBOOK')
const typeLabel = computed(() => (isAudiobook.value ? 'Аудиокнига' : 'Подкаст'))

function handleClick() {
  playPauseAudio(props.item.id)
}
</script>

<template>
  <div
      class="group flex items-center gap-3.5 p-2.5 sm:p-3 rounded-2xl border cursor-pointer transition-all duration-200 bg-card shadow-xs dark:shadow-none"
      :class="isCurrent
      ? 'border-primary ring-1 ring-inset ring-primary/30 bg-primary/5 dark:bg-primary/10'
      : 'border-zinc-200/80 dark:border-white/10 hover:border-primary/50 hover:shadow-md dark:hover:bg-zinc-900'"
      @click="handleClick"
  >
    <div class="relative size-14 sm:size-16 rounded-xl bg-muted overflow-hidden flex items-center justify-center shrink-0">
      <template v-if="item.coverUrl">
        <img
            :src="item.coverUrl"
            alt=""
            aria-hidden="true"
            class="absolute inset-0 size-full object-cover scale-150 blur-lg saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none transform-gpu"
        />
        <img
            :src="item.coverUrl"
            :alt="item.title"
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
        <template v-else-if="isActivePlaying">
          <span class="flex items-center sm:group-hover:hidden">
            <EqualizerBars :active="true" size="md" />
          </span>
          <Pause class="size-5 fill-current hidden sm:group-hover:block" />
        </template>
        <Play v-else class="size-5 fill-current ml-0.5" />
      </div>
    </div>

    <div class="flex-1 min-w-0">
      <div class="flex items-center gap-2 min-w-0">
        <h3
            class="text-sm sm:text-[15px] font-semibold truncate transition-colors"
            :class="isCurrent ? 'text-primary' : 'text-foreground group-hover:text-primary'"
        >
          {{ item.title }}
        </h3>
        <span
            v-if="isCurrent"
            class="hidden sm:inline shrink-0 text-[11px] font-medium text-primary"
        >
          {{ isActiveLoading ? 'Загрузка…' : isActivePlaying ? 'Играет' : 'На паузе' }}
        </span>
      </div>

      <div class="mt-1 flex items-center gap-2 min-w-0 text-xs sm:text-sm text-muted-foreground">
        <span class="truncate">{{ item.authorName }}</span>
        <template v-if="showType">
          <span class="opacity-40 shrink-0">·</span>
          <span class="inline-flex items-center gap-1 shrink-0 text-xs">
            <BookOpen v-if="isAudiobook" class="size-3 opacity-80" />
            <Mic v-else class="size-3 opacity-80" />
            <span>{{ typeLabel }}</span>
          </span>
        </template>

        <MaterialTags
            :tags="item.tags"
            class="mt-1.5"
        />
      </div>
    </div>

    <div class="flex items-center gap-2 sm:gap-2.5 shrink-0">
      <RouterLink
          v-if="item.categoryName"
          :to="{ name: 'home', query: { category: item.categoryId } }"
          class="hidden md:inline-flex max-w-44"
          @click.stop
      >
        <Badge
            variant="secondary"
            class="max-w-full rounded-full text-[11px] font-medium px-2.5 py-0.5 cursor-pointer hover:bg-primary/10 hover:text-primary transition-colors"
        >
          <span class="truncate">{{ item.categoryName }}</span>
        </Badge>
      </RouterLink>

      <div
          v-if="isAuthenticated()"
          class="transition-opacity duration-200"
          :class="isMenuOpen
          ? 'opacity-100'
          : 'sm:opacity-0 sm:group-hover:opacity-100 sm:focus-within:opacity-100'"
          @click.stop
      >
        <DropdownMenu v-model:open="isMenuOpen">
          <DropdownMenuTrigger as-child>
            <Button
                variant="ghost"
                size="icon"
                class="size-8 rounded-full text-muted-foreground hover:text-foreground cursor-pointer"
                title="Добавить в плейлист"
                @click.stop
            >
              <ListPlus class="size-4" />
            </Button>
          </DropdownMenuTrigger>

          <DropdownMenuContent align="end" class="w-52">
            <DropdownMenuLabel class="text-xs">Добавить в плейлист</DropdownMenuLabel>
            <DropdownMenuSeparator />

            <template v-if="playlists.length > 0">
              <DropdownMenuItem
                  v-for="playlist in playlists"
                  :key="playlist.id"
                  class="flex items-center justify-between gap-2 cursor-pointer"
                  @click="toggleItem(playlist.id, item.id)"
              >
                <span class="truncate">{{ playlist.name }}</span>
                <Check v-if="hasItem(playlist, item.id)" class="size-4 text-primary shrink-0" />
              </DropdownMenuItem>
            </template>

            <DropdownMenuItem v-else as-child>
              <RouterLink to="/profile?tab=playlists" class="text-xs text-muted-foreground cursor-pointer">
                Создать плейлист
              </RouterLink>
            </DropdownMenuItem>
          </DropdownMenuContent>
        </DropdownMenu>
      </div>

      <span class="inline-flex items-center gap-1 text-xs font-mono tabular-nums text-muted-foreground pr-1">
        <Clock class="size-3.5 opacity-70 hidden sm:inline" />
        {{ formatTime(item.durationMs ? item.durationMs / 1000 : null) }}
      </span>
    </div>
  </div>
</template>