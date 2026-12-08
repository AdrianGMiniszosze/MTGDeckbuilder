import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const API_TARGET = 'http://localhost:8080';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 3000,
    strictPort: true,
    proxy: {
      '/api-proxy': {
        target: API_TARGET,
        changeOrigin: true,
        rewrite: (path) => path.replace(/^\/api-proxy/, ''),
        configure: (proxy) => {
          // The API scopes the refresh cookie to Path=/auth. Through the proxy the
          // browser sees /api-proxy/auth, so rewrite the cookie Path to match.
          proxy.on('proxyRes', (proxyRes) => {
            const header = proxyRes.headers['set-cookie'];
            if (!header) return;
            const cookies = Array.isArray(header) ? header : [header];
            proxyRes.headers['set-cookie'] = cookies.map((cookie) =>
              cookie.replace(/;\s*Path=\/auth(?=;|$)/i, '; Path=/api-proxy/auth'),
            );
          });
        },
      },
    },
  },
});
