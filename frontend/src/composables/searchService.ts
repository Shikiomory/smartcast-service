import { computed, ref, watch } from 'vue'
import { request, ApiError } from './api'
import { runMockSearch } from '../mocks/searchMocks'
import type { Material } from '../types/material'
import type { SearchPageResponse, SearchScope, SearchSort } from '../types/search'

export type { SearchPageResponse, SearchScope, SearchSort }

const USE_MOCK = true
const PAGE_SIZE = 8

const query = ref('')
const scope = ref<SearchScope>('ALL')
const sort = ref<SearchSort>('RELEVANCE')
const page = ref(0)

const results = ref<Material[]>([])
const totalElements = ref(0)
const totalPages = ref(0)
const loading = ref(false)
const loadingMore = ref(false)
const error = ref<string | null>(null)

const isSearching = computed(() => query.value.trim().length > 0)
const hasMore = computed(() => page.value + 1 < totalPages.value)

let debounceTimer: ReturnType<typeof setTimeout> | null = null
let latestRequestId = 0

async function executeSearch(append = false) {
    const trimmed = query.value.trim()
    const requestId = ++latestRequestId

    if (!trimmed) {
        results.value = []
        totalElements.value = 0
        totalPages.value = 0
        error.value = null
        loading.value = false
        loadingMore.value = false
        return
    }

    if (append) {
        loadingMore.value = true
    } else {
        loading.value = true
    }
    error.value = null

    try {
        let data: SearchPageResponse

        if (USE_MOCK) {
            await new Promise((resolve) => setTimeout(resolve, 200))
            data = runMockSearch(trimmed, scope.value, sort.value, page.value, PAGE_SIZE)
        } else {
            data = await request<SearchPageResponse>('/rest-api/public/search', {
                params: {
                    q: trimmed,
                    scope: scope.value,
                    sort: sort.value,
                    page: page.value,
                    size: PAGE_SIZE,
                },
            })
        }

        if (requestId !== latestRequestId) return

        results.value = append ? [...results.value, ...data.content] : data.content
        totalElements.value = data.totalElements
        totalPages.value = data.totalPages
    } catch (err) {
        if (requestId !== latestRequestId) return
        error.value = err instanceof ApiError ? err.message : 'Ошибка при выполнении поиска'
        if (!append) {
            results.value = []
            totalElements.value = 0
            totalPages.value = 0
        }
    } finally {
        if (requestId === latestRequestId) {
            loading.value = false
            loadingMore.value = false
        }
    }
}

watch(query, () => {
    page.value = 0
    loadingMore.value = false
    if (debounceTimer) clearTimeout(debounceTimer)

    if (!query.value.trim()) {
        executeSearch(false)
        return
    }

    loading.value = true
    debounceTimer = setTimeout(() => executeSearch(false), 350)
})

watch([scope, sort], () => {
    page.value = 0
    loadingMore.value = false
    if (debounceTimer) clearTimeout(debounceTimer)
    if (isSearching.value) executeSearch(false)
})

function setPage(newPage: number) {
    if (newPage < 0 || newPage >= totalPages.value) return
    page.value = newPage
    if (debounceTimer) clearTimeout(debounceTimer)
    if (isSearching.value) executeSearch()
}

function loadMore() {
    if (loading.value || loadingMore.value || !hasMore.value || !isSearching.value) return
    page.value += 1
    executeSearch(true)
}

function clearSearch() {
    page.value = 0
    loadingMore.value = false
    query.value = ''
    scope.value = 'ALL'
    sort.value = 'RELEVANCE'
}

export function searchService() {
    return {
        query,
        scope,
        sort,
        page,
        results,
        totalElements,
        totalPages,
        hasMore,
        loading,
        loadingMore,
        error,
        isSearching,
        setPage,
        loadMore,
        executeSearch,
        clearSearch,
    }
}