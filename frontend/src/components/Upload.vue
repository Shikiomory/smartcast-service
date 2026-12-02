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

import { FileAudio, XIcon, Loader2, CheckCircle, AlertCircle, ArrowLeftIcon } from '@lucide/vue'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import axios from 'axios'
import { useRouter, onBeforeRouteLeave } from 'vue-router'
import { apiClient, request, ApiError } from '../composables/api'

const router = useRouter()

interface MetaData {
  title: string
  author: string
  type: string
  categoryId: string
  tags: string[]
  description: string
}

interface Category {
  id: number
  name: string
  description: string | null
}

const soundFile = ref<File | null>(null)
const coverFile = ref<File | null>(null)
const coverPreviewUrl = ref<string | null>(null)
const categories = ref<Category[]>([])

const form = ref<MetaData>({
  title: '',
  author: '',
  type: 'PODCAST',
  categoryId: '',
  tags: [],
  description: '',
})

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
      form.value.author.trim() ||
      form.value.description.trim() ||
      form.value.tags.length > 0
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
    formData.append('author', form.value.author.trim())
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

    successMessage.value = 'Материал успешно загружен и отправлен на модерацию'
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
    author: '',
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
  <Card class="w-full max-w-3xl mx-auto my-10">
    <CardHeader>
      <Button
          variant="ghost"
          class="w-fit cursor-pointer"
          size="sm"
          aria-label="назад"
          @click="router.push({ path: '/profile', query: { tab: 'podcasts' } })"
      >
        <ArrowLeftIcon class="size-4" />
        назад
      </Button>
      <CardTitle>
        Загрузка аудиозаписи
      </CardTitle>
      <CardDescription>
        Заполните метаданные и прикрепите аудиофайл для публикации.
      </CardDescription>
    </CardHeader>

    <CardContent class="space-y-6">
      <Field>
        <FieldLabel>
          Аудиофайл
        </FieldLabel>

        <Input
            v-if="!soundFile"
            type="file"
            accept=".mp3,.wav,.flac,audio/*"
            @change="uploadFile"
        />

        <Attachment v-else>
          <AttachmentMedia>
            <FileAudio class="size-4" />
          </AttachmentMedia>
          <AttachmentContent>
            <AttachmentTitle>
              {{ soundFile.name }}
            </AttachmentTitle>
            <AttachmentDescription>
              {{ formatFileSize(soundFile.size) }}
            </AttachmentDescription>
          </AttachmentContent>
          <AttachmentActions>
            <AttachmentAction aria-label="Удалить файл" @click="removeAudio()">
              <XIcon class="size-4" />
            </AttachmentAction>
          </AttachmentActions>
        </Attachment>
        <FieldDescription>
          Выберите аудиозапись в формате MP3, WAV или FLAC
        </FieldDescription>
      </Field>

      <Field>
        <FieldLabel>Обложка</FieldLabel>
        <Input
            v-if="!coverFile"
            type="file"
            accept="image/png,image/jpeg,image/webp"
            @change="uploadCover"
        />
        <Attachment v-else orientation="vertical">
          <AttachmentMedia variant="image">
            <img v-if="coverPreviewUrl" :src="coverPreviewUrl" alt="Обложка" />
          </AttachmentMedia>
          <AttachmentContent>
            <AttachmentTitle>
              {{ coverFile.name }}
            </AttachmentTitle>
            <AttachmentDescription>
              {{ formatFileSize(coverFile.size) }}
            </AttachmentDescription>
          </AttachmentContent>
          <AttachmentActions>
            <AttachmentAction aria-label="Удалить обложку" @click="removeCover()">
              <XIcon class="size-4" />
            </AttachmentAction>
          </AttachmentActions>
        </Attachment>
        <FieldDescription>Выберите изображение в формате PNG, JPG или WebP</FieldDescription>
      </Field>

      <FieldSeparator />

      <FieldGroup class="grid grid-cols-1 md:grid-cols-2 gap-4">
        <Field>
          <FieldLabel>Название аудиофайла</FieldLabel>
          <Input v-model="form.title" placeholder="Название аудиофайла" />
        </Field>
        <Field>
          <FieldLabel>Автор</FieldLabel>
          <Input v-model="form.author" placeholder="автор" />
        </Field>
        <Field>
          <FieldLabel>Тип аудио</FieldLabel>
          <Select v-model="form.type">
            <SelectTrigger>
              <SelectValue placeholder="Выберите тип" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem value="PODCAST">подкаст</SelectItem>
              <SelectItem value="AUDIOBOOK">аудиокнига</SelectItem>
            </SelectContent>
          </Select>
        </Field>
        <Field>
          <FieldLabel>Категория</FieldLabel>
          <Select v-model="form.categoryId">
            <SelectTrigger>
              <SelectValue placeholder="Категория" />
            </SelectTrigger>
            <SelectContent>
              <SelectItem v-for="category in categories" :key="category.id" :value="String(category.id)">
                {{ category.name }}
              </SelectItem>
            </SelectContent>
          </Select>
        </Field>
        <Field class="md:col-span-2">
          <FieldLabel>Ключевые слова и теги</FieldLabel>
          <TagsInput v-model="form.tags">
            <TagsInputItem v-for="item in form.tags" :key="item" :value="item">
              <TagsInputItemText />
              <TagsInputItemDelete />
            </TagsInputItem>
            <TagsInputInput placeholder="Введите тег и нажмите Enter" />
          </TagsInput>
          <FieldDescription>Для лучшей характеристики вашего материала и удобства поиска слушателями</FieldDescription>
        </Field>
        <Field class="md:col-span-2">
          <FieldLabel>Описание</FieldLabel>
          <Textarea v-model="form.description" placeholder="Описание" />
          <FieldDescription>Подробная информация, которая будет отображаться в карточке</FieldDescription>
        </Field>
      </FieldGroup>
    </CardContent>

    <CardFooter class="flex flex-col gap-4">
      <FieldGroup class="flex flex-col gap-4 sm:flex-row sm:items-center w-full">
        <Field v-if="isSubmitting" class="w-full sm:max-w-xs">
          <FieldLabel class="flex justify-between text-xs">
            Отправка данных...
            <FieldDescription as="span">{{ uploadProgress }}%</FieldDescription>
          </FieldLabel>
          <Progress :model-value="uploadProgress" class="h-2" />
        </Field>

        <Button class="w-full sm:w-auto ml-auto cursor-pointer" :disabled="!soundFile || isSubmitting" @click="uploadAudio">
          <Loader2 v-if="isSubmitting" class="mr-2 size-4 animate-spin" />
          {{ isSubmitting ? 'Загрузка' : 'Загрузить' }}
        </Button>
      </FieldGroup>

      <Alert v-if="errorMessage" variant="destructive" class="w-full">
        <AlertCircle class="size-4" />
        <AlertTitle>Ошибка при отправке</AlertTitle>
        <AlertDescription>
          {{ errorMessage }}
        </AlertDescription>
      </Alert>

      <Alert v-if="successMessage" class="w-full">
        <CheckCircle class="size-4" />
        <AlertTitle>Успешно</AlertTitle>
        <AlertDescription>{{ successMessage }}</AlertDescription>
      </Alert>
    </CardFooter>
  </Card>
</template>