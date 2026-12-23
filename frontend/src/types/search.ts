export type SearchItemType = 'TITLE' | 'AUTHOR' | 'GENRE' | 'TAG'
export type SearchScope = 'ALL' | SearchItemType

export interface SearchItem {
    type: SearchItemType
    id: number
    name: string
}

export interface SearchPageResponse {
    items: SearchItem[]
    page: number
    size: number
    totalElements: number
    totalPages: number
}