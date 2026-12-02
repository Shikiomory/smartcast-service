import axios from "axios";

const baseURL = (import.meta.env.VITE_API_URL || 'http://localhost:8080')

export class ApiError extends Error {
    readonly status: number

    constructor(status: number, message: string) {
        super(message)
        this.name = 'ApiError'
        this.status = status
    }
}

const defaultMessages: Record<number, string> = {
    400: 'Некорректные параметры запроса.',
    401: 'Сессия завершена. Войдите в аккаунт заново.',
    403: 'Недостаточно прав для выполнения действия.',
    404: 'Материал не найден или был удалён.',
    409: 'Статус материала уже изменился. Обновите список.',
}

export const apiClient = axios.create({
    baseURL,
    withCredentials: true,
})

apiClient.interceptors.response.use(
    (response) => response,
    (error) => {
        const status = error.response?.status || 500
        const serverData = error.response?.data

        const message = serverData?.detail ||
            serverData?.message ||
            defaultMessages[status] ||
            error.message ||
            'Ошибка при связи с сервером'
        return Promise.reject(new ApiError(status, message))
    }
)

export async function request<T>(url: string, options = {}): Promise<T> {
    const response = await apiClient({
        url,
        ...options,
    })
    return response.data
}