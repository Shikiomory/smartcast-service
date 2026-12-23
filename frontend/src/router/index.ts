import { createRouter, createWebHistory, type RouteRecordRaw } from "vue-router"
import { authService } from "../composables/authService"
import HomeView from "../components/HomeView.vue"
import Profile from "../components/Profile.vue"
import Upload from "../components/Upload.vue"
import Moderation from "../components/Moderation.vue"
import AdminView from "../components/AdminView.vue"

const { authStatus, isAuthenticated, isModerator, isAdmin } = authService()

const routes: RouteRecordRaw[] = [
    {
        path: "/",
        name: "home",
        component: HomeView,
        meta: { title: "Smartcast — Подкасты и аудиокниги" },
    },
    {
        path: "/profile",
        name: "profile",
        component: Profile,
        meta: { title: "Профиль — Smartcast", requiresAuth: true },
    },
    {
        path: "/upload",
        name: "upload",
        component: Upload,
        meta: { title: "Загрузка аудио — Smartcast", requiresAuth: true },
    },
    {
        path: "/moderation",
        name: "moderation",
        component: Moderation,
        meta: {
            title: "Модерация — Smartcast",
            requiresAuth: true,
            isModerator: true,
        },
    },
    {
        path: "/admin",
        name: "admin",
        component: AdminView,
        meta: {
            title: "Панель администратора — Smartcast",
            requiresAuth: true,
            isAdmin: true,
        },
    },
]

const router = createRouter({
    history: createWebHistory(),
    routes,
})

router.beforeEach(async (to) => {
    if (to.meta.requiresAuth) {
        if (!isAuthenticated()) {
            await authStatus()
        }

        if (!isAuthenticated()) {
            return { name: "home" }
        }

        if (to.meta.isModerator && !isModerator()) {
            return { name: "home" }
        }

        if (to.meta.isAdmin && !isAdmin()) {
            return { name: "home" }
        }
    }
})

router.afterEach((to, _from, failure) => {
    if (failure) return

    const title = to.meta.title
    document.title = typeof title === "string" && title.trim() ? title : "Smartcast"
})

export default router
