export type MaterialStatus =
    | 'DRAFT'
    | 'PROCESSING'
    | 'PROCESSING_ERROR'
    | 'PENDING_MODERATION'
    | 'PUBLISHED'
    | 'REJECTED'

export type MaterialType = 'PODCAST' | 'AUDIOBOOK'

export type ModerationAction = 'approve' | 'disapprove' | 'unpublish'

export type BadgeVariant = 'default' | 'secondary' | 'destructive' | 'outline'

export interface StatusConfig {
    label: string
    variant: BadgeVariant
}

export interface Category {
    id: number
    name: string
    description?: string | null
}

export interface Playlist {
    id: number
    name: string
    items: Material[]
    publiclyVisible: boolean
}

export interface PublicPlaylist {
    id: number
    name: string
    ownerName: string
    items: Material[]
}

export interface Material {
    id: number
    title: string
    description: string | null
    type: MaterialType
    status: MaterialStatus
    authorId: number
    authorName: string
    categoryId: number
    categoryName: string
    coverUrl: string | null
    durationMs: number | null
    linksExpireAt: string | null
}

export interface MaterialDetails extends Material {
    audioUrl: string | null
    audioContentType: string | null
    audioSizeBytes: number | null
}

export const STATUS_CONFIG: Record<MaterialStatus, StatusConfig> = {
    PUBLISHED: { label: 'Опубликовано', variant: 'default' },
    PROCESSING: { label: 'Обработка', variant: 'secondary' },
    PROCESSING_ERROR: { label: 'Ошибка обработки', variant: 'destructive' },
    PENDING_MODERATION: { label: 'На модерации', variant: 'secondary' },
    REJECTED: { label: 'Отклонено', variant: 'destructive' },
    DRAFT: { label: 'Черновик', variant: 'outline' },
}

export function formatStatus(status: string): StatusConfig {
    return STATUS_CONFIG[status as MaterialStatus] ?? { label: status, variant: 'outline' }
}

export interface SubtitleWord {
    word: string
    start: number
    end: number
    probability: number
}

export interface SubtitleDto {
    materialId: number
    sourceVersion: number
    language: string
    fullText: string
    words: SubtitleWord[]
}

export interface ListeningProgress {
    materialId: number
    positionMs: number
    lastListenedAt: string | null
}

export interface ListeningHistoryItem {
    material: Material
    positionMs: number
    lastListenedAt: string
}
