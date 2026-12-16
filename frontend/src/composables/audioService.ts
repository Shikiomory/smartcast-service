import {computed, ref} from "vue";
import { Howl } from "howler";
import type { MaterialDetails } from '../types/material'
import { request } from './api'
import { authService } from './authService'
import { getListeningProgress, saveListeningProgress } from './listeningHistory'

const isPlaying = ref(false)
const volume = ref(1.0)
const duration = ref<number | null>(null)
const currentTime = ref<number | null>(null)
const currentAudioId = ref<number | null>(null)
const currentTitle = ref('')
const loading = ref(false)
const queue = ref<number[]>([])

let sound: Howl | null = null;
let timer: number | null = null;
let previousVolume = 1.0;
const { user } = authService()
const SAVE_INTERVAL_MS = 10_000
let loadSequence = 0
let trackStarted = false
let trackEnded = false
let trackOwner: string | null = null
let lastSavedAt = 0
let seekSaveTimer: ReturnType<typeof setTimeout> | null = null

function cancelSeekSave() {
    if (seekSaveTimer !== null) clearTimeout(seekSaveTimer)
    seekSaveTimer = null
}

function flushProgress(position?: number): Promise<void> {
    cancelSeekSave()
    const id = currentAudioId.value
    if (!trackStarted || !trackOwner || id === null || !sound) return Promise.resolve()
    const seconds = position ?? sound.seek()
    if (typeof seconds !== 'number') return Promise.resolve()
    lastSavedAt = Date.now()
    return saveListeningProgress(id, trackEnded ? (duration.value ?? seconds) : seconds, trackOwner)
}

// Save when a tab becomes hidden (including many refresh/close situations).
document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') void flushProgress()
})

const currentIndex = computed(() => {
    if (!currentAudioId.value) return -1
    return queue.value.indexOf(currentAudioId.value)
})

const hasNext = computed(() => {
    return currentIndex.value !== -1 && currentIndex.value < queue.value.length - 1
})

const hasPrev = computed(() => {
    return currentIndex.value > 0
})

function startTimer() {
    if (!timer) {
        timer = setInterval(getCurrentTime, 75)
    }
}

function stopTimer() {
    if (timer) {
        clearInterval(timer);
    }
    timer = null;
}

function getCurrentTime() {
    currentTime.value = sound?.seek() ?? null;
    if (Date.now() - lastSavedAt >= SAVE_INTERVAL_MS) {
        lastSavedAt = Date.now()
        void flushProgress()
    }
}

function releaseAudio() {
    stopTimer()
    cancelSeekSave()
    const oldSound = sound
    sound = null
    oldSound?.unload()
    isPlaying.value = false
    trackStarted = false
    trackEnded = false
    trackOwner = null
}

function initAudio(data: MaterialDetails, startPosition: number, owner: string | null) {
    if (!data.audioUrl) return
    const nextSound = new Howl({
        src: [data.audioUrl],
        volume: volume.value,
        html5: true,
        onload: () => {
            if (sound !== nextSound) return
            const length = nextSound.duration()
            duration.value = length
            // A completed track starts from the beginning on the next listen.
            const savedDuration = data.durationMs ? data.durationMs / 1000 : length
            const resumeAt = startPosition >= Math.min(length, savedDuration)
                ? 0 : Math.max(0, startPosition)
            if (resumeAt > 0) nextSound.seek(resumeAt)
            currentTime.value = resumeAt
            loading.value = false
            nextSound.play()
        },
        onplay: () => {
            if (sound !== nextSound) return
            trackStarted = true
            trackEnded = false
            startTimer()
            isPlaying.value = true
            currentTime.value = nextSound.seek()
            void flushProgress()
        },
        onpause: () => {
            if (sound !== nextSound) return
            stopTimer()
            isPlaying.value = false
            currentTime.value = nextSound.seek()
            void flushProgress()
        },
        onend: () => {
            if (sound !== nextSound) return
            stopTimer()
            isPlaying.value = false
            trackEnded = true
            currentTime.value = nextSound.duration()
            void flushProgress(currentTime.value)
            playNext()
        },
        onloaderror: () => {
            if (sound !== nextSound) return
            releaseAudio()
            currentAudioId.value = null
            currentTime.value = null
            duration.value = null
            loading.value = false
        },
        onplayerror: () => {
            if (sound !== nextSound) return
            loading.value = false
            isPlaying.value = false
        },
    })
    sound = nextSound
    trackOwner = data.status === 'PUBLISHED' ? owner : null
}

async function playAudio(id?: number, fromQueue = false, preloaded?: MaterialDetails) {
    if (id && !fromQueue) {
        queue.value = []
    }

    if (id && currentAudioId.value !== id) {
        void flushProgress()
        releaseAudio()
        const sequence = ++loadSequence
        loading.value = true
        currentAudioId.value = id
        currentTime.value = 0
        currentTitle.value = ''
        duration.value = null

        try {
            const data = preloaded ?? await request<MaterialDetails>(`/rest-api/public/materials/${id}`)
            const owner = user.value.isAuthenticated ? user.value.username : null
            const resumeAt = owner && data.status === 'PUBLISHED' ? await getListeningProgress(id) : 0
            if (sequence !== loadSequence) return
            if (!data.audioUrl) throw new Error('Аудиофайл недоступен')
            currentTitle.value = data.title
            initAudio(data, resumeAt, owner)
        } catch (error) {
            if (sequence !== loadSequence) return
            console.error("Ошибка загрузки аудио: ", error)
            releaseAudio()
            currentAudioId.value = null
            currentTime.value = null
            loading.value = false
        }
        return
    }
    if (loading.value || sound?.playing()) return
    if (trackEnded) {
        sound?.seek(0)
        currentTime.value = 0
        trackEnded = false
    }
    sound?.play();
}

function pauseAudio() {
    sound?.pause();
}

function playPauseAudio(id?: number, preloaded?: MaterialDetails) {
    const targetId = id || currentAudioId.value
    if (!targetId) return

    if (isPlaying.value && currentAudioId.value === targetId) {
        pauseAudio();
    } else {
        const keepQueue = !id && !preloaded
        void playAudio(targetId, keepQueue, preloaded)
    }
}

//плейлисты
function playPlaylist(ids: number[], startId?: number) {
    if (!ids.length) return
    queue.value = [...ids]
    const targetId = startId && ids.includes(startId) ? startId : ids[0]
    void playAudio(targetId, true)
}

function playNext() {
    if (!hasNext.value) return
    const nextId = queue.value[currentIndex.value + 1]
    void playAudio(nextId, true)
}

function playPrev() {
    if ((currentTime.value ?? 0) > 3) {
        seekAudio(0)
        return
    }
    if (!hasPrev.value) return
    const prevId = queue.value[currentIndex.value - 1]
    void playAudio(prevId, true)
}


function seekAudio(value: number) {
    if (!sound || loading.value || !Number.isFinite(value)) return
    const target = Math.max(0, Math.min(duration.value ?? value, value))
    trackEnded = false
    sound.seek(target)
    currentTime.value = target
    // Avoid sending a request for every intermediate slider movement.
    cancelSeekSave()
    seekSaveTimer = setTimeout(() => void flushProgress(target), 600)
}

function setVolume(value: number) {
    const clamped = Math.max(0, Math.min(1, value))
    volume.value = clamped
    if (clamped > 0) {
        previousVolume = clamped
    }
    sound?.volume(clamped)
}

function toggleMute() {
    if (volume.value > 0) {
        previousVolume = volume.value
        setVolume(0)
    } else {
        setVolume(previousVolume || 0.5)
    }
}

function formatTime(value: number | null) {
    if (value || value === 0) {
        const mins = Math.floor(value / 60);
        const secs = Math.floor(value % 60);
        const formattedSecs = secs < 10 ? `0${secs}` : secs;
        return `${mins}:${formattedSecs}`;
    }
    return "-:-"
}

export function audioService() {
    return {
        isPlaying,
        volume,
        duration,
        currentTime,
        currentAudioId,
        currentTitle,
        loading,
        queue,
        hasNext,
        hasPrev,
        playAudio,
        playPlaylist,
        playNext,
        playPrev,
        playPauseAudio,
        pauseAudio,
        seekAudio,
        setVolume,
        toggleMute,
        formatTime,
        flushProgress,
    }
}