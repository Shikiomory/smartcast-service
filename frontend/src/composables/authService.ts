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
}

interface AuthResponse {
    id: number;
    username: string;
    email: string;
    firstName: string;
    lastName: string;
    roles: string[];
}

const backendUrl = import.meta.env.VITE_API_URL || "http://localhost:8080";
const user = ref<UserState>({
    isAuthenticated: false,
    id: null,
    username: "",
    email: "",
    firstName: "",
    lastName: "",
    roles: []
})

async function authStatus() {
    try {
        const data = await request<AuthResponse>("/rest-api/auth/status");
        user.value = {
            isAuthenticated: true,
            id: data.id,
            username: data.username,
            email: data.email,
            firstName: data.firstName,
            lastName: data.lastName,
            roles: data.roles,
        }
    } catch (error) {
        console.log("Ошибка проверки авторизации: " + error);
        resetAuth()
    }
}

function isAuthenticated() {
    return user.value.isAuthenticated
}

function hasRole(role: string): boolean {
    return user.value.isAuthenticated && user.value.roles.includes(role);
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
        username: "",
        email: "",
        firstName: "",
        lastName: "",
        roles: []
    }
}

export function authService() {
    return {
        user,
        isAuthenticated,
        isModerator,
        isAdmin,
        authStatus,
        login,
        registration,
        logout,
    }
}