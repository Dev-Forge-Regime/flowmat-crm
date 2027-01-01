import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { App } from './app'
import './styles.css'
import { applyTheme, savedTheme } from './ui/theme'

applyTheme(savedTheme())
createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>)
