<script setup lang="ts">

import { FileAudio, Play, Pause, AlertCircle, Inbox, Loader2, ListPlus, Check } from "@lucide/vue";
import { onMounted, ref, watch } from "vue";
import { RouterLink } from "vue-router";
import PublicPlaylists from "./PublicPlaylists.vue";
import { audioService } from "../composables/audioService.ts";
import { authService } from "../composables/authService";
import { playlistService } from "../composables/playlistService";
import { Card, CardDescription, CardFooter, CardHeader, CardTitle } from "@/components/ui/card";
import { Button } from "@/components/ui/button"
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert"
import { Badge } from "@/components/ui/badge"
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuLabel,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from "@/components/ui/dropdown-menu"
const { playPauseAudio, formatTime, currentAudioId, loading: audioLoading, isPlaying } = audioService();
const { isAuthenticated } = authService();
const { playlists, loadPlaylists, hasItem, toggleItem } = playlistService();
import { request } from "../composables/api"
import type { Material } from "../types/material"

// interface Card {
//   id: number
//   title: string
//   author: string
//   duration: string
// }
//
//
// const cards = ref<Card[]>([
//   { id: 1, title: 'Инквизитор Эйзенхорн - лучший цикл книг по Вархаммер 40.000', author: 'Практическая светлая магия', duration: '11:35'},
//   { id: 2, title: 'Всё о Java: экосистема, популярные фреймворки, системы сборки, JDK, JVM и будущее языка', author: 'Люди и код', duration: '1:13:34'},
//   { id: 3, title: 'Михаил Ершлов. Зачем пивовару нюхать скунса? [18+]', author: 'Два пива, пжлст!', duration: '1:09:40'},
//   { id: 4, title: 'Как учат английский по методам спецслужб? Секретный выпуск из архивов!', author: 'Без языка', duration: '25:49'},
// ])

const materials = ref<Material[]>([])
const loading = ref<boolean>(false)
const errorMessage = ref<string | null>(null)

async function loadMaterials() {
  loading.value = true
  try {
    materials.value = await request<Material[]>("/rest-api/public/materials");
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : "Не удалось загрузить материалы";
    console.log(errorMessage.value);
  } finally {
    loading.value = false
  }
}

function handleCardClick(materialId: number) {
  playPauseAudio(materialId)
}

watch(
    () => isAuthenticated(),
    (authenticated) => {
      if (authenticated && playlists.value.length === 0) {
        loadPlaylists()
      }
    },
    { immediate: true }
)

onMounted(() => {
  loadMaterials();
})

</script>

<template>
  <div class="w-full max-w-7xl mx-auto p-6 md:p-8 space-y-8">
    <PublicPlaylists />

    <Alert v-if="errorMessage" variant="destructive" class="flex items-center justify-between gap-4">
      <div class="flex items-start gap-2.5">
        <AlertCircle class="size-4 mt-0.5 shrink-0" />
        <div>
          <AlertTitle>Ошибка при загрузке каталога</AlertTitle>
          <AlertDescription>{{ errorMessage }}</AlertDescription>
        </div>
      </div>

      <Button variant="outline" size="sm" class="border-destructive/40 hover:bg-destructive/10 shrink-0 cursor-pointer" @click="loadMaterials">
        Повторить
      </Button>
    </Alert>

    <div v-else-if="loading" class="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-6">
      <div v-for="i in 8" :key="i" class="flex flex-col space-y-3 animate-pulse">
        <div class="aspect-square w-full rounded-lg bg-muted" />
        <div class="h-4 w-3/4 rounded bg-muted" />
        <div class="h-3 w-1/2 rounded bg-muted" />
      </div>
    </div>

    <div v-else-if="!materials.length" class="flex flex-col items-center justify-center rounded-2xl border border-dashed p-12 text-center">
      <Inbox class="size-10 text-muted-foreground mb-3" />
      <h3 class="text-base font-semibold">Каталог пока пуст</h3>
      <p class="text-sm text-muted-foreground mt-1">Опубликованные записи появятся здесь после модерации.</p>
    </div>

    <div v-else class="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-6">
      <Card v-for="item in materials" :key="item.id" class="cursor-pointer overflow-hidden rounded-lg group flex flex-col transition-colors duration-200 border hover:border-primary hover:bg-accent/30" @click="handleCardClick(item.id)">
        <div class="relative aspect-square w-full bg-muted flex items-center justify-center overflow-hidden border-b ">
          <img v-if="item.coverUrl" :src="item.coverUrl" :alt="item.title" class="size-full object-cover transition-transform duration-300 group-hover:scale-105"/>
          <FileAudio v-else class="size-12 text-muted-foreground transition-transform duration-300 group-hover:scale-105" />

          <div v-if="isAuthenticated()" class="absolute top-2.5 left-2.5 z-10" @click.stop>
            <DropdownMenu>
              <DropdownMenuTrigger as-child>
                <Button
                    variant="secondary"
                    size="icon"
                    class="size-7 rounded-full bg-background/80 backdrop-blur shadow-sm hover:bg-background cursor-pointer"
                    title="Добавить в плейлист"
                    @click.stop
                >
                  <ListPlus class="size-3.5" />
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

          <Badge variant="secondary" class="absolute top-2.5 right-2.5 z-10 text-[10px] px-1.5 py-0 bg-background/80 backdrop-blur shadow-sm pointer-events-none">
            {{ item.categoryName }}
          </Badge>

          <div class="absolute inset-0 bg-black/40 flex items-center justify-center transition-opacity duration-200"
               :class="currentAudioId === item.id ? 'opacity-100' : 'opacity-0 group-hover:opacity-100'">
            <Loader2 v-if="audioLoading && currentAudioId === item.id" class="size-6 animate-spin"/>
            <Pause v-else-if="isPlaying && currentAudioId === item.id" class="size-6 fill-current"/>
            <Play v-else class="size-6 fill-current ml-0.5" />
          </div>
        </div>

        <CardHeader class="p-4 pb-2 space-y-1 flex-1">
          <CardTitle class="text-base leading-snug line-clamp-2 group-hover:text-primary transition-colors"> {{ item.title }}</CardTitle>
          <CardDescription> {{ item.authorName }}</CardDescription>
        </CardHeader>
        <CardFooter class="p-4 pt-0 text-xs text-muted-foreground flex items-center gap-1.5">
          <time class="font-mono"> {{ formatTime(item.durationMs ? item.durationMs / 1000 : null) }}</time>
        </CardFooter>
      </Card>
    </div>
  </div>
</template>