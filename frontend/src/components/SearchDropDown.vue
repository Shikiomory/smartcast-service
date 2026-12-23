<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import {
  Search,
  X,
  FileAudio,
  User,
  Tag,
  Layers,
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
import { useRouter } from 'vue-router'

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
  { value: 'TAG', label: 'Теги' },
]

const typeLabels: Record<SearchItemType, string> = {
  TITLE: 'Материал',
  AUTHOR: 'Автор',
  GENRE: 'Жанр',
  TAG: 'Тег',
}

const isFocused = ref(false)
const popoverOpen = computed({
  get: () => isFocused.value && isSearching.value,
  set: (val: boolean) => {
    isFocused.value = val
  },
})

const router = useRouter()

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

  if (item.type === 'GENRE') {
    router.push({
      name: 'home',
      query: { category: item.id },
    })
    handleClear()
    return
  }

  if (item.type === 'TAG') {
    router.push({
      name: 'home',
      query: { tag: item.name },
    })
    handleClear()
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
      <div data-search-anchor class="group/search w-full">
        <InputGroup class="h-10 rounded-full border-border/80 bg-muted/40 hover:bg-muted/60 focus-within:bg-background transition-colors">
          <InputGroupAddon align="inline-start">
            <Search class="size-4 text-muted-foreground transition-colors group-focus-within/search:text-primary" />
          </InputGroupAddon>

          <InputGroupInput
              v-model="query"
              type="text"
              maxlength="200"
              placeholder="Поиск..."
              @focus="isFocused = true"
              @click="isFocused = true"
              @input="isFocused = true"
              @keydown.esc="isFocused = false"
          />

          <InputGroupAddon v-if="loading" align="inline-end">
            <Loader2 class="size-3.5 animate-spin text-muted-foreground" />
          </InputGroupAddon>

          <InputGroupAddon v-else-if="query" align="inline-end">
            <InputGroupButton
                size="icon-xs"
                variant="ghost"
                class="rounded-full text-muted-foreground hover:text-foreground cursor-pointer"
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
        :side-offset="10"
        class="w-[calc(100vw-2rem)] sm:w-128 p-0 overflow-hidden rounded-2xl border-zinc-200 dark:border-border/80 bg-popover shadow-xl shadow-zinc-900/10 dark:shadow-black/50"
        @open-auto-focus.prevent
        @interact-outside="handleInteractOutside"
    >
      <div class="p-2.5 border-b border-zinc-200 dark:border-border/60 bg-zinc-50 dark:bg-muted/30">
        <Tabs v-model="scope" class="w-full">
          <TabsList class="h-9 w-full grid grid-cols-[auto_auto_auto_auto_auto] sm:grid-cols-5 rounded-xl bg-zinc-200/75 dark:bg-muted p-1">
            <TabsTrigger
                v-for="item in scopeOptions"
                :key="item.value"
                :value="item.value"
                class="h-7 min-w-0 px-0.5 sm:px-2 rounded-lg text-[11px] sm:text-xs font-medium text-zinc-600 dark:text-muted-foreground transition-all cursor-pointer data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-background dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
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
        <div class="p-1.5 space-y-0.5">
          <template v-if="loading">
            <div v-for="i in 4" :key="i" class="flex items-center gap-3 px-2.5 py-2 animate-pulse">
              <div class="size-10 rounded-xl bg-muted shrink-0" />
              <div class="flex-1 min-w-0">
                <div class="h-3.5 w-2/3 rounded bg-muted" />
              </div>
              <div class="h-5 w-16 rounded-md bg-muted shrink-0" />
            </div>
          </template>

          <div v-else-if="error" class="p-6 text-center space-y-2.5">
            <div class="size-10 rounded-full bg-destructive/10 flex items-center justify-center mx-auto">
              <AlertCircle class="size-5 text-destructive" />
            </div>
            <p class="text-sm text-destructive">{{ error }}</p>
            <Button variant="outline" size="sm" class="cursor-pointer" @click="executeSearch()">
              Повторить
            </Button>
          </div>

          <div v-else-if="results.length === 0" class="p-8 text-center space-y-2">
            <div class="size-10 rounded-full bg-muted flex items-center justify-center mx-auto">
              <Search class="size-4 text-muted-foreground" />
            </div>
            <div>
              <p class="text-sm font-medium text-foreground">Ничего не найдено</p>
              <p class="text-xs text-muted-foreground mt-1">
                Попробуйте изменить запрос или переключить вкладку фильтра
              </p>
            </div>
          </div>

          <template v-else>
            <button
                v-for="item in results"
                :key="`${item.type}-${item.id}`"
                type="button"
                class="w-full flex items-center gap-3 px-2.5 py-2 rounded-xl text-left transition-colors group cursor-pointer"
                :class="item.type === 'TITLE' && currentAudioId === item.id
                  ? 'bg-primary/10 hover:bg-primary/15'
                  : 'hover:bg-accent/70'"
                @click="handleSelectItem(item)"
            >
              <div
                  class="relative size-10 rounded-xl border flex items-center justify-center overflow-hidden shrink-0 transition-colors"
                  :class="item.type === 'TITLE' && currentAudioId === item.id
                    ? 'bg-primary/10 border-primary/40 text-primary'
                    : 'bg-muted/70 border-border/60 text-muted-foreground group-hover:border-border'"
              >
                <FileAudio v-if="item.type === 'TITLE'" class="size-4" />
                <User v-else-if="item.type === 'AUTHOR'" class="size-4" />
                <Layers v-else-if="item.type === 'GENRE'" class="size-4" />
                <Tag v-else class="size-4" />

                <div
                    v-if="item.type === 'TITLE'"
                    class="absolute inset-0 flex items-center justify-center transition-opacity"
                    :class="currentAudioId === item.id
                      ? 'opacity-100 bg-primary text-primary-foreground'
                      : 'opacity-0 group-hover:opacity-100 bg-black/55 text-white'"
                >
                  <Loader2 v-if="audioLoading && currentAudioId === item.id" class="size-4 animate-spin" />
                  <Pause v-else-if="isPlaying && currentAudioId === item.id" class="size-4 fill-current" />
                  <Play v-else class="size-4 fill-current ml-0.5" />
                </div>
              </div>

              <span
                  class="flex-1 min-w-0 text-sm truncate transition-colors"
                  :class="item.type === 'TITLE' && currentAudioId === item.id
                    ? 'text-primary font-semibold'
                    : 'font-medium text-foreground group-hover:text-primary'"
              >
                {{ item.name }}
              </span>

              <Badge
                  :variant="item.type === 'TITLE' ? 'secondary' : 'outline'"
                  class="text-[11px] font-medium px-2 py-0 h-5.5 rounded-md shrink-0 transition-colors"
                  :class="item.type === 'TITLE' && currentAudioId === item.id
                    ? 'bg-primary/15 text-primary border-transparent'
                    : item.type === 'TITLE'
                      ? 'bg-secondary/80 text-secondary-foreground'
                      : 'border-border/70 text-muted-foreground'"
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
          v-if="!loading && !error && results.length > 0"
          class="px-3.5 py-2 border-t border-border/60 bg-muted/30 flex items-center justify-between text-xs text-muted-foreground"
      >
        <span>Найдено: <strong class="font-medium text-foreground tabular-nums">{{ totalElements }}</strong></span>
        <span v-if="!hasMore && totalElements > 5" class="text-[11px]">Показаны все результаты</span>
      </div>
    </PopoverContent>
  </Popover>
</template>
