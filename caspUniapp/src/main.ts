import { createSSRApp } from 'vue'
import App from './App.vue'
import './styles/casp-theme.scss'

export function createApp() {
  const app = createSSRApp(App)
  return {
    app,
  }
}
