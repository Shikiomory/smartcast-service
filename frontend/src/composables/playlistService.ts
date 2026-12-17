import { ref } from 'vue'
import { request } from './api'
import type { Playlist } from '../types/material'

const playlists = ref<Playlist[]>([])
const loading = ref(false)
export const playlistRevision = ref(0)

function upsertPlaylist(updated: Playlist) {
    const index = playlists.value.findIndex((p) => p.id === updated.id)
    if (index !== -1) {
        playlists.value[index] = updated
    } else {
        playlists.value.push(updated)
    }
    playlistRevision.value++
}

async function loadPlaylists() {
    loading.value = true
    try {
        playlists.value = await request<Playlist[]>('/rest-api/user/playlists')
    } finally {
        loading.value = false
    }
}

async function createPlaylist(name: string) {
    const created = await request<Playlist>('/rest-api/user/playlists', {
        method: 'POST',
        data: { name: name.trim() },
    })
    playlists.value.push(created)
    return created
}

async function renamePlaylist(id: number, name: string) {
    const updated = await request<Playlist>(`/rest-api/user/playlists/${id}`, {
        method: 'PATCH',
        data: { name: name.trim() },
    })
    upsertPlaylist(updated)
    return updated
}

async function updateVisibility(id: number, publiclyVisible: boolean) {
    const updated = await request<Playlist>(`/rest-api/user/playlists/${id}/visibility`, {
        method: 'PATCH',
        data: { publiclyVisible },
    })
    upsertPlaylist(updated)
    return updated
}

async function deletePlaylist(id: number) {
    await request<void>(`/rest-api/user/playlists/${id}`, {
        method: 'DELETE',
    })
    playlists.value = playlists.value.filter((p) => p.id !== id)
    playlistRevision.value++
}

async function addItem(playlistId: number, materialId: number) {
    const updated = await request<Playlist>(`/rest-api/user/playlists/${playlistId}/items`, {
        method: 'POST',
        data: { materialId },
    })
    upsertPlaylist(updated)
    return updated
}

async function removeItem(playlistId: number, materialId: number) {
    const updated = await request<Playlist>(`/rest-api/user/playlists/${playlistId}/items/${materialId}`, {
        method: 'DELETE',
    })
    upsertPlaylist(updated)
    return updated
}

function hasItem(playlist: Playlist, materialId: number): boolean {
    return playlist.items.some((item) => item.id === materialId)
}

async function toggleItem(playlistId: number, materialId: number) {
    const playlist = playlists.value.find((p) => p.id === playlistId)
    if (!playlist) return

    if (hasItem(playlist, materialId)) {
        return removeItem(playlistId, materialId)
    }
    return addItem(playlistId, materialId)
}

async function reorderItems(playlistId: number, materialIds: number[]) {
    const updated = await request<Playlist>(`/rest-api/user/playlists/${playlistId}/items/order`, {
        method: 'PUT',
        data: { materialIds },
    })
    upsertPlaylist(updated)
    return updated
}

function clearPlaylists() {
    playlists.value = []
}

export function playlistService() {
    return {
        playlists,
        loading,
        loadPlaylists,
        createPlaylist,
        renamePlaylist,
        updateVisibility,
        deletePlaylist,
        addItem,
        removeItem,
        hasItem,
        toggleItem,
        reorderItems,
        clearPlaylists,
    }
}