import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { Toaster } from 'react-hot-toast'
import './index.css'
import App from './App.jsx'
import { MotionConfig } from 'framer-motion'
import './theme'
import { AuthProvider } from './context/AuthContext.jsx'

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <MotionConfig reducedMotion="user">
          <App />
        </MotionConfig>
        <Toaster
          position="top-right"
          toastOptions={{ style: { background: 'var(--toast-bg)', color: 'var(--toast-text)' } }}
        />
      </AuthProvider>
    </BrowserRouter>
  </StrictMode>
)