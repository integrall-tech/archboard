import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Servidor das páginas de teste E2E (não entra no pacote publicado).
export default defineConfig({
  root: 'e2e',
  plugins: [react()],
  server: { port: 5179, strictPort: true },
  // Pré-otimiza o ECharts: descoberto no meio do teste, ele faria o Vite recarregar a página.
  optimizeDeps: { include: ['echarts/core', 'echarts/charts', 'echarts/components', 'echarts/renderers'] },
});
