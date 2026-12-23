export type MaterialStatus =
    | 'DRAFT'
    | 'UPLOADING'
    | 'PROCESSING'
    | 'PROCESSING_ERROR'
    | 'PENDING_MODERATION'
    | 'PUBLISHED'
    | 'REJECTED'
    | 'HIDDEN'
    | 'DELETED'

export type MaterialType = 'PODCAST' | 'AUDIOBOOK'

export type ModerationAction = 'approve' | 'disapprove' | 'unpublish'

export type BadgeVariant = 'default' | 'secondary' | 'destructive' | 'outline'

export interface StatusConfig {
    label: string
    variant: BadgeVariant
    className?: string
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
    tags?: string[]
}

export interface MaterialDetails extends Material {
    audioUrl: string | null
    audioContentType: string | null
    audioSizeBytes: number | null
}


export const STATUS_CONFIG: Record<MaterialStatus, StatusConfig> = {
    DRAFT: {
        label: 'Черновик',
        variant: 'outline',
    },
    UPLOADING: {
        label: 'Загрузка',
        variant: 'outline',
        className: 'bg-violet-500/15 text-violet-700 dark:text-violet-400 border-violet-500/25',
    },
    PROCESSING: {
        label: 'Обработка',
        variant: 'outline',
        className: 'bg-amber-500/15 text-amber-700 dark:text-amber-400 border-amber-500/25',
    },
    PROCESSING_ERROR: {
        label: 'Ошибка обработки',
        variant: 'destructive',
    },
    PENDING_MODERATION: {
        label: 'На модерации',
        variant: 'outline',
        className: 'bg-sky-500/15 text-sky-700 dark:text-sky-400 border-sky-500/25',
    },
    PUBLISHED: {
        label: 'Опубликовано',
        variant: 'outline',
        className: 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-400 border-emerald-500/25',
    },
    REJECTED: {
        label: 'Отклонено',
        variant: 'destructive',
    },
    HIDDEN: {
        label: 'Скрыто',
        variant: 'secondary',
        className: 'text-muted-foreground',
    },
    DELETED: {
        label: 'Удалено',
        variant: 'outline',
        className: 'text-muted-foreground line-through',
    },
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

export function canEditMaterial(status: MaterialStatus): boolean {
    return (
        status === 'DRAFT' ||
        status === 'PROCESSING_ERROR' ||
        status === 'PENDING_MODERATION' ||
        status === 'PUBLISHED' ||
        status === 'REJECTED'
    )
}

export function canDeleteMaterial(status: MaterialStatus): boolean {
    return (
        status === 'DRAFT' ||
        status === 'PROCESSING_ERROR' ||
        status === 'PENDING_MODERATION' ||
        status === 'PUBLISHED' ||
        status === 'REJECTED' ||
        status === 'HIDDEN'
    )
}

export function requiresAudioReplacement(status: MaterialStatus): boolean {
    return status === 'PROCESSING_ERROR'
}

export interface PageResponse<T> {
    items: T[]
    page: number
    size: number
    totalElements: number
    totalPages: number
}