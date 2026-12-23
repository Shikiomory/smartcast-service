<script setup lang="ts">
import { computed, ref } from 'vue'
import { User, IdCard, Mail, ImagePlus, Loader2 } from '@lucide/vue'

import { authService } from '../../composables/authService'
import { apiClient } from '../../composables/api'

import {
  Card,
  CardContent,
  CardHeader,
  CardTitle,
  CardDescription,
} from '@/components/ui/card'
import { Separator } from '@/components/ui/separator'
import { Button } from '@/components/ui/button'

const { user, refreshProfile } = authService()

const fullName = computed(() => {
  return [user.value.lastName, user.value.firstName]
    .filter(Boolean)
    .join(' ')
})

const fileInput = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const initials = computed(() => {
  const first = user.value.firstName?.[0] ?? ''
  const last = user.value.lastName?.[0] ?? ''

  return (first + last).toUpperCase() || user.value.username?.[0]?.toUpperCase() || '?'
})

function selectAvatar() {
  fileInput.value?.click()
}

async function uploadAvatar(event: Event) {
  const target = event.target as HTMLInputElement
  const file = target.files?.[0]

  if (!file) return

  errorMessage.value = ''
  successMessage.value = ''

  const allowedTypes = ['image/jpeg', 'image/png', 'image/webp']

  if (!allowedTypes.includes(file.type)) {
    errorMessage.value = 'Выберите изображение в формате JPG, PNG или WebP.'
    target.value = ''
    return
  }

  const formData = new FormData()
  formData.append('file', file)

  uploading.value = true

  try {
    await apiClient.post('/rest-api/user/avatar', formData)

    // Получаем обновлённые данные пользователя с сервера
    await refreshProfile()

    successMessage.value = 'Фотография профиля успешно обновлена.'
  } catch (error) {
    console.error('Ошибка загрузки аватарки:', error)
    errorMessage.value = error instanceof Error
      ? error.message
      : 'Не удалось загрузить фотографию.'
  } finally {
    uploading.value = false
    target.value = ''
  }
}
</script>

<template>
  <div class="space-y-4">
    <Card class="gap-5 shadow-xs dark:shadow-none">
      <CardHeader>
        <CardTitle class="text-lg font-semibold tracking-tight">
          Информация об аккаунте
        </CardTitle>
        <CardDescription>
          Основные данные вашей учётной записи.
        </CardDescription>
      </CardHeader>

      <CardContent>
        <!-- Аватар пользователя -->
        <div class="flex flex-col sm:flex-row sm:items-center gap-4 pb-5">
          <div>
            <input
              ref="fileInput"
              type="file"
              accept="image/jpeg,image/png,image/webp"
              class="hidden"
              :disabled="uploading"
              @change="uploadAvatar"
            />

            <button
              type="button"
              class="group relative size-20 shrink-0 overflow-hidden rounded-full bg-muted border cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2"
              :disabled="uploading"
              aria-label="Изменить фотографию профиля"
              @click="selectAvatar"
            >
              <!-- Фотография -->
              <img
                v-if="user.avatarUrl"
                :src="user.avatarUrl"
                :alt="user.username"
                class="size-full object-cover transition-opacity duration-200 group-hover:opacity-50"
              />

              <!-- Инициалы, если фотографии нет -->
              <span
                v-else
                class="flex size-full items-center justify-center text-xl font-semibold text-muted-foreground transition-opacity duration-200 group-hover:opacity-40"
              >
                {{ initials }}
              </span>

              <!-- Затемнение и иконка камеры -->
              <span
                class="absolute inset-0 flex flex-col items-center justify-center gap-1 bg-black/50 text-white opacity-0 transition-opacity duration-200 group-hover:opacity-100 group-focus-visible:opacity-100"
              >
                <Loader2
                  v-if="uploading"
                  class="size-6 animate-spin"
                />
                <ImagePlus
                  v-else
                  class="size-6"
                />
                <span class="text-[10px] font-medium">
                  {{ uploading ? 'Загрузка' : 'Изменить' }}
                </span>
              </span>
            </button>
          </div>

          <div class="flex flex-col gap-1">
            <p class="text-sm font-medium">Фотография профиля</p>
            <p class="text-xs text-muted-foreground">
              Нажмите на фотографию, чтобы изменить её.
            </p>

            <p
              v-if="errorMessage"
              role="alert"
              class="text-sm text-destructive"
            >
              {{ errorMessage }}
            </p>

            <p
              v-if="successMessage"
              role="status"
              class="text-sm text-green-600 dark:text-green-400"
            >
              {{ successMessage }}
            </p>
          </div>
        </div>

        <Separator />

        <!-- Имя пользователя -->
        <div class="flex items-center gap-3.5 py-4">
          <div class="flex size-10 shrink-0 items-center justify-center rounded-xl bg-muted text-muted-foreground">
            <User class="size-4.5" />
          </div>

          <div class="flex-1 min-w-0 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1 sm:gap-4">
            <span class="text-sm text-muted-foreground">
              Имя пользователя
            </span>
            <span class="text-sm font-medium text-foreground break-all sm:text-right">
              {{ user.username || 'Не указано' }}
            </span>
          </div>
        </div>

        <Separator />

        <!-- Фамилия и имя -->
        <div class="flex items-center gap-3.5 py-4">
          <div class="flex size-10 shrink-0 items-center justify-center rounded-xl bg-muted text-muted-foreground">
            <IdCard class="size-4.5" />
          </div>

          <div class="flex-1 min-w-0 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1 sm:gap-4">
            <span class="text-sm text-muted-foreground">
              Фамилия и имя
            </span>
            <span class="text-sm font-medium text-foreground break-words sm:text-right">
              {{ fullName || 'Не указано' }}
            </span>
          </div>
        </div>

        <Separator />

        <!-- Электронная почта -->
        <div class="flex items-center gap-3.5 pt-4">
          <div class="flex size-10 shrink-0 items-center justify-center rounded-xl bg-muted text-muted-foreground">
            <Mail class="size-4.5" />
          </div>

          <div class="flex-1 min-w-0 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-1 sm:gap-4">
            <span class="text-sm text-muted-foreground">
              Электронная почта
            </span>
            <span class="text-sm font-medium text-foreground break-all sm:text-right">
              {{ user.email || 'Не указано' }}
            </span>
          </div>
        </div>
      </CardContent>
    </Card>
  </div>
</template>
