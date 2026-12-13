import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

const BACKEND = 'http://localhost:8080';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    // Same-origin in dev: REST and STOMP/SockJS go through the Vite server to Spring Boot.
    proxy: {
      '/api': BACKEND,
      '/ws-game': { target: BACKEND, ws: true },
    },
  },
});
