<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { request } from '../composables/api'
import { audioService } from '../composables/audioService'
import { authService } from '../composables/authService'
import {
  type MaterialDetails,
  type SubtitleDto,
  type SubtitleWord,
  formatStatus,
} from '../types/material'

import {
  AlignLeft,
  Check,
  ChevronDown,
  Copy,
  Loader2,
  Mic,
  Pause,
  Play,
  SkipBack,
  SkipForward,
  User,
  Volume2,
  VolumeX,
} from '@lucide/vue'

import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Slider } from '@/components/ui/slider'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: [] }>()

const route = useRoute()
const { login, isAuthenticated, authStatus } = authService()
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
    return 'text-foreground/90 hover:bg-muted/70 hover:text-foreground'
  }
  return 'text-muted-foreground/55 hover:bg-muted/70 hover:text-foreground'
}

function needsLeadingSpace(word: string, index: number): boolean {
  if (index === 0) return false
  return !/^[.,!?;:…»)\]]/.test(word.trim())
}

watch(activeWordIndex, async (newIndex) => {
  if (!props.open || !autoScroll.value || viewMode.value !== 'interactive' || newIndex < 0) {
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
    { immediate: true }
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
    }
)

watch(
    () => route.fullPath,
    () => {
      if (props.open) emit('close')
    }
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
      <!-- Лёгкая фоновая подсветка от обложки -->
      <div
          v-if="currentMaterial?.coverUrl"
          class="pointer-events-none absolute inset-0 overflow-hidden opacity-10"
      >
        <img
            :src="currentMaterial.coverUrl"
            alt=""
            class="w-full h-full object-cover blur-3xl scale-125"
        />
      </div>

      <!-- Компактный верхний индикатор / статус -->
      <div
          class="relative z-10 shrink-0 pt-3 pb-1 flex flex-col items-center gap-2"
          @click.self="emit('close')"
      >
        <div
            class="w-10 h-1 rounded-full bg-muted-foreground/25 cursor-pointer hover:bg-muted-foreground/45 transition-colors"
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
          class="relative z-10 container mx-auto max-w-6xl flex-1 min-h-0 px-4 sm:px-8 pt-2 pb-2 grid grid-cols-1 lg:grid-cols-12 gap-8 lg:gap-12 overflow-y-auto lg:overflow-hidden"
          @click.self="emit('close')"
      >
        <!-- Левая колонка: обложка, метаданные и плеер -->
        <div
            class="lg:col-span-4 flex flex-col justify-center gap-6 py-2"
            @click.self="emit('close')"
        >
          <div class="space-y-5">
            <div
                class="aspect-square w-44 sm:w-56 lg:w-full max-w-[280px] mx-auto rounded-3xl bg-muted/60 flex items-center justify-center overflow-hidden shadow-xl ring-1 ring-border/60"
            >
              <img
                  v-if="currentMaterial?.coverUrl"
                  :src="currentMaterial.coverUrl"
                  :alt="currentTitle"
                  class="w-full h-full object-cover"
              />
              <Mic v-else class="size-16 text-muted-foreground/60" />
            </div>

            <div class="space-y-1.5 text-center lg:text-left max-w-[280px] mx-auto">
              <div
                  v-if="currentMaterial"
                  class="flex flex-wrap items-center justify-center lg:justify-start gap-1.5 pb-1"
              >
                <Badge variant="secondary" class="font-normal">
                  {{ currentMaterial.type === 'PODCAST' ? 'Подкаст' : 'Аудиокнига' }}
                </Badge>
                <Badge v-if="currentMaterial.categoryName" variant="outline" class="font-normal">
                  {{ currentMaterial.categoryName }}
                </Badge>
              </div>

              <div class="text-xl sm:text-2xl font-bold tracking-tight text-foreground line-clamp-2">
                {{ currentMaterial?.title || currentTitle || 'Аудиозапись' }}
              </div>

              <p
                  v-if="currentMaterial?.authorName"
                  class="text-sm text-muted-foreground flex items-center justify-center lg:justify-start gap-1.5"
              >
                <User class="size-3.5" />
                <span>{{ currentMaterial.authorName }}</span>
              </p>

              <p
                  v-if="currentMaterial?.description"
                  class="text-xs text-muted-foreground line-clamp-3 pt-1 leading-relaxed"
              >
                {{ currentMaterial.description }}
              </p>
            </div>
          </div>

          <!-- Управление воспроизведением -->
          <div class="space-y-4 max-w-[280px] w-full mx-auto">
            <div class="space-y-0.5">
              <Slider
                  v-model="progressValue"
                  :max="duration || 100"
                  :step="0.2"
                  :disabled="!duration || loading"
                  class="py-2.5 cursor-pointer"
              />
              <div class="flex justify-between text-[11px] font-mono text-muted-foreground select-none">
                <span>{{ formatTime(currentTime) }}</span>
                <span>{{ formatTime(duration) }}</span>
              </div>
            </div>

            <div class="flex items-center justify-center gap-5">
              <Button
                  variant="ghost"
                  size="icon"
                  class="size-10 rounded-full cursor-pointer"
                  :disabled="loading || (!hasPrev && (currentTime ?? 0) <= 3)"
                  @click="playPrev"
              >
                <SkipBack class="size-5" />
              </Button>

              <Button
                  size="icon"
                  class="size-14 rounded-full shadow-lg cursor-pointer transition-transform active:scale-95"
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
                  class="size-10 rounded-full cursor-pointer"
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
                  class="size-8 rounded-full shrink-0 cursor-pointer text-muted-foreground hover:text-foreground"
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

        <!-- Правая колонка: субтитры и панель кнопок -->
        <div
            class="lg:col-span-8 flex flex-col min-h-[340px] lg:min-h-0"
            @click.self="emit('close')"
        >
          <!-- Область текста -->
          <div
              ref="subtitlesScrollRef"
              class="flex-1 overflow-y-auto px-2 sm:px-6 flex flex-col [mask-image:linear-gradient(to_bottom,transparent,black_8%,black_92%,transparent)]"
              @click.self="emit('close')"
          >
            <div class="my-auto py-10 lg:py-16 w-full max-w-2xl mx-auto">
              <div
                  v-if="subtitlesLoading"
                  class="flex items-center justify-center text-muted-foreground gap-2.5 py-12"
              >
                <Loader2 class="size-5 animate-spin" />
                <span>Загрузка субтитров...</span>
              </div>

              <div
                  v-else-if="subtitlesAuthRequired"
                  class="flex flex-col items-center justify-center text-center gap-4 py-12"
              >
                <p class="text-base text-muted-foreground max-w-sm">
                  Интерактивная расшифровка доступна авторизованным пользователям.
                </p>
                <Button class="rounded-full px-6 cursor-pointer" @click="login">
                  Войти в аккаунт
                </Button>
              </div>

              <div
                  v-else-if="subtitlesError"
                  class="flex items-center justify-center text-center text-base text-muted-foreground py-12"
              >
                {{ subtitlesError }}
              </div>

              <template v-else-if="subtitles">
                <!-- Интерактивный режим -->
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

                <!-- Сплошной текст -->
                <div
                    v-else
                    class="text-left whitespace-pre-wrap text-base sm:text-lg leading-relaxed text-foreground/90"
                >
                  {{ subtitles.fullText || 'Текст расшифровки пуст.' }}
                </div>
              </template>
            </div>
          </div>

          <!-- Панель управления субтитрами -->
          <div
              v-if="subtitles"
              class="shrink-0 pt-2 pb-2 px-2 sm:px-6 flex flex-wrap items-center justify-center lg:justify-start gap-2 max-w-2xl w-full mx-auto"
          >
            <Button
                v-if="viewMode === 'interactive'"
                variant="outline"
                size="sm"
                class="h-8 rounded-full text-xs cursor-pointer"
                :class="autoScroll ? 'border-primary/40 bg-primary/10 text-primary hover:bg-primary/15' : 'text-muted-foreground'"
                @click="autoScroll = !autoScroll"
            >
              Автопрокрутка
            </Button>

            <Button
                variant="outline"
                size="sm"
                class="h-8 rounded-full text-xs gap-1.5 text-muted-foreground hover:text-foreground cursor-pointer"
                @click="viewMode = viewMode === 'interactive' ? 'plain' : 'interactive'"
            >
              <AlignLeft class="size-3.5" />
              <span>{{ viewMode === 'interactive' ? 'Сплошной текст' : 'По словам' }}</span>
            </Button>

            <Button
                variant="outline"
                size="sm"
                class="h-8 rounded-full text-xs gap-1.5 text-muted-foreground hover:text-foreground cursor-pointer"
                @click="copyFullText"
            >
              <Check v-if="copied" class="size-3.5 text-green-600" />
              <Copy v-else class="size-3.5" />
              <span>{{ copied ? 'Скопировано' : 'Копировать' }}</span>
            </Button>
          </div>
        </div>
      </div>

      <!-- Нижняя кнопка сворачивания (в зоне расположения мини-плеера) -->
      <div
          class="relative z-10 shrink-0 pb-6 pt-2 flex justify-center"
          @click.self="emit('close')"
      >
        <Button
            variant="secondary"
            size="sm"
            class="rounded-full px-5 gap-1.5 shadow-sm text-muted-foreground hover:text-foreground cursor-pointer"
            @click="emit('close')"
        >
          <ChevronDown class="size-4" />
          <span>Свернуть</span>
        </Button>
      </div>
    </div>
  </Transition>
</template>