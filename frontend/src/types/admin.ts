export type RoleName = 'USER' | 'AUTHOR' | 'MODERATOR' | 'ADMIN'

export interface AdminUserDto {
    id: string
    username: string
    email: string | null
    firstName: string | null
    lastName: string | null
    roles: RoleName[]
    blocked: boolean
}

export interface ContentStatisticsDto {
    materialsTotal: number
    publishedMaterials: number
    pendingMaterials: number
    rejectedMaterials: number
    hiddenMaterials: number
    audioFiles: number
    coverFiles: number
    uploadedBytes: number
}

export interface HttpMetrics {
    minutes: number
    estimatedRequests: number | null
    requestsByStatus: Record<string, number>
}

export interface PrometheusSeriesItem {
    metric: Record<string, string>
    values: [number, string][]
}

export interface MetricSeries {
    name: string
    truncated: boolean
    series: PrometheusSeriesItem[]
}

export function formatBytes(bytes: number): string {
    if (!bytes || bytes <= 0) return '0 Б'
    const units = ['Б', 'КБ', 'МБ', 'ГБ', 'ТБ']
    const i = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1)
    const value = bytes / Math.pow(1024, i)
    return `${value >= 10 || i === 0 ? Math.round(value) : value.toFixed(1)} ${units[i]}`
}