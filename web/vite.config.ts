import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { VitePWA } from 'vite-plugin-pwa'
import { apiProxy } from './vite-api-proxy'

export default defineConfig({
  plugins: [
    react(),
    apiProxy('http://localhost:8080'),
    VitePWA({
      registerType: 'autoUpdate',
      includeAssets: ['olive.svg'],
      manifest: {
        name: 'OliveSmart Maroc',
        short_name: 'OliveSmart',
        description: "Recommandation d'irrigation oléicole au Maroc",
        lang: 'fr',
        theme_color: '#4d7c0f',
        background_color: '#f8fafc',
        display: 'standalone',
        start_url: '/',
        icons: [{ src: 'olive.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any' }],
      },
      workbox: {
        globPatterns: ['**/*.{js,css,html,svg,woff2}'],
        navigateFallbackDenylist: [/^\/api/],
      },
    }),
  ],
  server: {
    port: 5173,
  },
})
