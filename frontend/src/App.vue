<script setup lang="ts">
import {
  Play,
  Pause,
  Search,
  LogOut,
  Loader2,
  ShieldCheck,
  LayoutDashboard,
  SkipBack,
  SkipForward,
  ChevronUp,
  Volume2,
  VolumeX,
} from "@lucide/vue"

import { RouterView, RouterLink } from 'vue-router'
import { computed, onMounted, ref } from "vue"
import { authService } from "./composables/authService"
import { audioService } from "./composables/audioService"
import { playlistService } from "./composables/playlistService"
import NowPlayingOverlay from "./components/NowPlayingOverlay.vue"

import { Slider } from "@/components/ui/slider"
import { Input } from "@/components/ui/input"
import { Button } from "@/components/ui/button"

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
  seekAudio,
  setVolume,
  toggleMute,
  pauseAudio,
  flushProgress,
} = audioService()
const { clearPlaylists } = playlistService()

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
  logout()
}

onMounted(() => {
  authStatus()
})
</script>

<template>
  <div class="min-h-screen flex flex-col bg-background text-foreground">
    <header class="sticky top-0 z-40 w-full border-b bg-background">
      <div class="container flex h-16 items-center justify-between gap-4 px-4 sm:px-8 mx-auto max-w-7xl">
        <div>
          <RouterLink to="/" class="flex items-center gap-2 font-bold text-2xl tracking-tight transition-opacity hover:opacity-90">
            <span>Smartcast</span>
          </RouterLink>
        </div>

        <div class="relative w-full max-w-xs hidden md:block">
          <Search class="absolute left-3 top-1/2 -translate-y-1/2 size-4 text-muted-foreground" />
          <Input type="search" placeholder="Поиск..." class="pl-9 h-9 w-full bg-muted/40 rounded-full"/>
        </div>

        <nav class="flex items-center gap-6 text-sm font-medium">
          <RouterLink to="/" class="text-muted-foreground transition-colors hover:text-foreground" active-class="!text-foreground font-semibold">
            Главная
          </RouterLink>

          <RouterLink v-if="isModerator()" to="/moderation" class="text-muted-foreground transition-colors hover:text-foreground flex items-center gap-1.5" active-class="!text-foreground font-semibold">
            <ShieldCheck class="size-4 text-primary" />
            <span>Модерация</span>
          </RouterLink>

          <RouterLink v-if="isAdmin()" to="/admin" class="text-muted-foreground transition-colors hover:text-foreground flex items-center gap-1.5" active-class="!text-foreground font-semibold">
            <LayoutDashboard class="size-4 text-primary" />
            <span>Админка</span>
          </RouterLink>

          <RouterLink v-if="isAuthenticated()" to="/profile" class="text-muted-foreground transition-colors hover:text-foreground" active-class="!text-foreground font-semibold">
            Профиль
          </RouterLink>
        </nav>

        <div class="flex items-center gap-2">
          <template v-if="!isAuthenticated()">
            <Button variant="ghost" size="sm" @click="login" class="cursor-pointer">
              Войти
            </Button>
            <Button size="sm" @click="registration" class="cursor-pointer">
              Регистрация
            </Button>
          </template>

          <Button v-else variant="outline" size="sm" class="gap-1.5 cursor-pointer" @click="handleLogout">
            <LogOut class="size-4" />
            <span class="hidden sm:inline">Выйти</span>
          </Button>
        </div>
      </div>
    </header>

    <main class="flex-1" :class="{ 'pb-28': currentAudioId !== null }">
      <RouterView />
    </main>

    <aside
        v-if="currentAudioId !== null"
        class="fixed bottom-6 inset-x-4 mx-auto max-w-3xl z-40 flex items-center gap-3 sm:gap-4 px-4 sm:px-6 py-2.5 rounded-full border bg-card/90 backdrop-blur shadow-lg cursor-pointer hover:border-primary/40 transition-colors"
        @click="isPlayerExpanded = true"
    >
      <div class="flex items-center gap-1 shrink-0" @click.stop>
        <Button
            variant="ghost"
            size="icon"
            class="size-8 rounded-full cursor-pointer"
            :disabled="loading || (!hasPrev && (currentTime ?? 0) <= 3)"
            @click="playPrev"
        >
          <SkipBack class="size-4" />
        </Button>

        <Button
            size="icon"
            class="size-10 rounded-full shrink-0 shadow-md cursor-pointer"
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