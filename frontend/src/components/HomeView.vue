<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import {
  AlertCircle,
  Inbox,
  ChevronRight,
  ArrowLeft,
  Mic,
  BookOpen,
  History,
} from '@lucide/vue'

import { authService } from '../composables/authService'
import { playlistService } from '../composables/playlistService'
import { historyService } from '../composables/historyService'
import { request } from '../composables/api'
import type { ListeningHistoryItem, Material, MaterialType } from '../types/material'

import ContinueListeningCard from './cards/ContinueListeningCard.vue'
import MaterialCard from './cards/MaterialCard.vue'
import MaterialRow from './cards/MaterialRow.vue'
import { Button } from '@/components/ui/button'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import {
  Carousel,
  CarouselContent,
  CarouselItem,
  CarouselNext,
  CarouselPrevious,
} from '@/components/ui/carousel'

type TypeFilter = 'ALL' | MaterialType

const { isAuthenticated } = authService()
const { playlists, loadPlaylists } = playlistService()
const { history, loadHistory } = historyService()

const materials = ref<Material[]>([])
const loading = ref(false)
const errorMessage = ref<string | null>(null)
const selectedType = ref<TypeFilter>('ALL')
const selectedCategory = ref<string>('ALL')

const typeCounts = computed(() => {
  let podcasts = 0
  let audiobooks = 0
  for (const item of materials.value) {
    if (item.type === 'AUDIOBOOK') audiobooks += 1
    else podcasts += 1
  }
  return {
    ALL: materials.value.length,
    PODCAST: podcasts,
    AUDIOBOOK: audiobooks,
  }
})

const typeOptions = computed<{ value: TypeFilter; label: string; count: number }[]>(() => [
  { value: 'ALL', label: 'Все', count: typeCounts.value.ALL },
  { value: 'PODCAST', label: 'Подкасты', count: typeCounts.value.PODCAST },
  { value: 'AUDIOBOOK', label: 'Аудиокниги', count: typeCounts.value.AUDIOBOOK },
])

const typeFilteredMaterials = computed(() => {
  if (selectedType.value === 'ALL') return materials.value
  return materials.value.filter((item) => item.type === selectedType.value)
})

const latestMaterials = computed(() =>
    [...typeFilteredMaterials.value].sort((a, b) => b.id - a.id),
)

const recentPreview = computed(() => latestMaterials.value.slice(0, 6))

const categorySections = computed(() => {
  const map = new Map<string, Material[]>()

  for (const item of latestMaterials.value) {
    const key = item.categoryName?.trim() || 'Без жанра'
    if (!map.has(key)) {
      map.set(key, [])
    }
    map.get(key)!.push(item)
  }

  return Array.from(map.entries())
      .map(([name, items]) => ({ name, items }))
      .sort((a, b) => b.items.length - a.items.length || a.name.localeCompare(b.name, 'ru'))
})

const filteredTitle = computed(() =>
    selectedCategory.value === 'LATEST' ? 'Новинки' : selectedCategory.value,
)

const filteredMaterials = computed(() => {
  if (selectedCategory.value === 'ALL' || selectedCategory.value === 'LATEST') {
    return latestMaterials.value
  }
  return categorySections.value.find((section) => section.name === selectedCategory.value)?.items ?? []
})

const continueListening = computed<ListeningHistoryItem[]>(() => {
  if (!isAuthenticated()) return []

  const items = (history.value ?? []) as ListeningHistoryItem[]
  return items
      .filter((entry) => {
        if (!entry?.material || entry.positionMs <= 0) return false
        if (selectedType.value !== 'ALL' && entry.material.type !== selectedType.value) {
          return false
        }
        const duration = entry.material.durationMs
        if (duration && duration > 0 && entry.positionMs / duration >= 0.95) {
          return false
        }
        return true
      })
      .sort(
          (a, b) =>
              new Date(b.lastListenedAt).getTime() - new Date(a.lastListenedAt).getTime(),
      )
      .slice(0, 4)
})

const emptyTypeLabel = computed(() => {
  if (selectedType.value === 'PODCAST') return 'Подкастов пока нет'
  if (selectedType.value === 'AUDIOBOOK') return 'Аудиокниг пока нет'
  return 'Каталог пока пуст'
})

async function loadMaterials() {
  loading.value = true
  errorMessage.value = null
  try {
    materials.value = await request<Material[]>('/rest-api/public/materials')
    syncSelectedCategory()
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : 'Не удалось загрузить материалы'
  } finally {
    loading.value = false
  }
}

function syncSelectedCategory() {
  if (
      selectedCategory.value !== 'ALL' &&
      selectedCategory.value !== 'LATEST' &&
      !categorySections.value.some((section) => section.name === selectedCategory.value)
  ) {
    selectedCategory.value = 'ALL'
  }
}

function selectCategory(name: string) {
  selectedCategory.value = name
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

watch(selectedType, () => {
  syncSelectedCategory()
})

watch(
    () => isAuthenticated(),
    (authenticated) => {
      if (!authenticated) return
      if (playlists.value.length === 0) {
        loadPlaylists()
      }
      loadHistory()
    },
    { immediate: true },
)

onMounted(() => {
  loadMaterials()
})
</script>

<template>
  <div class="w-full max-w-[1536px] mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-8 space-y-9">
    <div class="flex flex-col gap-4">
      <div class="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
        <div>
          <h1 class="text-2xl sm:text-3xl font-bold tracking-tight text-foreground">
            Каталог
          </h1>
          <p class="mt-1 text-sm text-muted-foreground">
            Подкасты, лекции и аудиокниги
          </p>
        </div>

        <div class="max-w-full overflow-x-auto pb-0.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
          <Tabs v-model="selectedType" class="w-fit">
            <TabsList class="h-10 rounded-full bg-zinc-200/75 dark:bg-zinc-900 p-1 border border-zinc-200/60 dark:border-white/10">
              <TabsTrigger
                  v-for="tab in typeOptions"
                  :key="tab.value"
                  :value="tab.value"
                  class="h-8 rounded-full px-3 sm:px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground transition-all cursor-pointer gap-1.5 data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
              >
                <Mic v-if="tab.value === 'PODCAST'" class="size-3.5 shrink-0" />
                <BookOpen v-else-if="tab.value === 'AUDIOBOOK'" class="size-3.5 shrink-0" />
                <span>{{ tab.label }}</span>
                <span
                    v-if="!loading && !errorMessage"
                    class="text-[11px] tabular-nums opacity-70"
                >
                  {{ tab.count }}
                </span>
              </TabsTrigger>
            </TabsList>
          </Tabs>
        </div>
      </div>

      <div
          v-if="!loading && !errorMessage && categorySections.length > 0"
          class="flex items-center gap-2 overflow-x-auto pb-1 -mx-4 px-4 sm:mx-0 sm:px-0 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      >
        <button
            type="button"
            class="shrink-0 h-9 px-4 rounded-full text-sm font-medium transition-all cursor-pointer"
            :class="selectedCategory === 'ALL'
            ? 'bg-primary text-primary-foreground shadow-sm shadow-primary/25'
            : 'bg-card border border-zinc-200/80 dark:border-white/10 text-muted-foreground hover:text-foreground hover:border-primary/40'"
            @click="selectCategory('ALL')"
        >
          Все жанры
        </button>

        <button
            v-for="section in categorySections"
            :key="section.name"
            type="button"
            class="shrink-0 h-9 px-4 rounded-full text-sm font-medium transition-all cursor-pointer inline-flex items-center gap-1.5"
            :class="selectedCategory === section.name
            ? 'bg-primary text-primary-foreground shadow-sm shadow-primary/25'
            : 'bg-card border border-zinc-200/80 dark:border-white/10 text-muted-foreground hover:text-foreground hover:border-primary/40'"
            @click="selectCategory(section.name)"
        >
          <span>{{ section.name }}</span>
          <span
              class="text-xs tabular-nums"
              :class="selectedCategory === section.name ? 'text-primary-foreground/80' : 'text-muted-foreground/70'"
          >
            {{ section.items.length }}
          </span>
        </button>
      </div>
    </div>

    <Alert v-if="errorMessage" variant="destructive" class="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-card">
      <div class="flex items-start gap-2.5">
        <AlertCircle class="size-4 mt-0.5 shrink-0" />
        <div>
          <AlertTitle>Ошибка при загрузке каталога</AlertTitle>
          <AlertDescription>{{ errorMessage }}</AlertDescription>
        </div>
      </div>

      <Button
          variant="outline"
          size="sm"
          class="border-destructive/40 hover:bg-destructive/10 shrink-0 cursor-pointer"
          @click="loadMaterials"
      >
        Повторить
      </Button>
    </Alert>

    <div v-else-if="loading" class="space-y-9">
      <div class="space-y-4">
        <div class="h-6 w-32 rounded-md bg-muted animate-pulse" />
        <div class="grid grid-cols-1 md:grid-cols-2 gap-3 sm:gap-4">
          <div
              v-for="i in 4"
              :key="`row-skel-${i}`"
              class="flex items-center gap-3.5 p-3 rounded-2xl border border-zinc-200/80 dark:border-white/10 bg-card animate-pulse"
          >
            <div class="size-14 sm:size-16 rounded-xl bg-muted shrink-0" />
            <div class="flex-1 space-y-2">
              <div class="h-4 w-3/5 rounded bg-muted" />
              <div class="h-3.5 w-2/5 rounded bg-muted" />
            </div>
          </div>
        </div>
      </div>

      <div class="space-y-4">
        <div class="h-6 w-44 rounded-md bg-muted animate-pulse" />
        <div class="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5 gap-4 sm:gap-5">
          <div
              v-for="i in 5"
              :key="`card-skel-${i}`"
              class="rounded-2xl overflow-hidden border border-zinc-200/80 dark:border-white/10 bg-card animate-pulse"
          >
            <div class="aspect-square w-full bg-muted" />
            <div class="p-3.5 sm:p-4 space-y-2.5">
              <div class="h-4 w-4/5 rounded bg-muted" />
              <div class="h-3.5 w-1/2 rounded bg-muted" />
              <div class="h-3 w-12 rounded bg-muted mt-3" />
            </div>
          </div>
        </div>
      </div>
    </div>

    <div
        v-else-if="!typeFilteredMaterials.length"
        class="flex flex-col items-center justify-center rounded-2xl border border-dashed border-zinc-300 dark:border-white/15 bg-card p-12 text-center"
    >
      <div class="size-12 rounded-full bg-muted flex items-center justify-center mb-3">
        <Inbox class="size-6 text-muted-foreground" />
      </div>
      <h3 class="text-base font-semibold">{{ emptyTypeLabel }}</h3>
      <p class="text-sm text-muted-foreground mt-1">
        {{
          selectedType === 'ALL'
              ? 'Опубликованные записи появятся здесь после модерации.'
              : 'Попробуйте переключиться на другой формат.'
        }}
      </p>
      <Button
          v-if="selectedType !== 'ALL' && materials.length > 0"
          variant="outline"
          size="sm"
          class="mt-4 cursor-pointer"
          @click="selectedType = 'ALL'"
      >
        Показать всё
      </Button>
    </div>

    <template v-else-if="selectedCategory === 'ALL'">
      <section v-if="continueListening.length > 0" class="space-y-4">
        <div class="flex items-end justify-between gap-4">
          <div class="flex items-center gap-2.5">
            <History class="size-5 text-primary shrink-0" />
            <h2 class="text-xl font-bold tracking-tight text-foreground leading-tight">
              Продолжить прослушивание
            </h2>
          </div>

          <Button
              variant="ghost"
              size="sm"
              as-child
              class="h-8 gap-1 text-muted-foreground hover:text-foreground shrink-0"
          >
            <RouterLink to="/profile?tab=history">
              <span>История</span>
              <ChevronRight class="size-4" />
            </RouterLink>
          </Button>
        </div>

        <div class="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-3.5 sm:gap-4">
          <ContinueListeningCard
              v-for="entry in continueListening"
              :key="`resume-${entry.material.id}`"
              :entry="entry"
          />
        </div>
      </section>

      <section class="space-y-4">
        <div class="flex items-end justify-between gap-4">
          <div>
            <h2 class="text-xl font-bold tracking-tight text-foreground">Новинки</h2>
            <p class="text-xs sm:text-sm text-muted-foreground mt-0.5">
              Свежие добавления в каталог
            </p>
          </div>

          <Button
              v-if="latestMaterials.length > 6"
              variant="ghost"
              size="sm"
              class="h-8 gap-1 text-muted-foreground hover:text-foreground cursor-pointer shrink-0"
              @click="selectCategory('LATEST')"
          >
            <span>Все</span>
            <ChevronRight class="size-4" />
          </Button>
        </div>

        <div class="grid grid-cols-1 md:grid-cols-2 gap-3 sm:gap-4">
          <MaterialRow
              v-for="item in recentPreview"
              :key="`latest-${item.id}`"
              :item="item"
          />
        </div>
      </section>

      <section
          v-for="section in categorySections"
          :key="section.name"
      >
        <Carousel :opts="{ align: 'start' }" class="w-full space-y-4">
          <div class="flex items-center justify-between gap-4">
            <div class="flex items-baseline gap-2.5 min-w-0">
              <h2 class="text-xl font-bold tracking-tight text-foreground truncate">
                {{ section.name }}
              </h2>
              <span class="text-xs text-muted-foreground tabular-nums shrink-0">
                {{ section.items.length }}
              </span>
            </div>

            <div class="flex items-center gap-2 shrink-0">
              <Button
                  variant="ghost"
                  size="sm"
                  class="h-8 gap-1 text-muted-foreground hover:text-foreground cursor-pointer"
                  @click="selectCategory(section.name)"
              >
                <span>Все</span>
                <ChevronRight class="size-4" />
              </Button>

              <div
                  v-if="section.items.length > 4"
                  class="hidden sm:flex items-center gap-1.5"
                  :class="{ 'xl:hidden': section.items.length <= 5 }"
              >
                <CarouselPrevious
                    class="static top-auto left-auto translate-x-0 translate-y-0 size-8 rounded-full border-zinc-200 dark:border-white/15 bg-card hover:bg-accent cursor-pointer disabled:opacity-35"
                />
                <CarouselNext
                    class="static top-auto right-auto translate-x-0 translate-y-0 size-8 rounded-full border-zinc-200 dark:border-white/15 bg-card hover:bg-accent cursor-pointer disabled:opacity-35"
                />
              </div>
            </div>
          </div>

          <CarouselContent class="-ml-4 py-1">
            <CarouselItem
                v-for="item in section.items"
                :key="`${section.name}-${item.id}`"
                class="pl-4 basis-[78%] sm:basis-1/2 md:basis-1/3 lg:basis-1/4 xl:basis-1/5"
            >
              <MaterialCard
                  :item="item"
                  :show-category="false"
              />
            </CarouselItem>
          </CarouselContent>
        </Carousel>
      </section>
    </template>

    <section v-else class="space-y-5">
      <div class="flex items-center justify-between gap-4">
        <div class="flex items-center gap-3 min-w-0">
          <Button
              variant="outline"
              size="icon"
              class="size-8 rounded-full shrink-0 bg-card border-zinc-200/80 dark:border-white/10 cursor-pointer"
              title="Назад ко всем разделам"
              @click="selectCategory('ALL')"
          >
            <ArrowLeft class="size-4" />
          </Button>
          <div class="flex items-baseline gap-2.5 min-w-0">
            <h2 class="text-xl font-bold tracking-tight text-foreground truncate">
              {{ filteredTitle }}
            </h2>
            <span class="text-xs text-muted-foreground tabular-nums shrink-0">
              {{ filteredMaterials.length }}
            </span>
          </div>
        </div>
      </div>

      <div class="grid grid-cols-2 md:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5 gap-3.5 sm:gap-5">
        <MaterialCard
            v-for="item in filteredMaterials"
            :key="item.id"
            :item="item"
            :show-category="selectedCategory === 'LATEST'"
        />
      </div>
    </section>
  </div>
</template>