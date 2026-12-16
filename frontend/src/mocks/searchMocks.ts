// import type { Material } from '../types/material'
import type { SearchItem, SearchPageResponse, SearchScope } from '../types/search'

// function createMockMaterial(id: number, title: string, authorName: string, categoryName: string, durationMs: number,
//                             description: string | null = null, type: Material['type'] = 'PODCAST'): Material {
//     return {
//         id, title, description, type, status: 'PUBLISHED', authorId: id, authorName,
//         categoryId: 1, categoryName, coverUrl: null, durationMs, linksExpireAt: null,
//     }
// }

const MOCK_ITEMS: SearchItem[] = [
    { type: 'TITLE', id: 101, name: 'Всё о Java: экосистема, Spring Boot и JVM' },
    { type: 'TITLE', id: 102, name: 'Как устроен Elasticsearch под капотом' },
    { type: 'TITLE', id: 103, name: 'Инквизитор Эйзенхорн: обзор цикла Warhammer 40k' },
    { type: 'TITLE', id: 104, name: 'Квантовая физика простыми словами' },
    { type: 'TITLE', id: 105, name: 'История Древнего Рима: от республики к империи' },
    { type: 'TITLE', id: 106, name: 'Vue 3 и TypeScript: архитектура больших приложений' },
    { type: 'TITLE', id: 107, name: 'Нейробиология сна и памяти' },
    { type: 'TITLE', id: 108, name: 'Зачем пивовару нюхать скунса?' },
    { type: 'TITLE', id: 109, name: 'Kafka и микросервисы без боли' },
    { type: 'TITLE', id: 110, name: 'Тайны космических телескопов: от Хаббла до Уэбба' },
    { type: 'TITLE', id: 111, name: 'Как запустить свой первый IT-стартап' },
    { type: 'TITLE', id: 112, name: 'Разбор саундтреков Ханса Циммера' },
    { type: 'TITLE', id: 113, name: 'Docker и Kubernetes для разработчика' },
    { type: 'TITLE', id: 114, name: 'Эпоха Великих географических открытий' },
    { type: 'TITLE', id: 115, name: 'Продуктовый дизайн и UX-исследования' },
    { type: 'TITLE', id: 116, name: 'Как снимали «Дюну» Дени Вильнёва' },
    { type: 'TITLE', id: 117, name: 'Алгоритмы и структуры данных на собеседованиях' },
    { type: 'TITLE', id: 118, name: 'Генетика и редактирование генома CRISPR' },

    { type: 'AUTHOR', id: 1, name: 'Люди и код' },
    { type: 'AUTHOR', id: 2, name: 'Алексей Смирнов' },
    { type: 'AUTHOR', id: 3, name: 'Практическая светлая магия' },
    { type: 'AUTHOR', id: 4, name: 'Мария Иванова' },
    { type: 'AUTHOR', id: 5, name: 'Дмитрий Волков' },
    { type: 'AUTHOR', id: 6, name: 'Два пива, пжлст!' },
    { type: 'AUTHOR', id: 7, name: 'Елена Соколова' },
    { type: 'AUTHOR', id: 8, name: 'Кино и звук' },

    { type: 'GENRE', id: 1, name: 'Технологии' },
    { type: 'GENRE', id: 2, name: 'Книги' },
    { type: 'GENRE', id: 3, name: 'Наука' },
    { type: 'GENRE', id: 4, name: 'История' },
    { type: 'GENRE', id: 5, name: 'Научпоп' },
    { type: 'GENRE', id: 6, name: 'Бизнес' },
    { type: 'GENRE', id: 7, name: 'Кино' },
]

export function runMockSearch(
    q: string,
    currentScope: SearchScope,
    currentPage: number,
    size: number,
): SearchPageResponse {
    const lower = q.toLowerCase()

    const filtered = MOCK_ITEMS.filter((item) => {
        const matchesScope = currentScope === 'ALL' || item.type === currentScope
        return matchesScope && item.name.toLowerCase().includes(lower)
    })

    const start = currentPage * size
    return {
        items: filtered.slice(start, start + size),
        page: currentPage,
        size,
        totalElements: filtered.length,
        totalPages: Math.ceil(filtered.length / size),
    }
}