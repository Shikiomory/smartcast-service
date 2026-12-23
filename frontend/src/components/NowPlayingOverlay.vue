<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { request } from '../composables/api'
import { audioService } from '../composables/audioService'
import { authService } from '../composables/authService'
import { playlistService } from '../composables/playlistService'
import {
  type MaterialDetails,
  type SubtitleDto,
  type SubtitleWord,
  formatStatus,
} from '../types/material'

import {
  AlignLeft,
  Captions,
  Check,
  ChevronDown,
  Clock,
  Copy,
  FileText,
  ListPlus,
  Loader2,
  Lock,
  Mic,
  Pause,
  Play,
  SkipBack,
  SkipForward,
  Tag,
  User,
  Volume2,
  VolumeX,
} from '@lucide/vue'

import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { Slider } from '@/components/ui/slider'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: [] }>()

const route = useRoute()
const { login, isAuthenticated, authStatus } = authService()
const { playlists, loadPlaylists, hasItem, toggleItem } = playlistService()
const {
  isPlaying,
  volume,
  duration,
  currentTime,
  currentAudioId,
  currentTitle,
  loading,
  hasNext,
  hasPrev,
  playNext,
  playPrev,
  playPauseAudio,
  seekAudio,
  setVolume,
  toggleMute,
  formatTime,
} = audioService()

const materialCache = new Map<number, MaterialDetails>()
const currentMaterial = ref<MaterialDetails | null>(null)

const subtitlesCache = new Map<number, SubtitleDto>()
const subtitles = ref<SubtitleDto | null>(null)
const subtitlesLoading = ref(false)
const subtitlesError = ref<string | null>(null)
const subtitlesAuthRequired = ref(false)

const activeTab = ref<'subtitles' | 'description'>('subtitles')
const viewMode = ref<'interactive' | 'plain'>('interactive')
const autoScroll = ref(true)
const copied = ref(false)
const wordRefs = ref<HTMLElement[]>([])
const subtitlesScrollRef = ref<HTMLElement | null>(null)

const committedWordIndex = ref(-1)
let maxTimeInTrack = 0
let touchStartY = 0

const progressValue = computed({
  get: () => [currentTime.value ?? 0],
  set: (val: number[]) => {
    if (val?.[0] !== undefined) seekAudio(val[0])
  },
})

const volumeValue = computed({
  get: () => [Math.round(volume.value * 100)],
  set: (val: number[]) => {
    if (val?.[0] !== undefined) setVolume(val[0] / 100)
  },
})

function findWordIndexAtTime(t: number): number {
  const words = subtitles.value?.words
  if (!words?.length) return -1

  let idx = -1
  for (let i = 0; i < words.length; i++) {
    if (t >= words[i].start) {
      idx = i
    } else {
      break
    }
  }
  return idx
}

watch(currentAudioId, () => {
  committedWordIndex.value = -1
  maxTimeInTrack = 0
})

watch(subtitles, () => {
  if (currentTime.value !== null) {
    maxTimeInTrack = currentTime.value
    committedWordIndex.value = findWordIndexAtTime(currentTime.value)
  } else {
    committedWordIndex.value = -1
    maxTimeInTrack = 0
  }
})

watch(currentTime, (t) => {
  if (t === null || !subtitles.value?.words?.length) {
    committedWordIndex.value = -1
    maxTimeInTrack = 0
    return
  }

  if (t < maxTimeInTrack - 0.35) {
    maxTimeInTrack = t
    committedWordIndex.value = findWordIndexAtTime(t)
    return
  }

  if (t > maxTimeInTrack) {
    maxTimeInTrack = t
  }

  const candidate = findWordIndexAtTime(t)
  if (candidate > committedWordIndex.value) {
    committedWordIndex.value = candidate
  }
})

const activeWordIndex = computed(() => {
  const idx = committedWordIndex.value
  if (idx === -1 || currentTime.value === null || !subtitles.value?.words?.length) return -1

  const t = currentTime.value
  const words = subtitles.value.words
  const current = words[idx]
  const next = words[idx + 1]

  if (t <= current.end) return idx
  if (next && next.start - current.end <= 0.45 && t < next.start) return idx
  if (!next && t <= current.end + 0.35) return idx

  return -1
})

function getWordClass(index: number) {
  if (index === activeWordIndex.value) {
    return 'text-primary bg-primary/15'
  }
  if (index <= committedWordIndex.value) {
    return 'text-foreground/90 hover:bg-zinc-200/70 dark:hover:bg-white/10 hover:text-foreground'
  }
  return 'text-muted-foreground/60 hover:bg-zinc-200/70 dark:hover:bg-white/10 hover:text-foreground'
}

function needsLeadingSpace(word: string, index: number): boolean {
  if (index === 0) return false
  return !/^[.,!?;:…»)\]]/.test(word.trim())
}

watch(activeWordIndex, async (newIndex) => {
  if (
      !props.open ||
      activeTab.value !== 'subtitles' ||
      !autoScroll.value ||
      viewMode.value !== 'interactive' ||
      newIndex < 0
  ) {
    return
  }
  await nextTick()
  wordRefs.value[newIndex]?.scrollIntoView({ behavior: 'smooth', block: 'center' })
})

async function loadTrackData(id: number) {
  subtitlesError.value = null
  subtitlesAuthRequired.value = false
  wordRefs.value = []

  if (materialCache.has(id)) {
    currentMaterial.value = materialCache.get(id) ?? null
  } else {
    currentMaterial.value = null
    request<MaterialDetails>(`/rest-api/public/materials/${id}`)
        .then((mat) => {
          materialCache.set(id, mat)
          if (currentAudioId.value === id) currentMaterial.value = mat
        })
        .catch(() => {})
  }

  const cachedSubtitles = subtitlesCache.get(id)
  if (cachedSubtitles) {
    subtitles.value = cachedSubtitles
    return
  }

  subtitles.value = null
  subtitlesLoading.value = true

  try {
    if (!isAuthenticated()) {
      await authStatus()
    }
    if (!isAuthenticated()) {
      subtitlesAuthRequired.value = true
      return
    }

    const data = await request<SubtitleDto>(`/rest-api/user/subtitles/${id}`)
    subtitlesCache.set(id, data)
    if (currentAudioId.value === id) {
      subtitles.value = data
    }
  } catch (error) {
    if (currentAudioId.value === id) {
      subtitlesError.value =
          error instanceof Error ? error.message : 'Субтитры для этого трека пока не готовы'
    }
  } finally {
    if (currentAudioId.value === id) {
      subtitlesLoading.value = false
    }
  }
}

watch(
    [() => props.open, currentAudioId],
    ([open, id]) => {
      if (open && id !== null) {
        void loadTrackData(id)
      }
    },
    { immediate: true },
)

watch(
    [() => props.open, () => isAuthenticated()],
    ([open, authenticated]) => {
      if (open && authenticated && playlists.value.length === 0) {
        void loadPlaylists()
      }
    },
    { immediate: true },
)

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && props.open) {
    emit('close')
  }
}

function handleTouchStart(e: TouchEvent) {
  touchStartY = e.changedTouches[0]?.clientY ?? 0
}

function handleTouchEnd(e: TouchEvent) {
  const deltaY = (e.changedTouches[0]?.clientY ?? 0) - touchStartY
  const scrollTop = subtitlesScrollRef.value?.scrollTop ?? 0
  if (deltaY > 90 && scrollTop <= 0) {
    emit('close')
  }
}

watch(
    () => props.open,
    (open) => {
      document.body.classList.toggle('overflow-hidden', open)
      if (open) {
        window.addEventListener('keydown', handleKeydown)
      } else {
        window.removeEventListener('keydown', handleKeydown)
      }
    },
)

watch(
    () => route.fullPath,
    () => {
      if (props.open) emit('close')
    },
)

onUnmounted(() => {
  document.body.classList.remove('overflow-hidden')
  window.removeEventListener('keydown', handleKeydown)
})

function handleWordClick(word: SubtitleWord) {
  maxTimeInTrack = word.start
  committedWordIndex.value = findWordIndexAtTime(word.start)
  seekAudio(word.start)
  if (!isPlaying.value) {
    playPauseAudio()
  }
}

async function copyFullText() {
  if (!subtitles.value?.fullText) return
  await navigator.clipboard.writeText(subtitles.value.fullText)
  copied.value = true
  setTimeout(() => {
    copied.value = false
  }, 2000)
}
</script>

<template>
  <Transition
      enter-active-class="transition duration-300 ease-out"
      enter-from-class="translate-y-8 opacity-0"
      enter-to-class="translate-y-0 opacity-100"
      leave-active-class="transition duration-200 ease-in"
      leave-from-class="translate-y-0 opacity-100"
      leave-to-class="translate-y-8 opacity-0"
  >
    <div
        v-if="open && currentAudioId !== null"
        class="fixed inset-0 z-50 bg-background flex flex-col overflow-hidden"
        @click.self="emit('close')"
        @touchstart.passive="handleTouchStart"
        @touchend.passive="handleTouchEnd"
    >
      <!-- Фоновая подсветка от обложки -->
      <div
          v-if="currentMaterial?.coverUrl"
          class="pointer-events-none absolute inset-0 overflow-hidden"
          aria-hidden="true"
      >
        <img
            :src="currentMaterial.coverUrl"
            alt=""
            class="size-full object-cover blur-3xl saturate-150 scale-125 opacity-[0.12] dark:opacity-[0.2] transform-gpu"
        />
        <div class="absolute inset-0 bg-gradient-to-b from-background/30 via-background/55 to-background/95" />
      </div>

      <!-- Верхний индикатор / статус -->
      <div
          class="relative z-10 shrink-0 pt-3 pb-1 flex flex-col items-center gap-2"
          @click.self="emit('close')"
      >
        <div
            class="w-10 h-1 rounded-full bg-zinc-400/50 dark:bg-white/25 cursor-pointer hover:bg-zinc-500/70 dark:hover:bg-white/45 transition-colors"
            title="Свернуть"
            @click="emit('close')"
        />
        <Badge
            v-if="currentMaterial && currentMaterial.status !== 'PUBLISHED'"
            :variant="formatStatus(currentMaterial.status).variant"
        >
          {{ formatStatus(currentMaterial.status).label }}
        </Badge>
      </div>

      <!-- Основной контент -->
      <div
          class="relative z-10 w-full max-w-7xl mx-auto flex-1 min-h-0 px-4 sm:px-6 lg:px-8 pt-2 pb-2 grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 overflow-y-auto lg:overflow-hidden"
          @click.self="emit('close')"
      >
        <!-- Левая колонка: обложка, метаданные и плеер -->
        <div
            class="lg:col-span-4 flex flex-col justify-center gap-6 py-2"
            @click.self="emit('close')"
        >
          <div class="space-y-5">
            <div
                class="relative aspect-square w-44 sm:w-56 lg:w-full max-w-[280px] lg:max-w-[320px] mx-auto rounded-3xl bg-muted flex items-center justify-center overflow-hidden shadow-2xl shadow-black/20 dark:shadow-black/60 ring-1 ring-black/5 dark:ring-white/10"
            >
              <template v-if="currentMaterial?.coverUrl">
                <img
                    :src="currentMaterial.coverUrl"
                    alt=""
                    aria-hidden="true"
                    class="absolute inset-0 size-full object-cover scale-150 blur-2xl saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none transform-gpu"
                />
                <img
                    :src="currentMaterial.coverUrl"
                    :alt="currentTitle"
                    class="relative size-full object-cover"
                />
              </template>
              <Mic v-else class="size-16 text-muted-foreground/60" />
            </div>

            <div class="space-y-2 text-center lg:text-left max-w-[280px] lg:max-w-[320px] w-full mx-auto">
              <div
                  v-if="currentMaterial"
                  class="flex items-center justify-center lg:justify-between gap-2 pb-0.5"
              >
                <div class="flex flex-wrap items-center justify-center lg:justify-start gap-1.5 min-w-0">
                  <Badge
                      variant="secondary"
                      class="rounded-full font-normal bg-zinc-200/80 dark:bg-white/10 text-foreground border-0"
                  >
                    {{ currentMaterial.type === 'PODCAST' ? 'Подкаст' : 'Аудиокнига' }}
                  </Badge>
                  <Badge
                      v-if="currentMaterial.categoryName"
                      variant="outline"
                      class="rounded-full font-normal border-zinc-300/80 dark:border-white/15 bg-white/50 dark:bg-transparent truncate max-w-44"
                  >
                    {{ currentMaterial.categoryName }}
                  </Badge>
                </div>

                <DropdownMenu v-if="isAuthenticated()">
                  <DropdownMenuTrigger as-child>
                    <Button
                        variant="ghost"
                        size="icon"
                        class="size-8 rounded-full shrink-0 text-muted-foreground hover:text-foreground hover:bg-zinc-200/70 dark:hover:bg-white/10 cursor-pointer"
                        title="Добавить в плейлист"
                    >
                      <ListPlus class="size-4" />
                    </Button>
                  </DropdownMenuTrigger>

                  <DropdownMenuContent align="end" class="w-52 z-60">
                    <DropdownMenuLabel class="text-xs">Добавить в плейлист</DropdownMenuLabel>
                    <DropdownMenuSeparator />

                    <template v-if="playlists.length > 0">
                      <DropdownMenuItem
                          v-for="playlist in playlists"
                          :key="playlist.id"
                          class="flex items-center justify-between gap-2 cursor-pointer"
                          @click="toggleItem(playlist.id, currentAudioId)"
                      >
                        <span class="truncate">{{ playlist.name }}</span>
                        <Check v-if="hasItem(playlist, currentAudioId)" class="size-4 text-primary shrink-0" />
                      </DropdownMenuItem>
                    </template>

                    <DropdownMenuItem v-else as-child>
                      <RouterLink
                          to="/profile?tab=playlists"
                          class="text-xs text-muted-foreground cursor-pointer"
                      >
                        Создать плейлист
                      </RouterLink>
                    </DropdownMenuItem>
                  </DropdownMenuContent>
                </DropdownMenu>
              </div>

              <div class="text-xl sm:text-2xl font-bold tracking-tight text-foreground line-clamp-2 leading-snug">
                {{ currentMaterial?.title || currentTitle || 'Аудиозапись' }}
              </div>

              <p
                  v-if="currentMaterial?.authorName"
                  class="text-sm text-muted-foreground flex items-center justify-center lg:justify-start gap-1.5"
              >
                <User class="size-3.5 shrink-0" />
                <span class="truncate">{{ currentMaterial.authorName }}</span>
              </p>
            </div>
          </div>

          <!-- Управление воспроизведением -->
          <div class="space-y-4 max-w-[280px] lg:max-w-[320px] w-full mx-auto">
            <div class="space-y-1.5">
              <Slider
                  v-model="progressValue"
                  :max="duration || 100"
                  :step="0.2"
                  :disabled="!duration || loading"
                  class="py-2 cursor-pointer"
              />
              <div class="flex justify-between text-[11px] font-mono tabular-nums text-muted-foreground select-none">
                <span>{{ formatTime(currentTime) }}</span>
                <span>{{ formatTime(duration ?? (currentMaterial?.durationMs ? currentMaterial.durationMs / 1000 : null)) }}</span>
              </div>
            </div>

            <div class="flex items-center justify-center gap-5">
              <Button
                  variant="ghost"
                  size="icon"
                  class="size-10 rounded-full cursor-pointer hover:bg-zinc-200/70 dark:hover:bg-white/10"
                  :disabled="loading || (!hasPrev && (currentTime ?? 0) <= 3)"
                  @click="playPrev"
              >
                <SkipBack class="size-5" />
              </Button>

              <Button
                  size="icon"
                  class="size-14 rounded-full bg-primary text-primary-foreground hover:bg-primary/90 shadow-lg shadow-primary/30 cursor-pointer transition-transform active:scale-95"
                  :disabled="loading"
                  @click="playPauseAudio()"
              >
                <Loader2 v-if="loading" class="size-6 animate-spin" />
                <Pause v-else-if="isPlaying" class="size-6 fill-current" />
                <Play v-else class="size-6 fill-current ml-0.5" />
              </Button>

              <Button
                  variant="ghost"
                  size="icon"
                  class="size-10 rounded-full cursor-pointer hover:bg-zinc-200/70 dark:hover:bg-white/10"
                  :disabled="loading || !hasNext"
                  @click="playNext"
              >
                <SkipForward class="size-5" />
              </Button>
            </div>

            <div class="flex items-center gap-2 pt-1">
              <Button
                  variant="ghost"
                  size="icon"
                  class="size-8 rounded-full shrink-0 cursor-pointer text-muted-foreground hover:text-foreground hover:bg-zinc-200/70 dark:hover:bg-white/10"
                  :title="volume === 0 ? 'Включить звук' : 'Выключить звук'"
                  @click="toggleMute"
              >
                <VolumeX v-if="volume === 0" class="size-4" />
                <Volume2 v-else class="size-4" />
              </Button>
              <Slider v-model="volumeValue" :max="100" :step="1" class="py-2 cursor-pointer" />
            </div>
          </div>
        </div>

        <!-- Правая колонка: вкладки (Субтитры / Описание) -->
        <div
            class="lg:col-span-8 flex flex-col min-h-[360px] lg:min-h-0"
            @click.self="emit('close')"
        >
          <div
              class="shrink-0 pt-1 lg:pt-4 pb-3 px-2 sm:px-6 max-w-2xl w-full mx-auto flex justify-center lg:justify-start"
              @click.self="emit('close')"
          >
            <Tabs v-model="activeTab" class="w-fit">
              <TabsList class="h-10 rounded-full bg-zinc-200/75 dark:bg-white/10 backdrop-blur-sm p-1 border border-zinc-200/70 dark:border-white/10">
                <TabsTrigger
                    value="subtitles"
                    class="h-8 rounded-full px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground gap-1.5 cursor-pointer transition-all data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
                >
                  <Captions class="size-4 shrink-0" />
                  <span>Субтитры</span>
                </TabsTrigger>

                <TabsTrigger
                    value="description"
                    class="h-8 rounded-full px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground gap-1.5 cursor-pointer transition-all data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
                >
                  <FileText class="size-4 shrink-0" />
                  <span>Описание</span>
                </TabsTrigger>
              </TabsList>
            </Tabs>
          </div>

          <!-- Вкладка: Субтитры -->
          <template v-if="activeTab === 'subtitles'">
            <div
                ref="subtitlesScrollRef"
                class="flex-1 overflow-y-auto px-2 sm:px-6 flex flex-col [mask-image:linear-gradient(to_bottom,transparent,black_8%,black_92%,transparent)]"
                @click.self="emit('close')"
            >
              <div class="my-auto py-8 lg:py-14 w-full max-w-2xl mx-auto">
                <div
                    v-if="subtitlesLoading"
                    class="flex items-center justify-center text-muted-foreground gap-2.5 py-12"
                >
                  <Loader2 class="size-5 animate-spin text-primary" />
                  <span>Загрузка субтитров...</span>
                </div>

                <div
                    v-else-if="subtitlesAuthRequired"
                    class="flex flex-col items-center justify-center text-center gap-4 py-12"
                >
                  <div class="size-12 rounded-full bg-zinc-200/70 dark:bg-white/10 flex items-center justify-center">
                    <Lock class="size-5 text-muted-foreground" />
                  </div>
                  <p class="text-base text-muted-foreground max-w-sm">
                    Интерактивная расшифровка доступна авторизованным пользователям.
                  </p>
                  <Button
                      class="rounded-full px-6 bg-primary text-primary-foreground hover:bg-primary/90 cursor-pointer"
                      @click="login"
                  >
                    Войти в аккаунт
                  </Button>
                </div>

                <div
                    v-else-if="subtitlesError"
                    class="flex flex-col items-center justify-center text-center gap-2 py-12"
                >
                  <div class="size-12 rounded-full bg-zinc-200/70 dark:bg-white/10 flex items-center justify-center mb-1">
                    <Captions class="size-5 text-muted-foreground" />
                  </div>
                  <p class="text-base font-medium text-foreground">Субтитры недоступны</p>
                  <p class="text-sm text-muted-foreground max-w-sm">{{ subtitlesError }}</p>
                </div>

                <div
                    v-else-if="subtitles && !subtitles.words?.length && !subtitles.fullText?.trim()"
                    class="flex flex-col items-center justify-center text-center gap-3 py-12"
                >
                  <div class="size-12 rounded-full bg-zinc-200/70 dark:bg-white/10 flex items-center justify-center">
                    <Captions class="size-5 text-muted-foreground" />
                  </div>
                  <p class="text-base font-medium text-foreground">Текст расшифровки пуст</p>
                  <Button
                      v-if="currentMaterial?.description?.trim()"
                      variant="outline"
                      size="sm"
                      class="mt-1 rounded-full border-zinc-200/80 dark:border-white/15 bg-white/75 dark:bg-white/5 cursor-pointer"
                      @click="activeTab = 'description'"
                  >
                    Открыть описание
                  </Button>
                </div>

                <template v-else-if="subtitles">
                  <p
                      v-if="viewMode === 'interactive' && subtitles.words?.length"
                      class="text-left font-medium text-xl sm:text-2xl md:text-[26px] leading-[1.7] tracking-tight select-none"
                  >
                    <template v-for="(item, index) in subtitles.words" :key="`${index}-${item.start}`">
                      <span v-if="needsLeadingSpace(item.word, index)">{{ ' ' }}</span>
                      <span
                          :ref="
                          (el) => {
                            if (el) wordRefs[index] = el as HTMLElement
                          }
                        "
                          class="px-1 py-0.5 -mx-0.5 rounded-md cursor-pointer transition-colors duration-75"
                          :class="getWordClass(index)"
                          :title="formatTime(item.start)"
                          @click="handleWordClick(item)"
                      >{{ item.word.trim() }}</span>
                    </template>
                  </p>

                  <div
                      v-else
                      class="text-left whitespace-pre-wrap text-base sm:text-lg leading-relaxed text-foreground/90"
                  >
                    {{ subtitles.fullText }}
                  </div>
                </template>
              </div>
            </div>

            <!-- Панель управления субтитрами -->
            <div
                v-if="subtitles && (subtitles.words?.length || subtitles.fullText?.trim())"
                class="shrink-0 pt-2 pb-2 px-2 sm:px-6 flex flex-wrap items-center justify-center lg:justify-start gap-2 max-w-2xl w-full mx-auto"
            >
              <Button
                  v-if="subtitles.words?.length && viewMode === 'interactive'"
                  variant="outline"
                  size="sm"
                  class="h-8 rounded-full text-xs cursor-pointer transition-colors"
                  :class="autoScroll
                  ? 'border-primary/40 bg-primary/10 text-primary hover:bg-primary/15'
                  : 'border-zinc-200/80 dark:border-white/15 bg-white/75 dark:bg-white/5 backdrop-blur-sm text-zinc-700 dark:text-muted-foreground hover:text-foreground'"
                  @click="autoScroll = !autoScroll"
              >
                Автопрокрутка
              </Button>

              <Button
                  v-if="subtitles.words?.length && subtitles.fullText?.trim()"
                  variant="outline"
                  size="sm"
                  class="h-8 rounded-full text-xs gap-1.5 border-zinc-200/80 dark:border-white/15 bg-white/75 dark:bg-white/5 backdrop-blur-sm text-zinc-700 dark:text-muted-foreground hover:text-foreground cursor-pointer"
                  @click="viewMode = viewMode === 'interactive' ? 'plain' : 'interactive'"
              >
                <AlignLeft class="size-3.5" />
                <span>{{ viewMode === 'interactive' ? 'Сплошной текст' : 'По словам' }}</span>
              </Button>

              <Button
                  v-if="subtitles.fullText?.trim()"
                  variant="outline"
                  size="sm"
                  class="h-8 rounded-full text-xs gap-1.5 border-zinc-200/80 dark:border-white/15 bg-white/75 dark:bg-white/5 backdrop-blur-sm text-zinc-700 dark:text-muted-foreground hover:text-foreground cursor-pointer"
                  @click="copyFullText"
              >
                <Check v-if="copied" class="size-3.5 text-emerald-600 dark:text-emerald-400" />
                <Copy v-else class="size-3.5" />
                <span>{{ copied ? 'Скопировано' : 'Копировать' }}</span>
              </Button>
            </div>
          </template>

          <!-- Вкладка: Описание -->
          <div
              v-else
              class="flex-1 overflow-y-auto px-2 sm:px-6 flex flex-col [mask-image:linear-gradient(to_bottom,transparent,black_4%,black_96%,transparent)]"
              @click.self="emit('close')"
          >
            <div class="w-full max-w-2xl mx-auto py-6 lg:py-10 space-y-6">
              <div
                  v-if="currentMaterial"
                  class="flex flex-wrap items-center gap-x-5 gap-y-2 pb-5 border-b border-zinc-200/80 dark:border-white/10 text-xs sm:text-sm text-muted-foreground"
              >
                <span v-if="currentMaterial.authorName" class="inline-flex items-center gap-1.5">
                  <User class="size-4 opacity-75 shrink-0" />
                  <span class="text-foreground font-medium">{{ currentMaterial.authorName }}</span>
                </span>

                <span v-if="currentMaterial.categoryName" class="inline-flex items-center gap-1.5">
                  <Tag class="size-4 opacity-75 shrink-0" />
                  <span>{{ currentMaterial.categoryName }}</span>
                </span>

                <span
                    v-if="duration !== null || currentMaterial.durationMs"
                    class="inline-flex items-center gap-1.5 font-mono tabular-nums"
                >
                  <Clock class="size-4 opacity-75 shrink-0" />
                  <span>{{ formatTime(duration ?? (currentMaterial.durationMs ? currentMaterial.durationMs / 1000 : null)) }}</span>
                </span>
              </div>

              <div v-if="!currentMaterial" class="flex items-center justify-center text-muted-foreground gap-2.5 py-12">
                <Loader2 class="size-5 animate-spin text-primary" />
                <span>Загрузка описания...</span>
              </div>

              <div
                  v-else-if="currentMaterial.description?.trim()"
                  class="whitespace-pre-line text-left text-base sm:text-[17px] leading-relaxed text-foreground/90"
              >
                {{ currentMaterial.description.trim() }}
              </div>

              <div
                  v-else
                  class="flex flex-col items-center justify-center text-center gap-2 py-12"
              >
                <div class="size-12 rounded-full bg-zinc-200/70 dark:bg-white/10 flex items-center justify-center mb-1">
                  <FileText class="size-5 text-muted-foreground" />
                </div>
                <p class="text-base font-medium text-foreground">Описания пока нет</p>
                <p class="text-sm text-muted-foreground max-w-sm">
                  Автор не добавил описание для этой записи.
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Нижняя кнопка сворачивания -->
      <div
          class="relative z-10 shrink-0 pb-6 pt-2 flex justify-center"
          @click.self="emit('close')"
      >
        <Button
            variant="secondary"
            size="sm"
            class="rounded-full px-5 gap-1.5 border border-zinc-200/80 dark:border-white/10 bg-white/80 dark:bg-white/10 hover:bg-white dark:hover:bg-white/15 backdrop-blur-sm shadow-sm text-foreground cursor-pointer"
            @click="emit('close')"
        >
          <ChevronDown class="size-4" />
          <span>Свернуть</span>
        </Button>
      </div>
    </div>
  </Transition>
</template>