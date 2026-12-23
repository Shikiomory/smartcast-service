<script setup lang="ts">
import { computed, ref } from 'vue'
import { Badge } from '@/components/ui/badge'
import { RouterLink } from 'vue-router'

const props = withDefaults(defineProps<{
  tags?: string[]
  limit?: number
}>(), {
  tags: () => [],
  limit: 3,
})

const expanded = ref(false)

const visibleTags = computed(() =>
    expanded.value
        ? props.tags
        : props.tags.slice(0, props.limit)
)

const hiddenCount = computed(() =>
    Math.max(0, props.tags.length - props.limit)
)
</script>

<template>
  <div
      v-if="tags.length"
      class="flex flex-wrap items-center gap-1.5"
  >
    <RouterLink
        v-for="tag in visibleTags"
        :key="tag"
        :to="{ name: 'home', query: { tag } }"
        class="inline-flex min-w-0 max-w-full"
        @click.stop
    >
      <Badge
          variant="secondary"
          class="max-w-full rounded-md px-2 py-0.5 text-[11px] font-normal cursor-pointer hover:bg-primary/10 hover:text-primary transition-colors"
      >
        <span class="truncate" :title="tag">
          {{ tag }}
        </span>
      </Badge>
    </RouterLink>

    <button
        v-if="hiddenCount > 0"
        type="button"
        :aria-expanded="expanded"
        class="text-[11px] font-medium text-muted-foreground hover:text-primary transition-colors cursor-pointer"
        @click.stop="expanded = !expanded"
    >
      {{ expanded ? 'Скрыть' : `+${hiddenCount}` }}
    </button>
  </div>
</template>