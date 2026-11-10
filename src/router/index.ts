// import { createRouter, createWebHistory } from "vue-router";

// const backendRoutes = [
//   {
//     path: "/",
//     component: () => import("../views/login.vue"),
//   },
//   {
//     path: "/register",
//     component: () => import("../views/register.vue"),
//   },
//   {
//     path: "/chat",
//     component: () => import("../views/chat.vue"),
//   },
// ];
// const router = createRouter({
//   history: createWebHistory(),
//   routes: backendRoutes,
// });
// // 全局前置路由守卫
// router.beforeEach((to, from, next) => {
//   // 获取本地 Token
//   const token = localStorage.getItem("token");

//   // 需要登录，但是没有 Token
//   if (to.meta.requiresAuth && !token) {
//     next("/");
//     return;
//   }

//   // 已经登录，却访问登录或注册页面
//   if (
//     !to.meta.requiresAuth &&
//     token &&
//     (to.path === "/" || to.path === "/register")
//   ) {
//     next("/chat");
//     return;
//   }

//   next();
// });

// export default router;

import { createRouter, createWebHistory } from "vue-router";

const backendRoutes = [
  {
    path: "/",
    component: () => import("../views/login.vue"),
    meta: {
      requiresAuth: false,
    },
  },
  {
    path: "/register",
    component: () => import("../views/register.vue"),
    meta: {
      requiresAuth: false,
    },
  },
  {
    path: "/chat",
    component: () => import("../views/chat.vue"),
    meta: {
      requiresAuth: true,
    },
  },
];

const router = createRouter({
  history: createWebHistory(),
  routes: backendRoutes,
});

// 全局前置路由守卫
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem("token");

  // 未登录，禁止访问需要登录的页面
  if (to.meta.requiresAuth && !token) {
    next("/");
    return;
  }

  // 已登录，不允许返回登录和注册页面
  if (
    !to.meta.requiresAuth &&
    token &&
    (to.path === "/" || to.path === "/register")
  ) {
    next("/chat");
    return;
  }

  next();
});

export default router;
