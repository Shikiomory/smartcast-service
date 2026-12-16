import { ref } from 'vue'
import { apiClient, request } from './api'
import { authService } from './authService'
import type { ListeningProgress, ListeningHistoryItem } from '../types/material'

const { user } = authService()
export const historyRevision = ref(0)
const pending = new Map<string, Promise<void>>()

function activeUser(): string | null {
    return user.value.isAuthenticated ? user.value.username : null
}

export async function getListeningProgress(id: number): Promise<number> {
    const owner = activeUser()
    if (!owner) return 0
    try {
        // Wait for a save from the previous playback of this track.
        await pending.get(`${owner}:${id}`)
        if (activeUser() !== owner) return 0
        const progress = await request<ListeningProgress>(`/rest-api/user/progress/${id}`, { timeout: 5000 })
        return activeUser() === owner ? progress.positionMs / 1000 : 0
    } catch (error) {
        console.warn('Не удалось восстановить прогресс:', error)
        return 0
    }
}

export function saveListeningProgress(id: number, seconds: number, owner: string): Promise<void> {
    if (activeUser() !== owner || !Number.isFinite(seconds) || seconds < 0) return Promise.resolve()
    const key = `${owner}:${id}`
    const positionMs = Math.round(seconds * 1000)
    const previous = pending.get(key)
    const send = async () => {
        if (activeUser() !== owner) return
        try {
            // keepalive lets an already dispatched save finish when the page closes.
            const base = (apiClient.defaults.baseURL ?? '').replace(/\/$/, '')
            const response = await fetch(`${base}/rest-api/user/progress/${id}`, {
                method: 'PUT',
                credentials: 'include',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ positionMs }),
                keepalive: true,
                signal: AbortSignal.timeout(5000),
            })
            if (!response.ok) throw new Error(`HTTP ${response.status}`)
            if (activeUser() === owner) historyRevision.value++
        } catch (error) {
            console.warn('Не удалось сохранить прогресс:', error)
        }
    }
    // Serialize updates for the same track so an older request cannot overwrite a newer one.
    const task = previous ? previous.then(send) : send()
    pending.set(key, task)
    void task.finally(() => {
        if (pending.get(key) === task) pending.delete(key)
    })
    return task
}

export function getListeningHistory() {
    return request<ListeningHistoryItem[]>('/rest-api/user/history')
}
