<script setup lang="ts">
import { computed } from 'vue'
import { User, IdCard, Mail } from '@lucide/vue'

import { authService } from '../../composables/authService'

import {
  Card,
  CardContent,
  CardHeader,
  CardTitle,
  CardDescription,
} from '@/components/ui/card'
import { Separator } from '@/components/ui/separator'

const { user } = authService()

const fullName = computed(() => {
  return [user.value.lastName, user.value.firstName]
      .filter(Boolean)
      .join(' ')
})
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
        <div class="flex items-center gap-3.5 pb-4">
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