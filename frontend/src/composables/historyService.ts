import { ref } from 'vue'
import { request } from './api'
import { authService } from './authService'
import type { ListeningHistoryItem, ListeningProgress } from '../types/material'

const { isAuthenticated } = authService()

const SAVE_INTERVAL_MS = 10_000
const SEEK_DEBOUNCE_MS = 600

const history = ref<ListeningHistoryItem[]>([])
const loading = ref(false)
const error = ref<string | null>(null)

let latestHistoryRequestId = 0
const pendingSaves = new Map<number, Promise<void>>()

let activeTrack: { id: number; getPosition: () => number } | null = null
let seekTimer: ReturnType<typeof setTimeout> | null = null
let lastSavedAt = 0
let lastFlushKey = ''
let inFlightFlush: Promise<void> = Promise.resolve()

function clearSeekTimer() {
    if (seekTimer) {
        clearTimeout(seekTimer)
        seekTimer = null
    }
}

function clearHistory() {
    latestHistoryRequestId++
    stopTracking()
    history.value = []
    loading.value = false
    error.value = null
}

async function loadHistory(silent = false) {
    if (!isAuthenticated()) {
        clearHistory()
        return
    }

    const requestId = ++latestHistoryRequestId
    if (!silent) loading.value = true
    error.value = null

    try {
        const data = await request<ListeningHistoryItem[]>('/rest-api/user/history')
        if (requestId === latestHistoryRequestId) {
            history.value = data
        }
    } catch (err) {
        if (requestId === latestHistoryRequestId) {
            error.value = err instanceof Error ? err.message : 'Не удалось загрузить историю прослушиваний'
        }
    } finally {
        if (requestId === latestHistoryRequestId) {
            loading.value = false
        }
    }
}

async function getProgress(materialId: number): Promise<number> {
    if (!isAuthenticated()) return 0

    try {
        await pendingSaves.get(materialId)
        const progress = await request<ListeningProgress>(`/rest-api/user/progress/${materialId}`)
        return progress.positionMs / 1000
    } catch (err) {
        console.warn('Не удалось получить прогресс прослушивания:', err)
        return 0
    }
}

function saveProgress(materialId: number, seconds: number): Promise<void> {
    if (!isAuthenticated() || !Number.isFinite(seconds) || seconds < 0) {
        return Promise.resolve()
    }

    const positionMs = Math.round(seconds * 1000)
    const previous = pendingSaves.get(materialId)

    const task = (previous ?? Promise.resolve())
        .then(() =>
            request<void>(`/rest-api/user/progress/${materialId}`, {
                method: 'PUT',
                data: { positionMs },
            })
        )
        .catch((err) => {
            console.warn('Не удалось сохранить прогресс прослушивания:', err)
        })
        .finally(() => {
            if (pendingSaves.get(materialId) === task) {
                pendingSaves.delete(materialId)
            }
        })

    pendingSaves.set(materialId, task)
    return task
}

function startTracking(materialId: number, getPosition: () => number) {
    clearSeekTimer()
    activeTrack = { id: materialId, getPosition }
    lastSavedAt = Date.now()
    const initialPos = getPosition()
    lastFlushKey = Number.isFinite(initialPos) ? `${materialId}:${Math.round(initialPos * 1000)}` : ''
}

function stopTracking() {
    clearSeekTimer()
    activeTrack = null
    lastFlushKey = ''
}

function trackTick(seconds: number) {
    if (activeTrack && Date.now() - lastSavedAt >= SAVE_INTERVAL_MS) {
        void flushProgress(seconds)
    }
}

function trackSeek(seconds: number) {
    if (!activeTrack) return
    clearSeekTimer()
    seekTimer = setTimeout(() => {
        void flushProgress(seconds)
    }, SEEK_DEBOUNCE_MS)
}

function flushProgress(explicitSeconds?: number): Promise<void> {
    clearSeekTimer()
    if (!activeTrack) return inFlightFlush

    const { id, getPosition } = activeTrack
    const seconds = explicitSeconds ?? getPosition()
    if (!Number.isFinite(seconds) || seconds < 0) return inFlightFlush

    const flushKey = `${id}:${Math.round(seconds * 1000)}`
    if (flushKey === lastFlushKey) return inFlightFlush

    lastFlushKey = flushKey
    lastSavedAt = Date.now()
    inFlightFlush = saveProgress(id, seconds)
    return inFlightFlush
}

if (typeof document !== 'undefined') {
    document.addEventListener('visibilitychange', () => {
        if (document.visibilityState === 'hidden') {
            void flushProgress()
        }
    })
}

export function historyService() {
    return {
        history,
        loading,
        error,
        loadHistory,
        getProgress,
        saveProgress,
        startTracking,
        stopTracking,
        trackTick,
        trackSeek,
        flushProgress,
        clearHistory,
    }
}