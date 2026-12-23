<script setup lang="ts">
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import {
  Field,
  FieldDescription,
  FieldLabel,
  FieldGroup,
  FieldSeparator,
} from '@/components/ui/field'
import { Input } from '@/components/ui/input'
import { Button } from '@/components/ui/button'
import {
  Attachment,
  AttachmentAction,
  AttachmentActions,
  AttachmentContent,
  AttachmentDescription,
  AttachmentMedia,
  AttachmentTitle,
} from '@/components/ui/attachment'
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from '@/components/ui/select'
import {
  TagsInput,
  TagsInputInput,
  TagsInputItem,
  TagsInputItemDelete,
  TagsInputItemText,
} from '@/components/ui/tags-input'
import { Textarea } from '@/components/ui/textarea'
import { Progress } from '@/components/ui/progress'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'

import {
  FileAudio,
  ImagePlus,
  UploadCloud,
  XIcon,
  Loader2,
  CheckCircle,
  AlertCircle,
  ArrowLeftIcon,
} from '@lucide/vue'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import axios from 'axios'
import { useRouter, onBeforeRouteLeave } from 'vue-router'
import { apiClient, request, ApiError } from '../composables/api'
import type { Category, MaterialType } from '../types/material'

const router = useRouter()

interface MetaData {
  title: string
  type: MaterialType
  categoryId: string
  tags: string[]
  description: string
}

const soundFile = ref<File | null>(null)
const coverFile = ref<File | null>(null)
const coverPreviewUrl = ref<string | null>(null)
const categories = ref<Category[]>([])

const form = ref<MetaData>({
  title: '',
  type: 'PODCAST',
  categoryId: '',
  tags: [],
  description: '',
})

const tagField = ref<HTMLDivElement | null>(null)
const tagDraft = ref('')
const tagError = ref('')
const maxTagLength = 100

function updateTagDraft(event: Event) {
  if (!(event.target instanceof HTMLInputElement)) return
  tagDraft.value = event.target.value
  tagError.value = ''
}

function commitTags(): boolean {
  const input = tagField.value?.querySelector<HTMLInputElement>('input:not([type="hidden"])')
  const names = [...form.value.tags, input?.value ?? tagDraft.value]
      .flatMap(value => value.split(','))
      .map(name => name.trim())
      .filter(Boolean)

  if (names.some(name => name.length > maxTagLength)) {
    tagError.value = 'Длина одного тега не должна превышать 100 символов.'
    input?.focus()
    return false
  }

  form.value.tags = [...new Set(names)]
  tagError.value = ''
  tagDraft.value = ''
  if (input && input.value) {
    input.value = ''
    input.dispatchEvent(new Event('input', { bubbles: true }))
  }
  return true
}

function onTagKeydown(event: KeyboardEvent) {
  if (!(event.target instanceof HTMLInputElement) || event.isComposing) return
  if (event.key !== 'Enter' && event.key !== ',') return
  event.preventDefault()
  event.stopPropagation()
  commitTags()
}

const uploadProgress = ref(0)
const isSubmitting = ref(false)
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)

let abortController: AbortController | null = null

const isDirty = computed(() => {
  return Boolean(
      soundFile.value ||
      coverFile.value ||
      form.value.title.trim() ||
      form.value.categoryId.trim() ||
      form.value.description.trim() ||
      tagDraft.value.trim() ||
      form.value.tags.length > 0,
  )
})

async function loadCategories() {
  try {
    categories.value = await request<Category[]>('/rest-api/public/categories')
  } catch (error) {
    console.error('Ошибка загрузки категорий:', error)
  }
}

function formatFileSize(bytes: number) {
  if (!bytes) return ''
  const mb = (bytes / (1024 * 1024)).toFixed(2)
  return `${mb} MB`
}

function uploadFile(event: Event) {
  const target = event.target as HTMLInputElement
  if (target.files?.[0]) {
    soundFile.value = target.files[0]
  }
}

function uploadCover(event: Event) {
  const target = event.target as HTMLInputElement
  if (target.files?.[0]) {
    if (coverPreviewUrl.value) {
      URL.revokeObjectURL(coverPreviewUrl.value)
    }
    const file = target.files[0]
    coverFile.value = file
    coverPreviewUrl.value = URL.createObjectURL(file)
  }
}

async function uploadAudio() {
  if (!soundFile.value || !form.value.title.trim() || !form.value.categoryId) {
    errorMessage.value = 'Заполните название, выберите категорию и загрузите файл'
    return
  }

  if (!commitTags()) return

  isSubmitting.value = true
  uploadProgress.value = 0
  errorMessage.value = null
  successMessage.value = null
  abortController = new AbortController()

  try {
    const formData = new FormData()
    formData.append('file', soundFile.value)
    if (coverFile.value) {
      formData.append('cover', coverFile.value)
    }

    formData.append('title', form.value.title.trim())
    formData.append('type', form.value.type)
    formData.append('categoryId', form.value.categoryId)
    formData.append('description', form.value.description.trim())
    form.value.tags.forEach((tag) => {
      formData.append('tags', tag)
    })

    await apiClient.post('/rest-api/author/new-material', formData, {
      signal: abortController.signal,
      onUploadProgress: (progress) => {
        if (progress.total) {
          uploadProgress.value = Math.round((progress.loaded * 100) / progress.total)
        }
      },
    })

    successMessage.value = 'Материал загружен и отправлен на обработку'
    clearForm()
  } catch (error) {
    if (axios.isCancel(error)) {
      return
    }
    if (error instanceof ApiError && error.status === 413) {
      errorMessage.value = 'Файл слишком большой.'
    } else {
      errorMessage.value = error instanceof Error ? error.message : 'Ошибка при загрузке'
    }
  } finally {
    isSubmitting.value = false
    uploadProgress.value = 0
    abortController = null
  }
}

function clearForm() {
  form.value = {
    title: '',
    type: 'PODCAST',
    categoryId: '',
    tags: [],
    description: '',
  }
  removeCover()
  removeAudio()
}

function removeAudio() {
  soundFile.value = null
}

function removeCover() {
  coverFile.value = null
  if (coverPreviewUrl.value) {
    URL.revokeObjectURL(coverPreviewUrl.value)
    coverPreviewUrl.value = null
  }
}

function cancelUpload() {
  if (abortController) {
    abortController.abort()
    abortController = null
  }
}

function handleBeforeUnload(e: BeforeUnloadEvent) {
  if (isSubmitting.value || isDirty.value) {
    e.preventDefault()
  }
}

onBeforeRouteLeave(() => {
  if (isSubmitting.value || isDirty.value) {
    const confirmLeave = window.confirm('Если вы уйдете, несохраненные данные будут утеряны. Продолжить?')
    if (!confirmLeave) {
      return false
    }
    cancelUpload()
  }
})

onMounted(() => {
  loadCategories()
  window.addEventListener('beforeunload', handleBeforeUnload)
})

onUnmounted(() => {
  window.removeEventListener('beforeunload', handleBeforeUnload)
  cancelUpload()
  if (coverPreviewUrl.value) {
    URL.revokeObjectURL(coverPreviewUrl.value)
  }
})
</script>

<template>
  <Card class="w-full max-w-5xl mx-auto my-8 overflow-hidden">
    <CardHeader class="space-y-3">
      <Button
          variant="ghost"
          class="w-fit -ml-2 cursor-pointer text-muted-foreground hover:text-foreground"
          size="sm"
          aria-label="назад"
          @click="router.push({ path: '/profile', query: { tab: 'podcasts' } })"
      >
        <ArrowLeftIcon class="size-4 mr-1.5" />
        К моим загрузкам
      </Button>

      <div>
        <CardTitle class="text-2xl">Загрузка аудиозаписи</CardTitle>
        <CardDescription class="mt-1">
          Заполните метаданные и прикрепите аудиофайл для публикации.
        </CardDescription>
      </div>
    </CardHeader>

    <CardContent class="space-y-6">
      <div class="grid grid-cols-1 lg:grid-cols-12 gap-6">
        <!-- Левая колонка: Обложка и аудиофайл -->
        <div class="lg:col-span-4 space-y-5">
          <Field>
            <FieldLabel>Обложка</FieldLabel>

            <label
                v-if="!coverFile"
                class="aspect-square w-full rounded-xl border-2 border-dashed border-border hover:border-primary/50 hover:bg-accent/40 flex flex-col items-center justify-center gap-2 p-4 text-center cursor-pointer transition-colors"
            >
              <ImagePlus class="size-8 text-muted-foreground opacity-75" />
              <div class="space-y-0.5">
                <p class="text-sm font-medium text-foreground">Выбрать обложку</p>
                <p class="text-xs text-muted-foreground">PNG, JPG или WebP</p>
              </div>
              <Input
                  type="file"
                  accept="image/png,image/jpeg,image/webp"
                  class="hidden"
                  @change="uploadCover"
              />
            </label>

            <Attachment v-else orientation="vertical">
              <AttachmentMedia variant="image" class="relative aspect-square w-full overflow-hidden rounded-lg bg-muted">
                <img
                    v-if="coverPreviewUrl"
                    :src="coverPreviewUrl"
                    alt=""
                    aria-hidden="true"
                    class="absolute inset-0 size-full object-cover scale-150 blur-xl saturate-150 opacity-75 dark:opacity-55 pointer-events-none select-none"
                />
                <img
                    v-if="coverPreviewUrl"
                    :src="coverPreviewUrl"
                    alt="Обложка"
                    class="relative size-full object-cover"
                />
              </AttachmentMedia>
              <AttachmentContent>
                <AttachmentTitle>{{ coverFile.name }}</AttachmentTitle>
                <AttachmentDescription>{{ formatFileSize(coverFile.size) }}</AttachmentDescription>
              </AttachmentContent>
              <AttachmentActions>
                <AttachmentAction aria-label="Удалить обложку" @click="removeCover()">
                  <XIcon class="size-4" />
                </AttachmentAction>
              </AttachmentActions>
            </Attachment>
          </Field>

          <Field>
            <FieldLabel>Аудиофайл</FieldLabel>

            <label
                v-if="!soundFile"
                class="w-full rounded-xl border-2 border-dashed border-border hover:border-primary/50 hover:bg-accent/40 flex flex-col items-center justify-center gap-2 py-6 px-4 text-center cursor-pointer transition-colors"
            >
              <UploadCloud class="size-7 text-muted-foreground opacity-75" />
              <div class="space-y-0.5">
                <p class="text-sm font-medium text-foreground">Выбрать аудиофайл</p>
                <p class="text-xs text-muted-foreground">MP3, WAV или FLAC</p>
              </div>
              <Input
                  type="file"
                  accept=".mp3,.wav,.flac,audio/*"
                  class="hidden"
                  @change="uploadFile"
              />
            </label>

            <Attachment v-else>
              <AttachmentMedia>
                <FileAudio class="size-4" />
              </AttachmentMedia>
              <AttachmentContent>
                <AttachmentTitle>{{ soundFile.name }}</AttachmentTitle>
                <AttachmentDescription>{{ formatFileSize(soundFile.size) }}</AttachmentDescription>
              </AttachmentContent>
              <AttachmentActions>
                <AttachmentAction aria-label="Удалить файл" @click="removeAudio()">
                  <XIcon class="size-4" />
                </AttachmentAction>
              </AttachmentActions>
            </Attachment>
          </Field>
        </div>

        <!-- Правая колонка: Метаданные -->
        <FieldGroup class="lg:col-span-8 min-w-0 flex flex-col gap-4">
          <Field>
            <FieldLabel>Название аудиофайла</FieldLabel>
            <Input v-model="form.title" placeholder="Название аудиофайла" />
          </Field>

          <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Field>
              <FieldLabel>Тип аудио</FieldLabel>
              <Select v-model="form.type">
                <SelectTrigger class="w-full">
                  <SelectValue placeholder="Выберите тип" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="PODCAST">Подкаст</SelectItem>
                  <SelectItem value="AUDIOBOOK">Аудиокнига</SelectItem>
                </SelectContent>
              </Select>
            </Field>

            <Field>
              <FieldLabel>Категория</FieldLabel>
              <Select v-model="form.categoryId">
                <SelectTrigger class="w-full">
                  <SelectValue placeholder="Категория" />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem
                      v-for="category in categories"
                      :key="category.id"
                      :value="String(category.id)"
                  >
                    {{ category.name }}
                  </SelectItem>
                </SelectContent>
              </Select>
            </Field>
          </div>

          <Field>
            <FieldLabel for="material-tags">Ключевые слова и теги</FieldLabel>
            <div
                ref="tagField"
                @keydown.capture="onTagKeydown"
                @input.capture="updateTagDraft"
            >
              <TagsInput v-model="form.tags" :disabled="isSubmitting">
                <TagsInputItem
                    v-for="item in form.tags"
                    :key="item"
                    :value="item"
                    class="max-w-full"
                >
                  <TagsInputItemText class="min-w-0 truncate" :title="item" />
                  <TagsInputItemDelete :aria-label="'Удалить тег ' + item" />
                </TagsInputItem>
                <TagsInputInput
                    id="material-tags"
                    placeholder="Введите тег и нажмите Enter"
                    :aria-invalid="!!tagError"
                    aria-describedby="tag-hint"
                />
              </TagsInput>
            </div>
            <FieldDescription id="tag-hint">
              Разделяйте теги запятыми или нажимайте Enter. До 100 символов на тег.
            </FieldDescription>
            <p v-if="tagError" role="alert" class="text-sm text-destructive">{{ tagError }}</p>
          </Field>

          <Field class="flex-1 flex flex-col">
            <FieldLabel>Описание</FieldLabel>
            <Textarea
                v-model="form.description"
                placeholder="Описание"
                class="h-44 min-h-44 lg:flex-1 resize-none overflow-y-auto [field-sizing:fixed]"
            />
            <FieldDescription>
              Подробная информация, которая будет отображаться в карточке
            </FieldDescription>
          </Field>
        </FieldGroup>
      </div>
    </CardContent>

    <FieldSeparator />

    <CardFooter class="flex flex-col gap-4 pt-6">
      <FieldGroup class="flex flex-col gap-4 sm:flex-row sm:items-center w-full">
        <Field v-if="isSubmitting" class="w-full sm:max-w-xs">
          <FieldLabel class="flex justify-between text-xs">
            Отправка данных...
            <FieldDescription as="span" class="font-mono tabular-nums">{{ uploadProgress }}%</FieldDescription>
          </FieldLabel>
          <Progress :model-value="uploadProgress" class="h-2" />
        </Field>

        <Button
            class="w-full sm:w-auto sm:ml-auto rounded-full px-6 cursor-pointer"
            :disabled="!soundFile || isSubmitting"
            @click="uploadAudio"
        >
          <Loader2 v-if="isSubmitting" class="mr-2 size-4 animate-spin" />
          {{ isSubmitting ? 'Загрузка' : 'Загрузить' }}
        </Button>
      </FieldGroup>

      <Alert v-if="errorMessage" variant="destructive" class="w-full">
        <AlertCircle class="size-4" />
        <AlertTitle>Ошибка при отправке</AlertTitle>
        <AlertDescription>{{ errorMessage }}</AlertDescription>
      </Alert>

      <Alert
          v-if="successMessage"
          class="w-full border-emerald-500/30 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400"
      >
        <CheckCircle class="size-4" />
        <AlertTitle>Успешно</AlertTitle>
        <AlertDescription>{{ successMessage }}</AlertDescription>
      </Alert>
    </CardFooter>
  </Card>
</template>
