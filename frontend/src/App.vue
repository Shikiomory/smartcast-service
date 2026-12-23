<script setup lang="ts">
import {
  Play,
  Pause,
  LogOut,
  Loader2,
  ShieldCheck,
  LayoutDashboard,
  SkipBack,
  SkipForward,
  ChevronUp,
  Volume2,
  VolumeX,
  Sun,
  Moon,
} from "@lucide/vue"

import { RouterView, RouterLink, useRoute } from 'vue-router'
import { computed, onMounted, ref } from "vue"
import { useColorMode } from "@vueuse/core"
import { authService } from "./composables/authService"
import { audioService } from "./composables/audioService"
import { playlistService } from "./composables/playlistService"
import { historyService } from "./composables/historyService"
import NowPlayingOverlay from "./components/NowPlayingOverlay.vue"
import SearchDropdown from "./components/SearchDropDown.vue"

import logoLight from "./assets/logo-light.svg"
import logoDark from "./assets/logo-dark.svg"

import { Slider } from "@/components/ui/slider"
import { Button } from "@/components/ui/button"

const route = useRoute()
const colorMode = useColorMode()

function toggleTheme() {
  colorMode.value = colorMode.value === 'dark' ? 'light' : 'dark'
}

function navLinkClass(path: string, exact = false) {
  const active = exact
      ? route.path === path
      : route.path === path || route.path.startsWith(`${path}/`)

  return active
      ? 'bg-secondary text-foreground font-medium'
      : 'text-muted-foreground hover:text-foreground hover:bg-secondary/60'
}

const { login, registration, logout, isAuthenticated, authStatus, isModerator, isAdmin } = authService()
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
  formatTime,
  playPauseAudio,
  pauseAudio,
  seekAudio,
  setVolume,
  toggleMute,
} = audioService()
const { clearPlaylists } = playlistService()
const { flushProgress, clearHistory } = historyService()

const isPlayerExpanded = ref(false)

const progressValue = computed({
  get() {
    return [currentTime.value ?? 0]
  },
  set(value: number[]) {
    if (value && value[0] !== undefined) {
      seekAudio(value[0])
    }
  }
})

const volumeValue = computed({
  get() {
    return [Math.round(volume.value * 100)]
  },
  set(value: number[]) {
    if (value && value[0] !== undefined) {
      setVolume(value[0] / 100)
    }
  }
})

async function handleLogout() {
  isPlayerExpanded.value = false
  pauseAudio()
  await flushProgress()
  clearPlaylists()
  clearHistory()
  logout()
}

onMounted(() => {
  authStatus()
})
</script>

<template>
  <div class="min-h-screen flex flex-col bg-background text-foreground">
    <header class="sticky top-0 z-40 w-full border-b bg-background">
      <div class="flex h-16 sm:h-20 items-center justify-between gap-4 sm:gap-6 px-4 sm:px-6 lg:px-8 mx-auto max-w-[1536px]">
        <RouterLink
            to="/"
            class="flex items-center shrink-0 transition-opacity hover:opacity-90"
            aria-label="Smartcast — на главную"
        >
          <img
              :src="logoLight"
              alt="Smartcast"
              class="h-12 sm:h-20 w-auto block dark:hidden select-none"
          />
          <img
              :src="logoDark"
              alt="Smartcast"
              class="h-12 sm:h-20 w-auto hidden dark:block select-none"
          />
        </RouterLink>

        <div class="flex-1 max-w-lg">
          <SearchDropdown />
        </div>

        <div class="flex items-center gap-3 lg:gap-5 shrink-0">
          <nav class="flex items-center gap-1 text-sm sm:text-[15px]">
            <RouterLink
                to="/"
                class="px-3 py-2 rounded-lg transition-colors whitespace-nowrap"
                :class="navLinkClass('/', true)"
            >
              Главная
            </RouterLink>

            <RouterLink
                v-if="isModerator()"
                to="/moderation"
                class="px-3 py-2 rounded-lg transition-colors flex items-center gap-1.5 whitespace-nowrap"
                :class="navLinkClass('/moderation')"
            >
              <ShieldCheck class="size-4 text-primary shrink-0" />
              <span>Модерация</span>
            </RouterLink>

            <RouterLink
                v-if="isAdmin()"
                to="/admin"
                class="px-3 py-2 rounded-lg transition-colors flex items-center gap-1.5 whitespace-nowrap"
                :class="navLinkClass('/admin')"
            >
              <LayoutDashboard class="size-4 text-primary shrink-0" />
              <span>Админка</span>
            </RouterLink>

            <RouterLink
                v-if="isAuthenticated()"
                to="/profile"
                class="px-3 py-2 rounded-lg transition-colors whitespace-nowrap"
                :class="navLinkClass('/profile')"
            >
              Профиль
            </RouterLink>
          </nav>

          <div class="flex items-center gap-2 shrink-0 pl-3 border-l border-border/60">
            <Button
                variant="ghost"
                size="icon"
                class="size-10 rounded-full shrink-0 cursor-pointer text-muted-foreground hover:text-foreground"
                title="Переключить тему"
                aria-label="Переключить тему"
                @click="toggleTheme"
            >
              <Sun class="size-[18px] hidden dark:block" />
              <Moon class="size-[18px] block dark:hidden" />
            </Button>

            <template v-if="!isAuthenticated()">
              <Button variant="ghost" @click="login" class="cursor-pointer">
                Войти
              </Button>
              <Button @click="registration" class="cursor-pointer">
                Регистрация
              </Button>
            </template>

            <Button v-else variant="outline" class="gap-1.5 cursor-pointer" @click="handleLogout">
              <LogOut class="size-4" />
              <span class="hidden sm:inline">Выйти</span>
            </Button>
          </div>
        </div>
      </div>
    </header>

    <main class="flex-1 bg-zinc-50 dark:bg-zinc-900/50" :class="{ 'pb-28': currentAudioId !== null }">
      <RouterView />
    </main>

    <aside
        v-if="currentAudioId !== null"
        class="fixed bottom-6 inset-x-4 mx-auto max-w-3xl z-40 flex items-center gap-3 sm:gap-4 px-4 sm:px-6 py-2.5 rounded-full border border-border/80 bg-card/85 backdrop-blur-md shadow-xl shadow-black/5 dark:shadow-black/40 cursor-pointer hover:border-primary/50 transition-colors"
        @click="isPlayerExpanded = true"
    >
      <div class="flex items-center gap-1 shrink-0" @click.stop>
        <Button
            variant="ghost"
            size="icon"
            class="size-8 rounded-full cursor-pointer"
            title="Предыдущий трек"
            :disabled="loading || (!hasPrev && (currentTime ?? 0) <= 3)"
            @click="playPrev"
        >
          <SkipBack class="size-4" />
        </Button>

        <Button
            size="icon"
            class="size-10 rounded-full shrink-0 shadow-md shadow-primary/25 cursor-pointer"
            :title="isPlaying ? 'Пауза' : 'Воспроизвести'"
            :disabled="loading"
            @click="playPauseAudio()"
        >
          <Loader2 v-if="loading" class="size-4 animate-spin" />
          <Pause v-else-if="isPlaying" class="size-4 fill-current" />
          <Play v-else class="size-4 fill-current ml-0.5" />
        </Button>

        <Button
            variant="ghost"
            size="icon"
            class="size-8 rounded-full cursor-pointer"
            title="Следующий трек"
            :disabled="loading || !hasNext"
            @click="playNext"
        >
          <SkipForward class="size-4" />
        </Button>
      </div>

      <div class="flex-1 min-w-0 flex flex-col gap-0.5">
        <div class="flex items-center justify-between text-xs gap-2">
          <span class="font-medium truncate max-w-xs sm:max-w-md text-foreground">
            {{ currentTitle || 'Аудиозапись' }}
          </span>
          <div class="flex items-center gap-1 text-xs font-mono text-muted-foreground shrink-0 select-none">
            <span>{{ formatTime(currentTime) }}</span>
            <span class="opacity-40">/</span>
            <span>{{ formatTime(duration) }}</span>
          </div>
        </div>

        <div class="-mx-1 px-1" @click.stop @pointerdown.stop>
          <Slider
              v-model="progressValue"
              :max="duration || 100"
              :step="0.5"
              :disabled="!duration || loading"
              class="w-full py-2.5 -my-1.5 cursor-pointer"
          />
        </div>
      </div>

      <div
          class="hidden sm:flex items-center gap-1.5 w-28 shrink-0"
          @click.stop
          @pointerdown.stop
      >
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

        <Slider
            v-model="volumeValue"
            :max="100"
            :step="1"
            class="flex-1 py-2.5 -my-1.5 cursor-pointer"
        />
      </div>

      <Button
          variant="ghost"
          size="icon"
          class="size-8 rounded-full shrink-0 cursor-pointer text-muted-foreground hover:text-foreground"
          title="Открыть субтитры"
          @click.stop="isPlayerExpanded = true"
      >
        <ChevronUp class="size-4" />
      </Button>
    </aside>

    <NowPlayingOverlay :open="isPlayerExpanded" @close="isPlayerExpanded = false" />
  </div>
</template>