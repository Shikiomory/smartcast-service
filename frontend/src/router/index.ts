import {createRouter, createWebHistory, type RouteRecordRaw} from "vue-router"
import {authService} from "../composables/authService";
const {authStatus, isAuthenticated, isModerator} = authService()

import HomeView from "../components/HomeView.vue";
import Profile from "../components/Profile.vue";
import Upload from "../components/Upload.vue";
import Moderation from "../components/Moderation.vue";

const routes: RouteRecordRaw[] = [
    {
        path: '/',
        name: 'home',
        component: HomeView,
    },
    {
        path: '/profile',
        name: 'profile',
        component: Profile,
        meta: {
            requiresAuth: true,
        }
    },
    {
        path: '/upload',
        name: 'upload',
        component: Upload,
        meta: {
            requiresAuth: true,
        }
    },
    {
        path: '/moderation',
        name: 'moderation',
        component: Moderation,
        meta: {
            requiresAuth: true,
            isModerator: true,
        }
    }
]

const router = createRouter({
    history: createWebHistory(),
    routes
})

router.beforeEach(async (to) => {
    if (to.meta.requiresAuth) {
        if (!isAuthenticated()){
            await authStatus();
        }

        if (!isAuthenticated()) {
            return {name: 'home'}
        }

        if (to.meta.isModerator && !isModerator()) {
            return {name: 'home'}
        }
    }
})
export default router