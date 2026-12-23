<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { Client } from '@stomp/stompjs'
import {
  AlertCircle,
  BookOpen,
  Clock,
  EllipsisVertical,
  Pencil,
  Trash2,
  FileAudio,
  Loader2,
  Mic,
  Pause,
  Play,
  Plus,
  RotateCw,
} from '@lucide/vue'

import { audioService } from '../../composables/audioService'
import { request, ApiError } from '../../composables/api'
import { type MaterialDetails, type PageResponse, formatStatus, canEditMaterial, canDeleteMaterial } from '../../types/material'

import MaterialTags from '../cards/MaterialTags.vue'
import {
  DropdownMenu, DropdownMenuContent, DropdownMenuItem,
  DropdownMenuSeparator, DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import {
  AlertDialog, AlertDialogContent, AlertDialogHeader, AlertDialogTitle,
  AlertDialogDescription, AlertDialogFooter, AlertDialogCancel,
} from '@/components/ui/alert-dialog'
import EqualizerBars from '../EqualizerBars.vue'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardDescription, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'

const {
  playPauseAudio,
  currentAudioId,
  isPlaying,
  loading: audioLoading,
  formatTime,
} = audioService()

const PAGE_SIZE = 10
const page = ref(0)
const totalPages = ref(0)
const totalElements = ref(0)
const loadingMore = ref(false)
const moreError = ref<string | null>(null)

const materials = ref<MaterialDetails[]>([])
const isLoading = ref(false)
const errorMessage = ref<string | null>(null)

const selected = ref<MaterialDetails | null>(null)
const deleting = ref(false)
const deleteError = ref('')
const actionNotice = ref('')

function askDelete(item: MaterialDetails) {
  if (deleting.value || isLoading.value || loadingMore.value || !canDeleteMaterial(item.status)) return
  actionNotice.value = ''
  deleteError.value = ''
  selected.value = item
}

function onDialogChange(open: boolean) {
  if (!open && !deleting.value) selected.value = null
}

async function confirmDelete() {
  const item = selected.value
  if (!item || deleting.value || isLoading.value || loadingMore.value || !canDeleteMaterial(item.status)) return
  deleting.value = true
  deleteError.value = ''
  try {
    await request<void>(`/rest-api/author/delete/${item.id}`, { method: 'DELETE' })
    materials.value = materials.value.filter(m => m.id !== item.id)
    totalElements.value = Math.max(0, totalElements.value - 1)
    selected.value = null
    actionNotice.value = `Запись «${item.title}» удалена.`
    await loadMaterials()
  } catch (error) {
    if (error instanceof ApiError && (error.status === 404 || error.status === 409)) {
      selected.value = null
      actionNotice.value = error.status === 404
          ? 'Запись больше недоступна.'
          : 'Статус записи изменился. Проверьте её перед повторным удалением.'
      await loadMaterials()
    } else {
      deleteError.value = error instanceof Error ? error.message : 'Не удалось удалить запись.'
    }
  } finally {
    deleting.value = false
  }
}

let stompClient: Client | null = null

async function loadMaterials(append = false) {
  if (isLoading.value || loadingMore.value) return
  if (append && (errorMessage.value || page.value + 1 >= totalPages.value)) return

  isLoading.value = !append
  loadingMore.value = append
  errorMessage.value = null
  moreError.value = null

  try {
    const lastPage = append ? page.value + 1 : page.value
    const items = new Map<number, MaterialDetails>()
    if (append) materials.value.forEach(item => items.set(item.id, item))

    let data: PageResponse<MaterialDetails>
    let index = append ? lastPage : 0
    do {
      data = await request<PageResponse<MaterialDetails>>('/rest-api/author/materials', {
        params: { page: index, size: PAGE_SIZE },
      })
      data.items.forEach(item => items.set(item.id, item))
      index++
    } while (index <= lastPage && index < data.totalPages)

    materials.value = [...items.values()]
    totalElements.value = data.totalElements
    totalPages.value = data.totalPages
    page.value = Math.max(0, Math.min(data.page, data.totalPages - 1))
  } catch (error) {
    const message = error instanceof Error ? error.message : 'Не удалось загрузить записи.'
    if (append) moreError.value = message
    else errorMessage.value = message
  } finally {
    isLoading.value = false
    loadingMore.value = false
  }
}

function handleCardClick(item: MaterialDetails) {
  if (!item.audioUrl) return
  playPauseAudio(item.id)
}

function connectMaterialSocket() {
  const apiOrigin = import.meta.env.VITE_API_URL || window.location.origin
  const brokerURL = `${apiOrigin.replace('http', 'ws')}/ws`

  stompClient = new Client({
    brokerURL,
    reconnectDelay: 5000,
    onConnect: () => {
      stompClient?.subscribe('/user/queue/materials', (frame) => {
        const event: { id: number; status: string } = JSON.parse(frame.body)
        const target = materials.value.find((m) => m.id === event.id)
        if (target) {
          target.status = event.status as MaterialDetails['status']
        }
      })
    },
  })

  stompClient.activate()
}

onMounted(() => {
  loadMaterials()
  connectMaterialSocket()
})

onUnmounted(() => {
  stompClient?.deactivate()
})
</script>

<template>
  <div class="space-y-4">
    <Alert v-if="errorMessage" variant="destructive">
      <AlertCircle class="size-4" />
      <AlertTitle>Не удалось загрузить записи</AlertTitle>
      <AlertDescription class="flex justify-between items-center gap-3">
        <span>{{ errorMessage }}</span>
        <Button size="sm" variant="outline" class="shrink-0 cursor-pointer" @click="loadMaterials()">
          Повторить
        </Button>
      </AlertDescription>
    </Alert>

    <p v-if="actionNotice" role="status" class="text-sm text-muted-foreground break-words">{{ actionNotice }}</p>

    <div class="flex flex-wrap items-center justify-between gap-3">
      <span class="text-lg font-semibold tracking-tight">
        Загруженные записи ({{ totalElements }})
      </span>
      <div class="flex gap-2">
        <Button
            variant="outline"
            size="sm"
            class="cursor-pointer"
            :disabled="isLoading || loadingMore || deleting"
            @click="loadMaterials()"
        >
          <RotateCw class="size-3.5 mr-1.5" :class="{ 'animate-spin': isLoading }" />
          Обновить
        </Button>
        <Button size="sm" as-child>
          <RouterLink to="/upload">
            <Plus class="size-3.5 mr-1.5" />
            Загрузить
          </RouterLink>
        </Button>
      </div>
    </div>

    <div v-if="isLoading && materials.length === 0" class="space-y-2.5">
      <Card v-for="i in 2" :key="i" class="py-0 gap-0">
        <CardContent class="p-3 sm:p-3.5 flex items-center gap-3.5 sm:gap-4">
          <Skeleton class="size-14 sm:size-16 rounded-xl shrink-0" />
          <div class="flex-1 space-y-2">
            <Skeleton class="h-4 w-2/5" />
            <Skeleton class="h-3.5 w-3/5" />
            <Skeleton class="h-3 w-24" />
          </div>
        </CardContent>
      </Card>
    </div>

    <Card v-else-if="!errorMessage && !isLoading && materials.length === 0" class="py-0 gap-0 border-dashed">
      <CardContent class="flex flex-col items-center justify-center text-center p-8 sm:p-12 space-y-4">
        <Mic class="size-12 text-muted-foreground stroke-1" />
        <div class="space-y-1">
          <CardTitle class="text-lg">Нет загруженных материалов</CardTitle>
          <CardDescription>
            Вы пока не опубликовали ни одного выпуска подкаста или аудиокниги.
          </CardDescription>
        </div>

        <Button as-child class="mt-2">
          <RouterLink to="/upload">
            <Plus class="mr-2 size-4" />
            Загрузить материал
          </RouterLink>
        </Button>
      </CardContent>
    </Card>

    <div v-else class="space-y-2.5">
      <Card
          v-for="item in materials"
          :key="item.id"
          class="py-0 gap-0 overflow-hidden transition-all duration-200 group"
          :class="item.audioUrl
          ? currentAudioId === item.id
            ? 'cursor-pointer border-primary bg-primary/5 ring-1 ring-inset ring-primary/30'
            : 'cursor-pointer hover:border-primary/50 hover:bg-accent/40'
          : 'opacity-70'"
          @click="handleCardClick(item)"
      >
        <CardContent class="p-3 sm:p-3.5 flex items-center gap-3.5 sm:gap-4">
          <div class="relative size-14 sm:size-16 rounded-xl overflow-hidden bg-muted flex items-center justify-center shrink-0">
            <template v-if="item.coverUrl">
              <img
                  :src="item.coverUrl"
                  alt=""
                  aria-hidden="true"
                  class="absolute inset-0 size-full object-cover scale-150 blur-lg saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
              />
              <img
                  :src="item.coverUrl"
                  :alt="item.title"
                  class="relative size-full object-cover transition-transform duration-300 group-hover:scale-105"
              />
            </template>
            <FileAudio v-else class="size-6 text-muted-foreground" />

            <div
                v-if="item.audioUrl"
                class="absolute inset-0 flex items-center justify-center transition-opacity duration-200"
                :class="currentAudioId === item.id
                ? 'opacity-100 bg-primary/85 text-primary-foreground'
                : 'opacity-0 group-hover:opacity-100 bg-black/45 text-white'"
            >
              <Loader2 v-if="audioLoading && currentAudioId === item.id" class="size-5 animate-spin" />
              <span
                  v-else-if="isPlaying && currentAudioId === item.id"
                  class="relative flex items-center justify-center size-6"
              >
                <span class="flex items-center justify-center transition-opacity duration-150 sm:group-hover:opacity-0">
                  <EqualizerBars :active="true" size="md" />
                </span>
                <Pause
                    class="size-5 fill-current absolute inset-0 m-auto opacity-0 transition-opacity duration-150 sm:group-hover:opacity-100"
                />
              </span>
              <Play v-else class="size-5 fill-current ml-0.5" />
            </div>
          </div>

          <div class="flex-1 min-w-0 flex flex-col sm:flex-row sm:items-center gap-2 sm:gap-4">
            <div class="flex-1 min-w-0 space-y-0.5">
              <h3
                  class="font-semibold text-sm sm:text-base leading-snug truncate transition-colors"
                  :class="currentAudioId === item.id ? 'text-primary' : 'group-hover:text-primary'"
              >
                {{ item.title }}
              </h3>

              <p v-if="item.description" class="text-xs sm:text-sm text-muted-foreground truncate">
                {{ item.description }}
              </p>

              <div class="flex items-center gap-1.5 text-xs text-muted-foreground pt-0.5">
                <span class="inline-flex items-center gap-1 shrink-0">
                  <BookOpen v-if="item.type === 'AUDIOBOOK'" class="size-3.5" />
                  <Mic v-else class="size-3.5" />
                  {{ item.type === 'AUDIOBOOK' ? 'Аудиокнига' : 'Подкаст' }}
                </span>

                <template v-if="item.categoryName">
                  <span class="opacity-50 sm:hidden">·</span>
                  <span class="truncate sm:hidden">{{ item.categoryName }}</span>
                </template>

                <template v-if="item.durationMs">
                  <span class="opacity-50">·</span>
                  <span class="inline-flex items-center gap-1 font-mono tabular-nums shrink-0">
                    <Clock class="size-3" />
                    {{ formatTime(item.durationMs / 1000) }}
                  </span>
                </template>
              </div>
              <MaterialTags :tags="item.tags" class="pt-1.5" />
            </div>

            <div class="flex items-center gap-2 shrink-0 flex-wrap sm:flex-nowrap">
              <Badge v-if="item.categoryName" variant="secondary" class="hidden sm:inline-flex font-normal max-w-44">
                <span class="truncate">{{ item.categoryName }}</span>
              </Badge>
              <Badge :variant="formatStatus(item.status).variant" :class="formatStatus(item.status).className">
                {{ formatStatus(item.status).label }}
              </Badge>
            </div>
          </div>

          <div
              v-if="canEditMaterial(item.status) || canDeleteMaterial(item.status)"
              class="shrink-0"
              @click.stop
          >
            <DropdownMenu>
              <DropdownMenuTrigger as-child>
                <Button
                    type="button" variant="ghost" size="icon"
                    class="size-8 rounded-full text-muted-foreground hover:text-foreground cursor-pointer"
                    :aria-label="`Действия с записью «${item.title}»`"
                    :disabled="isLoading || loadingMore || deleting"
                >
                  <EllipsisVertical class="size-4" />
                </Button>
              </DropdownMenuTrigger>
              <DropdownMenuContent
                  align="end" class="w-48"
                  @close-auto-focus="selected && $event.preventDefault()"
              >
                <DropdownMenuItem v-if="canEditMaterial(item.status)" as-child>
                  <RouterLink
                      :to="{ name: 'upload', query: { edit: item.id } }"
                      class="flex items-center gap-2 cursor-pointer"
                  >
                    <Pencil class="size-4" />
                    Редактировать
                  </RouterLink>
                </DropdownMenuItem>
                <DropdownMenuSeparator v-if="canEditMaterial(item.status) && canDeleteMaterial(item.status)" />
                <DropdownMenuItem
                    v-if="canDeleteMaterial(item.status)"
                    class="gap-2 cursor-pointer text-destructive focus:text-destructive focus:bg-destructive/10"
                    @select="askDelete(item)"
                >
                  <Trash2 class="size-4 text-destructive" />
                  Удалить
                </DropdownMenuItem>
              </DropdownMenuContent>
            </DropdownMenu>
          </div>
        </CardContent>
      </Card>
    </div>

    <p v-if="moreError" role="alert" class="text-center text-sm text-destructive">
      {{ moreError }}
    </p>
    <div v-if="!errorMessage && page + 1 < totalPages" class="flex justify-center">
      <Button
          variant="outline"
          class="rounded-full cursor-pointer"
          :disabled="isLoading || loadingMore || deleting"
          @click="loadMaterials(true)"
      >
        <Loader2 v-if="loadingMore" class="size-4 animate-spin" />
        {{ loadingMore ? 'Загрузка…' : moreError ? 'Повторить' : 'Показать ещё' }}
      </Button>
    </div>

    <AlertDialog :open="selected !== null" @update:open="onDialogChange">
      <AlertDialogContent class="sm:max-w-md" @escape-key-down="deleting && $event.preventDefault()">
        <AlertDialogHeader>
          <AlertDialogTitle>Удалить запись?</AlertDialogTitle>
          <AlertDialogDescription class="break-words">
            Запись <strong class="text-foreground font-medium">«{{ selected?.title }}»</strong>
            исчезнет из ваших загрузок и публичного каталога.
          </AlertDialogDescription>
        </AlertDialogHeader>
        <Alert v-if="deleteError" variant="destructive">
          <AlertCircle class="size-4" />
          <AlertDescription>{{ deleteError }}</AlertDescription>
        </Alert>
        <p v-if="selected && !canDeleteMaterial(selected.status)" role="status" class="text-sm text-muted-foreground">
          Статус изменился. Сейчас запись нельзя удалить.
        </p>
        <AlertDialogFooter>
          <AlertDialogCancel :disabled="deleting" class="cursor-pointer">Отмена</AlertDialogCancel>
          <Button
              variant="destructive" type="button" class="gap-2 cursor-pointer"
              :disabled="deleting || !selected || !canDeleteMaterial(selected.status)"
              @click="confirmDelete"
          >
            <Loader2 v-if="deleting" class="size-4 animate-spin" />
            <Trash2 v-else class="size-4" />
            {{ deleting ? 'Удаление…' : 'Удалить' }}
          </Button>
        </AlertDialogFooter>
      </AlertDialogContent>
    </AlertDialog>
  </div>
</template>
