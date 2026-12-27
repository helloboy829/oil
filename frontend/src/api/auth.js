import request from '../utils/request'

export const authApi = {
  // 登录
  login(data) {
    return request.post('/auth/login', data)
  },

  // 退出登录
  logout() {
    return request.post('/auth/logout')
  },

  // 验证 Token
  verify() {
    // 启动恢复登录时快速确认保存的 token；网络暂时不可用不应清除登录状态。
    return request.get('/auth/verify', {
      timeout: 3000,
      suppressErrorToast: true
    })
  }
}
