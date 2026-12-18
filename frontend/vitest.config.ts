import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

// Vitest still runs on Vite under the hood; Next.js is only the app build.
export default defineConfig({
  plugins: [react()],
  test: {
    environment: 'jsdom',
    setupFiles: './src/test/setup.ts',
  },
})
