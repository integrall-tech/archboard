// Aplicação web do modo serviço (ADR-027). O pacote React entra pelo dist, como num hospedeiro; React e Mantine
// ficam com uma cópia só.
import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  resolve: { dedupe: ['react', 'react-dom', '@mantine/core', '@mantine/hooks'] },
  build: { outDir: 'dist', emptyOutDir: true, rollupOptions: { input: { main: 'index.html', telao: 'telao.html', embed: 'embed.html', desenho: 'desenho.html' } } },
  server: { proxy: { '/api': 'http://localhost:8080', '/config.json': 'http://localhost:8080' } },
  test: { environment: 'happy-dom', globals: true },
});
