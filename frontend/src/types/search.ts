import type { Material } from './material'

export type SearchScope = 'ALL' | 'TITLE' | 'AUTHOR' | 'GENRE'
export type SearchSort = 'RELEVANCE' | 'NEWEST' | 'POPULAR'

export interface SearchPageResponse {
    content: Material[]
    totalElements: number
    totalPages: number
    number: number
    size: number
}