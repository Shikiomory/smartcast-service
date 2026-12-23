export type UserRole = 'ADMIN' | 'MODERATOR' | 'AUTHOR' | 'USER'

export interface RoleConfig {
    label: string
    className: string
    priority: number
}

export const ROLE_CONFIG: Record<UserRole, RoleConfig> = {
    ADMIN: {
        label: 'Администратор',
        className: 'bg-primary/15 text-primary border-primary/25',
        priority: 1,
    },
    MODERATOR: {
        label: 'Модератор',
        className: 'bg-amber-500/15 text-amber-700 dark:text-amber-400 border-amber-500/25',
        priority: 2,
    },
    AUTHOR: {
        label: 'Автор',
        className: 'bg-sky-500/15 text-sky-700 dark:text-sky-400 border-sky-500/25',
        priority: 3,
    },
    USER: {
        label: 'Слушатель',
        className: 'bg-zinc-200/75 dark:bg-white/10 text-muted-foreground border-transparent',
        priority: 4,
    },
}

export function formatRole(role: string): RoleConfig {
    return (
        ROLE_CONFIG[role as UserRole] ?? {
            label: role,
            className: 'bg-zinc-200/75 dark:bg-white/10 text-muted-foreground border-transparent',
            priority: 99,
        }
    )
}

export function sortRoles(roles: string[]): string[] {
    return [...roles].sort((a, b) => formatRole(a).priority - formatRole(b).priority)
}