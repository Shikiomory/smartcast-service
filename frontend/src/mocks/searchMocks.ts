import type { Material } from '../types/material'
import type { SearchPageResponse, SearchScope, SearchSort } from '../types/search'

function createMockMaterial(id: number, title: string, authorName: string, categoryName: string, durationMs: number,
                            description: string | null = null, type: Material['type'] = 'PODCAST'): Material {
    return {
        id, title, description, type, status: 'PUBLISHED', authorId: id, authorName,
        categoryId: 1, categoryName, coverUrl: null, durationMs, linksExpireAt: null,
    }
}

const MOCK_MATERIALS: Material[] = [
    createMockMaterial(101, 'Всё о Java: экосистема, Spring Boot и JVM', 'Люди и код', 'Технологии', 4414000, 'Разбор устройства JVM и современной разработки на Spring Boot.'),
    createMockMaterial(102, 'Как устроен Elasticsearch под капотом', 'Алексей Смирнов', 'Технологии', 2850000, 'Инвертированные индексы, шарды и полнотекстовый поиск.'),
    createMockMaterial(103, 'Инквизитор Эйзенхорн: обзор цикла Warhammer 40k', 'Практическая светлая магия', 'Книги', 695000, 'Разбор трилогии Дэна Абнетта.', 'AUDIOBOOK'),
    createMockMaterial(104, 'Квантовая физика простыми словами', 'Мария Иванова', 'Наука', 3120000),
    createMockMaterial(105, 'История Древнего Рима: от республики к империи', 'Дмитрий Волков', 'История', 3900000, null, 'AUDIOBOOK'),
    createMockMaterial(106, 'Vue 3 и TypeScript: архитектура больших приложений', 'Алексей Смирнов', 'Технологии', 2410000),
    createMockMaterial(107, 'Нейробиология сна и памяти', 'Мария Иванова', 'Наука', 1980000),
    createMockMaterial(108, 'Зачем пивовару нюхать скунса?', 'Два пива, пжлст!', 'Научпоп', 4180000),
    createMockMaterial(109, 'Kafka и микросервисы без боли', 'Люди и код', 'Технологии', 3340000),
    createMockMaterial(110, 'Тайны космических телескопов: от Хаббла до Уэбба', 'Мария Иванова', 'Наука', 2760000),
    createMockMaterial(111, 'Как запустить свой первый IT-стартап', 'Елена Соколова', 'Бизнес', 2290000),
    createMockMaterial(112, 'Разбор саундтреков Ханса Циммера', 'Кино и звук', 'Кино', 1840000),
    createMockMaterial(113, 'Docker и Kubernetes для разработчика', 'Алексей Смирнов', 'Технологии', 3600000),
    createMockMaterial(114, 'Эпоха Великих географических открытий', 'Дмитрий Волков', 'История', 3150000, null, 'AUDIOBOOK'),
    createMockMaterial(115, 'Продуктовый дизайн и UX-исследования', 'Елена Соколова', 'Бизнес', 2050000),
    createMockMaterial(116, 'Как снимали «Дюну» Дени Вильнёва', 'Кино и звук', 'Кино', 2940000),
    createMockMaterial(117, 'Алгоритмы и структуры данных на собеседованиях', 'Люди и код', 'Технологии', 3720000),
    createMockMaterial(118, 'Генетика и редактирование генома CRISPR', 'Мария Иванова', 'Наука', 2580000),
]

export function runMockSearch(q: string, currentScope: SearchScope, currentSort: SearchSort, currentPage: number, size: number): SearchPageResponse {
    const lower = q.toLowerCase()

    const filtered = MOCK_MATERIALS.filter((item) => {
        const title = item.title.toLowerCase()
        const author = item.authorName.toLowerCase()
        const genre = item.categoryName.toLowerCase()
        const description = item.description?.toLowerCase() ?? ''

        if (currentScope === 'TITLE') return title.includes(lower)
        if (currentScope === 'AUTHOR') return author.includes(lower)
        if (currentScope === 'GENRE') return genre.includes(lower)
        return (
            title.includes(lower) ||
            author.includes(lower) ||
            genre.includes(lower) ||
            description.includes(lower)
        )
    })

    const sorted = [...filtered]
    if (currentSort === 'NEWEST') {
        sorted.sort((a, b) => b.id - a.id)
    } else if (currentSort === 'POPULAR') {
        sorted.sort((a, b) => (b.durationMs ?? 0) - (a.durationMs ?? 0))
    }

    const start = currentPage * size
    return {
        content: sorted.slice(start, start + size),
        totalElements: sorted.length,
        totalPages: Math.ceil(sorted.length / size),
        number: currentPage,
        size,
    }
}