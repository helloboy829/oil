import { defineStore } from 'pinia'
import { ref } from 'vue'
import { authApi } from '@/api/auth'

export const useAuthStore = defineStore('auth', () => {
  // 是否为管理员模式
  const isAdmin = ref(false)

  // Token
  const token = ref(localStorage.getItem('admin_token') || '')

  // 用户信息
  const userInfo = ref(null)

  // 登录
  function login(tokenValue, user) {
    token.value = tokenValue
    isAdmin.value = true
    userInfo.value = user
    localStorage.setItem('admin_token', tokenValue)
  }

  // 退出
  function logout() {
    token.value = ''
    isAdmin.value = false
    userInfo.value = null
    localStorage.removeItem('admin_token')
  }

  // 初始化：验证保存的 token 后再恢复管理员状态
  async function initAuth() {
    const savedToken = localStorage.getItem('admin_token')
    if (!savedToken) return

    token.value = savedToken
    try {
      const res = await authApi.verify()
      if (res.data === true) {
        isAdmin.value = true
      } else {
        logout()
      }
    } catch {
      // 验证服务暂时不可达时保留现有会话；3 秒超时后应用仍会正常启动。
      isAdmin.value = true
      console.warn('暂时无法验证已保存的管理员登录状态，保留当前会话')
    }
  }

  return {
    isAdmin,
    token,
    userInfo,
    login,
    logout,
    initAuth
  }
})
