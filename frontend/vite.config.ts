import path from 'node:path';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');

  const identityTarget = env.VITE_IDENTITY_URL || 'http://localhost:8081';
  const catalogTarget = env.VITE_CATALOG_URL || 'http://localhost:8082';
  const borrowingTarget = env.VITE_BORROWING_URL || 'http://localhost:8083';
  const fineTarget = env.VITE_FINE_URL || 'http://localhost:8084';
  const notificationTarget = env.VITE_NOTIFICATION_URL || 'http://localhost:8085';

  return {
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: {
        '@': path.resolve(__dirname, './src'),
      },
    },
    build: {
      rollupOptions: {
        output: {
          manualChunks: {
            'vendor-react': ['react', 'react-dom', 'react-router-dom'],
            'vendor-data': ['@tanstack/react-query', 'axios'],
            'vendor-barcode': ['jsbarcode', 'qrcode.react'],
          },
        },
      },
    },
    server: {
      port: 5173,
      proxy: {
        '/api/authors': { target: catalogTarget, changeOrigin: true },
        '/api/auth/': { target: identityTarget, changeOrigin: true },
        '/api/patrons': { target: identityTarget, changeOrigin: true },
        '/api/cards': { target: identityTarget, changeOrigin: true },
        '/api/books': { target: catalogTarget, changeOrigin: true },
        '/api/copies': { target: catalogTarget, changeOrigin: true },
        '/api/categories': { target: catalogTarget, changeOrigin: true },
        '/api/circulation': { target: borrowingTarget, changeOrigin: true },
        '/api/loans': { target: borrowingTarget, changeOrigin: true },
        '/api/fines': { target: fineTarget, changeOrigin: true },
        '/api/notifications': { target: notificationTarget, changeOrigin: true },
      },
    },
  };
});
