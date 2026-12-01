import { afterEach } from 'vitest';
import { cleanup } from '@testing-library/react';

// O Mantine consulta matchMedia e o ResizeObserver; garante os dois no ambiente de teste.
if (!window.matchMedia) {
  window.matchMedia = (query: string) => ({
    matches: false, media: query, onchange: null,
    addListener: () => {}, removeListener: () => {},
    addEventListener: () => {}, removeEventListener: () => {}, dispatchEvent: () => false,
  }) as MediaQueryList;
}

// O ambiente de teste não mede elementos: todo elemento observado informa este tamanho.
export const TAMANHO_DE_TESTE = { width: 320, height: 200 };
(window as unknown as { ResizeObserver: unknown }).ResizeObserver = class {
  constructor(private readonly cb: ResizeObserverCallback) {}
  observe(target: Element) {
    const { width, height } = TAMANHO_DE_TESTE;
    const rect = { x: 0, y: 0, top: 0, left: 0, right: width, bottom: height, width, height };
    queueMicrotask(() => this.cb([{ target, contentRect: rect } as unknown as ResizeObserverEntry], this as unknown as ResizeObserver));
  }
  unobserve() {}
  disconnect() {}
};

afterEach(() => cleanup());

// O Textarea com autosize do Mantine escuta document.fonts, que o happy-dom não tem.
if (!(document as unknown as { fonts?: unknown }).fonts) {
  Object.defineProperty(document, 'fonts', {
    configurable: true,
    value: { addEventListener() {}, removeEventListener() {}, ready: Promise.resolve() },
  });
}
