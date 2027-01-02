import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { session } from './api/session'
import { App } from './app'
import './styles.css'
import { applyTheme, savedTheme } from './ui/theme'

applyTheme(savedTheme())
// Loading the page again drops everything this tab had read, so the next person starts with nothing of the last one's.
session.onSignedOutElsewhere(() => window.location.assign(import.meta.env.BASE_URL))
createRoot(document.getElementById('root')!).render(<StrictMode><App /></StrictMode>)
