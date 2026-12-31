import axios from 'axios'

const api = axios.create({
  // Render's free service can take a while to wake from sleep. Allow the
  // first authentication request enough time to complete instead of leaving
  // the sign-in screen waiting indefinitely.
  baseURL: (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\\/+$/, ''),
  timeout: 120000,
})

// Attach the JWT to every request
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

// Log the user out when the token is rejected
api.interceptors.response.use(
  (res) => res,
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('token')
      localStorage.removeItem('user')
      if (window.location.pathname !== '/login') window.location.href = '/login'
    }
    return Promise.reject(error)
  }
)

export default api
