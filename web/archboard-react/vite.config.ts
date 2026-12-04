import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

// Build de biblioteca (tarefa 1.1). React, Mantine e o que é dependência ficam de fora do pacote:
// o hospedeiro resolve e deduplica. As declarações saem do tsc (tsconfig.build.json).
export default defineConfig({
  plugins: [react()],
  build: {
    lib: { entry: 'src/index.ts', formats: ['es'], fileName: () => 'index.js' },
    sourcemap: true,
    emptyOutDir: true,
    rollupOptions: {
      external: (id) => !id.startsWith('.') && !id.startsWith('/') && !id.startsWith('\0'),
    },
  },
  test: {
    environment: 'happy-dom',
    globals: true,
    include: ['src/**/*.test.{ts,tsx}', 'test/**/*.test.{ts,tsx}'],
    setupFiles: ['test/setup.ts'],
    // Telas inteiras (editor, catálogo) passam de 5 s quando a máquina está ocupada; 15 s, como os testes
    // mais pesados já declaravam um a um.
    testTimeout: 15_000,
  },
});
