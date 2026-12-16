<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  Search,
  X,
  FileAudio,
  User,
  Tag,
  Play,
  Pause,
  Loader2,
  AlertCircle,
} from '@lucide/vue'

import {
  searchService,
  type SearchItem,
  type SearchItemType,
  type SearchScope,
} from '../composables/searchService'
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

import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { ScrollArea } from '@/components/ui/scroll-area'

const {
  query,
  scope,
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

const { playPauseAudio, currentAudioId, isPlaying, loading: audioLoading } = audioService()

const scopeOptions: { value: SearchScope; label: string }[] = [
  { value: 'ALL', label: 'Все' },
  { value: 'TITLE', label: 'Названия' },
  { value: 'AUTHOR', label: 'Авторы' },
  { value: 'GENRE', label: 'Жанры' },
]

const typeLabels: Record<SearchItemType, string> = {
  TITLE: 'Материал',
  AUTHOR: 'Автор',
  GENRE: 'Жанр',
}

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
  if (target?.closest('[data-search-anchor]')) {
    event.preventDefault()
  }
}

function handleSelectItem(item: SearchItem) {
  if (item.type === 'TITLE') {
    playPauseAudio(item.id)
    return
  }

  isFocused.value = false
}

const scrollAreaRef = ref<{ $el: HTMLElement } | null>(null)
const sentinelRef = ref<HTMLElement | null>(null)

watch([query, scope], () => {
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
              maxlength="200"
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
        class="w-[calc(100vw-2rem)] sm:w-135 p-0 overflow-hidden"
        @open-auto-focus.prevent
        @interact-outside="handleInteractOutside"
    >
      <div class="p-2.5 border-b bg-muted/30">
        <Tabs v-model="scope" class="w-full">
          <TabsList class="h-8 w-full grid grid-cols-4">
            <TabsTrigger
                v-for="item in scopeOptions"
                :key="item.value"
                :value="item.value"
                class="text-xs h-6 cursor-pointer"
            >
              {{ item.label }}
            </TabsTrigger>
          </TabsList>
        </Tabs>
      </div>

      <ScrollArea
          ref="scrollAreaRef"
          class="max-h-90 [&_[data-slot=scroll-area-viewport]>div]:block!"
      >
        <div class="divide-y">
          <template v-if="loading && results.length === 0">
            <div v-for="i in 4" :key="i" class="flex items-center gap-3 p-3 animate-pulse">
              <div class="size-9 rounded-md bg-muted shrink-0" />
              <div class="h-3.5 w-2/3 rounded bg-muted" />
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
                :key="`${item.type}-${item.id}`"
                type="button"
                class="w-full flex items-center gap-3 px-3 py-2.5 text-left hover:bg-accent/50 transition-colors group cursor-pointer"
                :class="{ 'bg-accent/30': item.type === 'TITLE' && currentAudioId === item.id }"
                @click="handleSelectItem(item)"
            >
              <div class="relative size-9 rounded-md bg-muted border flex items-center justify-center overflow-hidden shrink-0">
                <FileAudio v-if="item.type === 'TITLE'" class="size-4 text-muted-foreground" />
                <User v-else-if="item.type === 'AUTHOR'" class="size-4 text-muted-foreground" />
                <Tag v-else class="size-4 text-muted-foreground" />

                <div
                    v-if="item.type === 'TITLE'"
                    class="absolute inset-0 bg-black/45 text-white flex items-center justify-center transition-opacity"
                    :class="currentAudioId === item.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'"
                >
                  <Loader2 v-if="audioLoading && currentAudioId === item.id" class="size-4 animate-spin" />
                  <Pause v-else-if="isPlaying && currentAudioId === item.id" class="size-4 fill-current" />
                  <Play v-else class="size-4 fill-current ml-0.5" />
                </div>
              </div>

              <span
                  class="flex-1 min-w-0 text-sm font-medium truncate transition-colors group-hover:text-primary"
                  :class="{ 'text-primary': item.type === 'TITLE' && currentAudioId === item.id }"
              >
                {{ item.name }}
              </span>

              <Badge
                  :variant="item.type === 'TITLE' ? 'secondary' : 'outline'"
                  class="text-[10px] px-1.5 py-0 h-5 shrink-0"
              >
                {{ typeLabels[item.type] }}
              </Badge>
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