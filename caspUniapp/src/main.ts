import { createSSRApp } from 'vue'
import App from './App.vue'
import './styles/design-tokens.scss'
import './styles/casp-theme.scss'
import './styles/wd-desktop.scss'

export function createApp() {
  const app = createSSRApp(App)
  return {
    app,
  }
}
