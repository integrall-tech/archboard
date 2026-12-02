// Posição, tamanho e rotação do widget no canvas (add-free-canvas, tarefa 3.3; contrato de telas,
// `prop-x` e `prop-y` da tela designer-canvas). Cada campo grava ao sair ou com Enter: um passo de desfazer.
import { useEffect, useState } from 'react';
import { Group, NumberInput, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { DashboardWidget } from '../../modelo';
import type { EditorStore } from '../store';
import { caixaDe, setCanvasPlacements } from './comandos';
import { normalizarAngulo, type Caixa } from './geometria';

type Campo = 'x' | 'y' | 'w' | 'h' | 'rotation';

export function PosicaoNoCanvas({ store, widget }: { store: EditorStore; widget: DashboardWidget }) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const atual = caixaDe(widget);
  const campo = (nome: Campo, rotulo: string, testid?: string, min?: number) => (
    <CampoNumero key={nome} rotulo={rotulo} testid={testid} valor={atual[nome] ?? 0} min={min} disabled={widget.locked}
      onCommit={(v) => {
        const nova: Caixa = { ...atual, [nome]: nome === 'rotation' ? normalizarAngulo(v) : v };
        store.execute(setCanvasPlacements(new Map([[widget.id, nova]]), nome === 'rotation' ? 'editor.comando.girar' : 'editor.comando.mover'));
      }} />
  );
  return (
    <Stack gap={4} data-testid="canvas-position">
      <Text size="xs" fw={600}>{t('editor.posicao-canvas.titulo')}{widget.parent ? ` · ${t('editor.posicao.relativa')}` : ''}</Text>
      <Group gap={4} grow>
        {campo('x', 'X', 'prop-x')}
        {campo('y', 'Y', 'prop-y')}
      </Group>
      <Group gap={4} grow>
        {campo('w', t('editor.posicao.largura'), 'prop-w', 8)}
        {campo('h', t('editor.posicao.altura'), 'prop-h', 8)}
        {campo('rotation', t('editor.posicao.rotacao'), 'prop-rotation')}
      </Group>
    </Stack>
  );
}

/** Campo numérico que só grava ao sair ou com Enter, e acompanha o valor quando ele muda por fora. */
function CampoNumero({ rotulo, testid, valor, min, disabled, onCommit }: {
  rotulo: string; testid?: string; valor: number; min?: number; disabled?: boolean; onCommit: (v: number) => void;
}) {
  const [texto, setTexto] = useState<number | string>(valor);
  useEffect(() => setTexto(valor), [valor]);
  const gravar = () => {
    const v = typeof texto === 'number' ? texto : Number(texto);
    if (!Number.isFinite(v) || v === valor) { setTexto(valor); return; }
    onCommit(Math.round(min !== undefined ? Math.max(min, v) : v));
  };
  return (
    <NumberInput size="xs" label={rotulo} data-testid={testid} value={texto} min={min} disabled={disabled} allowDecimal={false}
      onChange={setTexto} onBlur={gravar} onKeyDown={(e) => { if (e.key === 'Enter') gravar(); }} />
  );
}
