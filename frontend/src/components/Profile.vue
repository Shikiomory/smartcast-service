<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { History, ListMusic, Mic, User } from '@lucide/vue'

import { authService } from '../composables/authService'
import { Avatar, AvatarFallback, AvatarImage } from '@/components/ui/avatar'
import { Badge } from '@/components/ui/badge'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'

import { formatRole, sortRoles } from '../types/profile'

import ProfileGeneralTab from '../components/profile/ProfileGeneralTab.vue'
import ProfileUploadsTab from '../components/profile/ProfileUploadsTab.vue'
import ProfilePlaylistsTab from '../components/profile/ProfilePlaylistsTab.vue'
import ProfileHistoryTab from '../components/profile/ProfileHistoryTab.vue'

const router = useRouter()
const route = useRoute()
const { user } = authService()

const initials = computed(() => {
  if (!user.value.username) return '?'
  return user.value.username.slice(0, 2).toUpperCase()
})

const activeTab = ref((route.query.tab as string) || 'general')

watch(activeTab, (newTab) => {
  router.replace({ query: { ...route.query, tab: newTab } })
  if (newTab === 'history') {
    void loadHistory(history.value.length > 0)
  }
})

watch(
    () => route.query.tab,
    (newTab) => {
      if (typeof newTab === 'string') {
        activeTab.value = newTab
      }
    },
)

</script>

<template>
  <div class="w-full max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-6 sm:py-8 space-y-6">
    <div class="flex flex-col sm:flex-row sm:items-center gap-4 sm:gap-5 p-5 sm:p-6 rounded-2xl border border-zinc-200/80 dark:border-white/10 bg-card shadow-xs dark:shadow-none">
      <Avatar class="size-16 sm:size-20 ring-2 ring-primary/20 shrink-0">
        <AvatarImage
            v-if="user.avatarUrl"
            :src="user.avatarUrl"
            :alt="user.username"
        />
        <AvatarFallback class="text-xl font-bold bg-primary/15 text-primary">
          {{ initials }}
        </AvatarFallback>
      </Avatar>

      <div class="min-w-0 space-y-1.5">
        <h1 class="text-xl sm:text-2xl font-bold tracking-tight text-foreground truncate">
          {{ user.username }}
        </h1>

        <div v-if="user.roles?.length" class="flex flex-wrap gap-1.5">
          <Badge
              v-for="role in sortRoles(user.roles)"
              :key="role"
              variant="outline"
              class="rounded-full text-[11px] font-medium px-2.5 py-0.5"
              :class="formatRole(role).className"
          >
            {{ formatRole(role).label }}
          </Badge>
        </div>
      </div>
    </div>

    <Tabs v-model="activeTab" class="w-full space-y-5">
      <div class="max-w-full overflow-x-auto pb-0.5 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        <TabsList class="h-10 rounded-full bg-zinc-200/75 dark:bg-zinc-900 p-1 border border-zinc-200/60 dark:border-white/10 w-fit">
          <TabsTrigger
              value="general"
              class="h-8 rounded-full px-3.5 sm:px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground gap-1.5 cursor-pointer transition-all data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
          >
            <User class="size-3.5 shrink-0" />
            <span>Общие данные</span>
          </TabsTrigger>

          <TabsTrigger
              value="podcasts"
              class="h-8 rounded-full px-3.5 sm:px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground gap-1.5 cursor-pointer transition-all data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
          >
            <Mic class="size-3.5 shrink-0" />
            <span>Мои загрузки</span>
          </TabsTrigger>

          <TabsTrigger
              value="playlists"
              class="h-8 rounded-full px-3.5 sm:px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground gap-1.5 cursor-pointer transition-all data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
          >
            <ListMusic class="size-3.5 shrink-0" />
            <span>Плейлисты</span>
          </TabsTrigger>

          <TabsTrigger
              value="history"
              class="h-8 rounded-full px-3.5 sm:px-4 text-xs sm:text-sm font-medium text-zinc-600 dark:text-muted-foreground gap-1.5 cursor-pointer transition-all data-[state=active]:bg-white data-[state=active]:text-primary data-[state=active]:font-semibold data-[state=active]:shadow-sm data-[state=active]:ring-1 data-[state=active]:ring-zinc-300/70 dark:data-[state=active]:bg-zinc-800 dark:data-[state=active]:text-foreground dark:data-[state=active]:ring-white/10"
          >
            <History class="size-3.5 shrink-0" />
            <span>История</span>
          </TabsTrigger>
        </TabsList>
      </div>

      <TabsContent value="general" class="mt-0">
        <ProfileGeneralTab />
      </TabsContent>

      <TabsContent value="podcasts" class="mt-0">
        <ProfileUploadsTab  />
      </TabsContent>

      <TabsContent value="playlists" class="mt-0">
        <ProfilePlaylistsTab />
      </TabsContent>

      <TabsContent value="history" class="mt-0">
        <ProfileHistoryTab />
      </TabsContent>
    </Tabs>
  </div>
</template>