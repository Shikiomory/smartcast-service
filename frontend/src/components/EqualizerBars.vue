<script setup lang="ts">
withDefaults(
    defineProps<{
      active?: boolean
      size?: 'sm' | 'md'
    }>(),
    {
      active: true,
      size: 'sm',
    },
)
</script>

<template>
  <span
      class="eq-bars inline-flex items-end shrink-0"
      :class="[
      size === 'md' ? 'h-[18px] gap-[3px]' : 'h-3 gap-[2px]',
      { 'is-active': active, 'is-md': size === 'md' },
    ]"
      aria-hidden="true"
  >
    <span class="eq-bar" />
    <span class="eq-bar" />
    <span class="eq-bar" />
    <span class="eq-bar" />
  </span>
</template>

<style scoped>
.eq-bar {
  width: 2px;
  border-radius: 9999px;
  background-color: currentColor;
  transition: height 0.25s ease;
}

.eq-bars.is-md .eq-bar {
  width: 3px;
}

.eq-bar:nth-child(1) { height: 32%; }
.eq-bar:nth-child(2) { height: 58%; }
.eq-bar:nth-child(3) { height: 40%; }
.eq-bar:nth-child(4) { height: 26%; }

.eq-bars.is-active .eq-bar:nth-child(1) {
  animation: eq-1 1.85s ease-in-out infinite;
}
.eq-bars.is-active .eq-bar:nth-child(2) {
  animation: eq-2 1.55s ease-in-out infinite;
}
.eq-bars.is-active .eq-bar:nth-child(3) {
  animation: eq-3 2.1s ease-in-out infinite;
}
.eq-bars.is-active .eq-bar:nth-child(4) {
  animation: eq-4 1.7s ease-in-out infinite;
}

@keyframes eq-1 {
  0%, 100% { height: 28%; }
  20% { height: 78%; }
  45% { height: 42%; }
  70% { height: 94%; }
  85% { height: 52%; }
}

@keyframes eq-2 {
  0%, 100% { height: 62%; }
  18% { height: 28%; }
  42% { height: 100%; }
  68% { height: 44%; }
  88% { height: 80%; }
}

@keyframes eq-3 {
  0%, 100% { height: 38%; }
  25% { height: 90%; }
  52% { height: 24%; }
  76% { height: 72%; }
  90% { height: 34%; }
}

@keyframes eq-4 {
  0%, 100% { height: 24%; }
  22% { height: 64%; }
  48% { height: 88%; }
  66% { height: 36%; }
  84% { height: 54%; }
}

@media (prefers-reduced-motion: reduce) {
  .eq-bars.is-active .eq-bar {
    animation: none;
  }
}
</style>