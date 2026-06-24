import { createApp }  from 'vue'
import { createPinia } from 'pinia'
import PrimeVue        from 'primevue/config'
import ToastService    from 'primevue/toastservice'
import Tooltip         from 'primevue/tooltip'
import { definePreset } from '@primeuix/themes'
import Aura             from '@primeuix/themes/aura'
import 'primeicons/primeicons.css'

import App    from './App.vue'
import router from './router/index.js'
import { initKeycloak } from './services/keycloak.js'

// ── Chess Theme: Aura Dark + amber/gold primary ───────────────────────────
const ChessTheme = definePreset(Aura, {
  semantic: {
    primary: {
      50:  '{amber.50}',
      100: '{amber.100}',
      200: '{amber.200}',
      300: '{amber.300}',
      400: '{amber.400}',
      500: '{amber.500}',
      600: '{amber.600}',
      700: '{amber.700}',
      800: '{amber.800}',
      900: '{amber.900}',
      950: '{amber.950}'
    },
    // Warm dark surfaces (wood-like tone)
    colorScheme: {
      dark: {
        surface: {
          0:   '#ffffff',
          50:  '#faf9f7',
          100: '#f0ede8',
          200: '#d8d2c8',
          300: '#b8b0a4',
          400: '#8f8780',
          500: '#6b6460',
          600: '#4a4540',
          700: '#332f2b',
          800: '#242018',
          900: '#1a1712',
          950: '#0f0d0a'
        }
      }
    }
  }
})

const app = createApp(App)

app.use(createPinia())
app.use(router)

app.use(PrimeVue, {
  theme: {
    preset: ChessTheme,
    options: {
      darkModeSelector: '.chess-dark',   // applied on <html> in index.html
      cssLayer: false
    }
  }
})

app.use(ToastService)
app.directive('tooltip', Tooltip)

try {
  await initKeycloak()
} catch (e) {
  console.warn('[keycloak] unavailable, starting without auth:', e.message)
}
app.mount('#app')
