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

import { Card } from '@/components/ui/card'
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
      showCategory?: boolean
      showType?: boolean
    }>(),
    {
      showCategory: true,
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

function handleCardClick() {
  playPauseAudio(props.item.id)
}
</script>

<template>
  <Card
      class="group h-full py-0 gap-0 overflow-hidden rounded-2xl flex flex-col cursor-pointer bg-card border transition-all duration-200 shadow-xs dark:shadow-none"
      :class="isCurrent
      ? 'border-primary ring-1 ring-inset ring-primary/30'
      : 'border-zinc-200/80 dark:border-white/10 hover:border-primary/50 hover:shadow-md dark:hover:border-primary/50'"
      @click="handleCardClick"
  >
    <div class="relative aspect-square w-full bg-muted overflow-hidden flex items-center justify-center shrink-0">
      <template v-if="item.coverUrl">
        <img
            :src="item.coverUrl"
            alt=""
            aria-hidden="true"
            class="absolute inset-0 size-full object-cover scale-150 blur-2xl saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none transform-gpu"
        />
        <img
            :src="item.coverUrl"
            :alt="item.title"
            class="relative size-full object-cover transition-transform duration-300 group-hover:scale-105"
        />
      </template>
      <FileAudio
          v-else
          class="size-12 text-muted-foreground/70 transition-transform duration-300 group-hover:scale-105"
      />

      <div
          class="absolute inset-0 transition-colors duration-200 pointer-events-none"
          :class="isCurrent ? 'bg-black/20' : 'bg-black/0 group-hover:bg-black/15'"
      />

      <div
          v-if="isAuthenticated()"
          class="absolute top-2.5 left-2.5 z-10 transition-opacity duration-200"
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
                class="size-8 rounded-full bg-black/55 hover:bg-black/75 text-white hover:text-white backdrop-blur-sm shadow-sm cursor-pointer"
                title="Добавить в плейлист"
                @click.stop
            >
              <ListPlus class="size-4" />
            </Button>
          </DropdownMenuTrigger>

          <DropdownMenuContent align="start" class="w-52">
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

      <RouterLink
          v-if="showCategory && item.categoryName"
          :to="{ name: 'home', query: { category: item.categoryId } }"
          class="absolute top-2.5 right-2.5 z-10 max-w-[calc(100%-3.5rem)]"
          @click.stop
      >
        <Badge
            class="max-w-full rounded-full border-0 bg-black/60 text-white backdrop-blur-sm text-[11px] font-medium px-2.5 py-0.5 cursor-pointer hover:bg-primary transition-colors"
        >
          <span class="truncate">{{ item.categoryName }}</span>
        </Badge>
      </RouterLink>

      <div
          class="absolute bottom-3 right-3 z-10 size-11 rounded-full bg-primary text-primary-foreground shadow-lg shadow-primary/30 flex items-center justify-center transition-all duration-200"
          :class="isCurrent
          ? 'opacity-100 translate-y-0 scale-100'
          : 'opacity-0 translate-y-2 scale-95 group-hover:opacity-100 group-hover:translate-y-0 group-hover:scale-100'"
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

    <div class="flex flex-1 flex-col p-3.5 sm:p-4">
      <h3
          class="text-sm sm:text-[15px] font-semibold leading-snug line-clamp-2 transition-colors"
          :class="isCurrent ? 'text-primary' : 'text-foreground group-hover:text-primary'"
      >
        {{ item.title }}
      </h3>

      <p class="mt-1 text-xs sm:text-sm text-muted-foreground truncate">
        {{ item.authorName }}
      </p>

      <MaterialTags
          :tags="item.tags"
          :limit="2"
          class="mt-2"
      />

      <div class="mt-auto pt-3 flex items-center justify-between gap-2 text-xs text-muted-foreground">
        <span v-if="isCurrent" class="text-[11px] font-medium text-primary truncate">
          {{ isActiveLoading ? 'Загрузка…' : isActivePlaying ? 'Играет' : 'На паузе' }}
        </span>
        <span v-else-if="showType" class="inline-flex items-center gap-1 min-w-0">
          <BookOpen v-if="isAudiobook" class="size-3.5 shrink-0 opacity-75" />
          <Mic v-else class="size-3.5 shrink-0 opacity-75" />
          <span class="truncate">{{ typeLabel }}</span>
        </span>

        <span
            class="inline-flex items-center gap-1 font-mono tabular-nums shrink-0"
            :class="{ 'ml-auto': !isCurrent && !showType }"
        >
          <Clock class="size-3.5 opacity-70" />
          {{ formatTime(item.durationMs ? item.durationMs / 1000 : null) }}
        </span>
      </div>
    </div>
  </Card>
</template>