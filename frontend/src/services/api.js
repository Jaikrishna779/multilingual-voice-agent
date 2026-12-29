import axios from 'axios'

const apiBase = import.meta.env.VITE_API_BASE_URL || ''

const api = axios.create({
  baseURL: `${apiBase}/api`,
  headers: { 'Content-Type': 'application/json' },
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('va_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (res) => res,
  (err) => {
    if (err.response && err.response.status === 401) {
      console.warn('Backend returned 401. Start local backend with APP_REQUIRE_AUTH=false for login-free dev mode.')
    }
    return Promise.reject(err)
  }
)

export default api
