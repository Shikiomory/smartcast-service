<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  Search,
  X,
  FileAudio,
  Play,
  Pause,
  Loader2,
  ChevronLeft,
  ChevronRight,
  AlertCircle,
} from '@lucide/vue'

import { searchService, type SearchScope, type SearchSort } from '../composables/searchService'
import { audioService } from '../composables/audioService'

import {
  Popover,
  PopoverAnchor,
  PopoverContent,
} from '@/components/ui/popover'

import {
  InputGroup,
  InputGroupAddon,
  InputGroupButton,
  InputGroupInput,
} from '@/components/ui/input-group'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'

import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { ScrollArea } from '@/components/ui/scroll-area'

const {
  query,
  scope,
  sort,
  results,
  totalElements,
  loading,
  loadingMore,
  error,
  isSearching,
  hasMore,
  loadMore,
  executeSearch,
  clearSearch,
} = searchService()

const { playPauseAudio, formatTime, currentAudioId, isPlaying, loading: audioLoading } = audioService()

const scopeOptions: { value: SearchScope; label: string }[] = [
  { value: 'ALL', label: 'Все' },
  { value: 'TITLE', label: 'Названия' },
  { value: 'AUTHOR', label: 'Авторы' },
  { value: 'GENRE', label: 'Жанры' },
]

const sortOptions: { value: SearchSort; label: string }[] = [
  { value: 'RELEVANCE', label: 'По релевантности' },
  { value: 'NEWEST', label: 'Сначала новые' },
  { value: 'POPULAR', label: 'Популярные' },
]

const isFocused = ref(false)
const popoverOpen = computed({
  get: () => isFocused.value && isSearching.value,
  set: (val: boolean) => {
    isFocused.value = val
  },
})

function handleClear() {
  clearSearch()
  isFocused.value = false
}

function handleInteractOutside(event: Event) {
  const target = event.target as HTMLElement | null
  if (
      target?.closest('[data-search-anchor]') ||
      target?.closest('[data-reka-popper-content-wrapper], [role="listbox"]')
  ) {
    event.preventDefault()
  }
}

const scrollAreaRef = ref<{ $el: HTMLElement } | null>(null)
const sentinelRef = ref<HTMLElement | null>(null)

watch([query, scope, sort], () => {
  scrollAreaRef.value?.$el
      ?.querySelector('[data-slot="scroll-area-viewport"]')
      ?.scrollTo({ top: 0 })
})

watch(sentinelRef, (el, _, onCleanup) => {
  if (!el) return
  const observer = new IntersectionObserver(
      (entries) => {
        if (entries[0]?.isIntersecting) loadMore()
      },
      { rootMargin: '80px' },
  )
  observer.observe(el)
  onCleanup(() => observer.disconnect())
})
</script>

<template>
  <Popover v-model:open="popoverOpen">
    <PopoverAnchor as-child>
      <div data-search-anchor class="w-full max-w-xs lg:max-w-sm">
        <InputGroup class="h-9 rounded-full bg-muted/40">
          <InputGroupAddon align="inline-start">
            <Search class="size-4 text-muted-foreground" />
          </InputGroupAddon>

          <InputGroupInput
              v-model="query"
              type="text"
              placeholder="Поиск..."
              @focus="isFocused = true"
              @click="isFocused = true"
              @input="isFocused = true"
          />

          <InputGroupAddon v-if="loading" align="inline-end">
            <Loader2 class="size-3.5 animate-spin text-muted-foreground" />
          </InputGroupAddon>

          <InputGroupAddon v-else-if="query" align="inline-end">
            <InputGroupButton
                size="icon-xs"
                variant="ghost"
                class="rounded-full cursor-pointer"
                title="Очистить поиск"
                @click="handleClear"
            >
              <X class="size-3.5" />
            </InputGroupButton>
          </InputGroupAddon>
        </InputGroup>
      </div>
    </PopoverAnchor>

    <PopoverContent
        align="center"
        :side-offset="8"
        class="w-[calc(100vw-2rem)] sm:w-[540px] p-0 overflow-hidden"
        @open-auto-focus.prevent
        @interact-outside="handleInteractOutside"
    >
      <div class="p-3 border-b bg-muted/30 flex flex-col sm:flex-row sm:items-center justify-between gap-2">
        <Tabs v-model="scope" class="w-full sm:w-auto">
          <TabsList class="h-8 w-full sm:w-auto">
            <TabsTrigger
                v-for="item in scopeOptions"
                :key="item.value"
                :value="item.value"
                class="text-xs px-2.5 h-6 cursor-pointer"
            >
              {{ item.label }}
            </TabsTrigger>
          </TabsList>
        </Tabs>

        <Select v-model="sort">
          <SelectTrigger class="w-full sm:w-[180px] h-8 text-xs cursor-pointer bg-background">
            <SelectValue placeholder="Сортировка" />
          </SelectTrigger>
          <SelectContent>
            <SelectItem
                v-for="item in sortOptions"
                :key="item.value"
                :value="item.value"
                class="text-xs cursor-pointer"
            >
              {{ item.label }}
            </SelectItem>
          </SelectContent>
        </Select>
      </div>

      <ScrollArea
          ref="scrollAreaRef"
          class="max-h-[360px] [&_[data-slot=scroll-area-viewport]>div]:block!"
      >
        <div class="divide-y">
        <template v-if="loading && results.length === 0">
          <div v-for="i in 4" :key="i" class="flex items-center gap-3 p-3 animate-pulse">
            <div class="size-11 rounded-md bg-muted shrink-0" />
            <div class="flex-1 space-y-2">
              <div class="h-3.5 w-3/4 rounded bg-muted" />
              <div class="h-3 w-1/2 rounded bg-muted" />
            </div>
          </div>
        </template>

        <div v-else-if="error" class="p-6 text-center space-y-2">
          <AlertCircle class="size-6 text-destructive mx-auto" />
          <p class="text-sm text-destructive">{{ error }}</p>
          <Button variant="outline" size="sm" class="cursor-pointer" @click="executeSearch()">
            Повторить
          </Button>
        </div>

        <div v-else-if="results.length === 0" class="p-8 text-center">
          <p class="text-sm font-medium">Ничего не найдено</p>
          <p class="text-xs text-muted-foreground mt-1">
            Попробуйте изменить запрос или переключить вкладку фильтра
          </p>
        </div>

        <template v-else>
          <button
              v-for="item in results"
              :key="item.id"
              type="button"
              class="w-full flex items-center gap-3 p-3 text-left hover:bg-accent/50 transition-colors group cursor-pointer"
              :class="{ 'bg-accent/30': currentAudioId === item.id }"
              @click="playPauseAudio(item.id)"
          >
            <div class="relative size-11 rounded-md bg-muted border flex items-center justify-center overflow-hidden shrink-0">
              <img
                  v-if="item.coverUrl"
                  :src="item.coverUrl"
                  :alt="item.title"
                  class="size-full object-cover"
              />
              <FileAudio v-else class="size-5 text-muted-foreground" />

              <div
                  class="absolute inset-0 bg-black/45 text-white flex items-center justify-center transition-opacity"
                  :class="currentAudioId === item.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
              >
                <Loader2 v-if="audioLoading && currentAudioId === item.id" class="size-4 animate-spin" />
                <Pause v-else-if="isPlaying && currentAudioId === item.id" class="size-4 fill-current" />
                <Play v-else class="size-4 fill-current ml-0.5" />
              </div>
            </div>

            <div class="flex-1 min-w-0">
              <p
                  class="text-sm font-medium truncate transition-colors group-hover:text-primary"
                  :class="{ 'text-primary': currentAudioId === item.id }"
              >
                {{ item.title }}
              </p>
              <div class="flex items-center gap-2 mt-0.5">
                <span class="text-xs text-muted-foreground truncate">
                  {{ item.authorName }}
                </span>
                <Badge
                    v-if="item.categoryName"
                    variant="secondary"
                    class="text-[10px] px-1.5 py-0 h-4 shrink-0"
                >
                  {{ item.categoryName }}
                </Badge>
              </div>
            </div>

            <span class="text-xs font-mono text-muted-foreground shrink-0">
              {{ formatTime(item.durationMs ? item.durationMs / 1000 : null) }}
            </span>
          </button>
        </template>
          <div
              v-if="results.length > 0 && hasMore"
              ref="sentinelRef"
              class="py-3 flex justify-center"
          >
            <Loader2 v-if="loadingMore" class="size-4 animate-spin text-muted-foreground" />
          </div>
        </div>
      </ScrollArea>

      <div
          v-if="!error && results.length > 0"
          class="px-3 py-2 border-t bg-muted/30 flex items-center justify-between text-xs text-muted-foreground"
      >
        <span>Найдено: <strong class="font-medium text-foreground">{{ totalElements }}</strong></span>
        <span v-if="!hasMore && totalElements > 5" class="text-[11px]">Показаны все результаты</span>
      </div>
    </PopoverContent>
  </Popover>
</template>