import {ref} from "vue";
import { request } from "./api";

export interface UserState {
    isAuthenticated: boolean;
    id: number | null;
    username: string;
    email: string;
    firstName: string;
    lastName: string;
    roles: string[];
    avatarUrl: string | null;
}

interface AuthResponse {
    id: number;
    username: string;
    email: string;
    firstName: string;
    lastName: string;
    roles: string[];
    avatarUrl?: string | null;
}

const backendUrl = import.meta.env.VITE_API_URL || "http://localhost:8080";
const user = ref<UserState>({
    isAuthenticated: false,
    id: null,
    avatarUrl: null,
    username: "",
    email: "",
    firstName: "",
    lastName: "",
    roles: [],
})

async function authStatus() {
    try {
        const data = await request<AuthResponse>("/rest-api/auth/status");
        user.value = {
            isAuthenticated: true,
            id: data.id ?? null,
            username: data.username ?? "",
            email: data.email ?? "",
            firstName: data.firstName ?? "",
            lastName: data.lastName ?? "",
            roles: Array.isArray(data.roles) ? data.roles : [],
            avatarUrl: data.avatarUrl ?? null,
        }
    } catch (error) {
        console.log("Ошибка проверки авторизации: " + error);
        resetAuth()
    }
}

function hasRole(role: string): boolean {
    const roles = user.value?.roles;
    return Boolean(user.value?.isAuthenticated && Array.isArray(roles) && roles.includes(role));
}

function isAuthenticated() {
    return user.value.isAuthenticated
}


// function hasAnyRole(...roles: string[]): boolean {
//     return user.value.isAuthenticated && roles.some(role => user.value.roles.includes(role));
// }

function isModerator(): boolean {
    return hasRole("MODERATOR");
}

function isAdmin(): boolean {
    return hasRole("ADMIN");
}

async function registration() {
    window.location.href = backendUrl + "/rest-api/auth/login";
}

async function login() {
    window.location.href = backendUrl + "/rest-api/auth/login";
}

async function logout() {
    resetAuth()
    window.location.href = backendUrl + "/rest-api/auth/logout";
}

function resetAuth() {
    user.value = {
        isAuthenticated: false,
        id: null,
        avatarUrl: null,
        username: "",
        email: "",
        firstName: "",
        lastName: "",
        roles: []
    }
}

async function refreshProfile() {
    const data = await request<AuthResponse>(
        "/rest-api/user/profile"
    );

    user.value = {
        ...user.value,
        isAuthenticated: true,
        id: data.id ?? null,
        username: data.username ?? "",
        email: data.email ?? "",
        firstName: data.firstName ?? "",
        lastName: data.lastName ?? "",
        roles: Array.isArray(data.roles) ? data.roles : [],
        avatarUrl: data.avatarUrl ?? null,
    };
}

export function authService() {
    return {
        user,
        isAuthenticated,
        isModerator,
        isAdmin,
        authStatus,
        refreshProfile,
        login,
        registration,
        logout,
    }
}
