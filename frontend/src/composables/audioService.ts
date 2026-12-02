import {computed, ref} from "vue";
import { Howl } from "howler";
import type { MaterialDetails } from '../types/material'
import { request } from './api'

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
        timer = setInterval(getCurrentTime, 250)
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
}

function initAudio(url: string) {
    if (sound) {
        sound.stop()
        sound.unload()
        sound = null
    }
    sound = new Howl({
        src: [url],
        volume: volume.value,
        html5: true,
        onload: () => { duration.value = sound?.duration() ?? null },
        onplay: () => { startTimer(); isPlaying.value = true },
        onpause: () => { stopTimer(); isPlaying.value = false },
        onend: () => { stopTimer(); isPlaying.value = false; playNext() },
    });

}
async function playAudio(id?: number, fromQueue = false) {
    if (id && !fromQueue) {
        queue.value = []
    }

    if (id && currentAudioId.value !== id) {
        loading.value = true
        currentAudioId.value = id
        currentTime.value = 0
        duration.value = null

        try {
            const data = await request<MaterialDetails>(`/rest-api/public/materials/${id}`)

            if (data.audioUrl) {
                currentTitle.value = data.title
                initAudio(data.audioUrl)
            }
        } catch (error) {
            console.error("Ошибка загрузки аудио: ", error)
            return
        } finally {
            loading.value = false
        }
    }
    sound?.play();
}

function pauseAudio() {
    sound?.pause();
}

function playPauseAudio(id?: number) {
    const targetId = id || currentAudioId.value
    if (!targetId) return

    if (isPlaying.value && currentAudioId.value === targetId) {
        pauseAudio();
    } else {
        void playAudio(targetId, !id)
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
    sound?.seek(value)
    currentTime.value = value
}

function setVolume(value: number) {
    volume.value = Math.max(0, Math.min(1, value))
    sound?.volume(volume.value)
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
        formatTime,
    }
}