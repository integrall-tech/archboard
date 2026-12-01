// Organizar no canvas livre (add-free-canvas, tarefas 2.5 a 2.7): alinhar, distribuir, agrupar e ordem de
// camadas da seleção, no painel direito, como a seção "Organizar" da tela designer-canvas do protótipo.
// Cada botão é um comando (um passo de desfazer); os mesmos atalhos do palco valem pelo teclado.
import { Button, Group, Stack, Text, Tooltip } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import type { Dashboard } from '../../modelo';
import type { EditorStore } from '../store';
import { agruparWidgets, caixaDe, desagruparWidget, reordenarCamadas, setCanvasPlacements } from './comandos';
import { alinhar, distribuir, type Alinhamento, type Ordem } from './geometria';

interface Props {
  store: EditorStore;
  doc: Dashboard;
  selection: readonly string[];
  novoGrupoId: () => string;
}

const ALINHAMENTOS: Alinhamento[] = ['left', 'hcenter', 'right', 'top', 'vcenter', 'bottom'];
const ORDENS: Ordem[] = ['frente', 'tras', 'topo', 'fundo'];

export function Organizar({ store, doc, selection, novoGrupoId }: Props) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const ws = (doc.widgets ?? []).filter((w) => selection.includes(w.id) && !w.locked);
  // Alinhar e agrupar só entre irmãos (mesmo pai): as posições são relativas ao mesmo canto.
  const pai = ws[0]?.parent?.id;
  const irmaos = ws.filter((w) => w.parent?.id === pai);
  const caixas = new Map(irmaos.map((w) => [w.id, caixaDe(w)]));
  const paiW = pai ? (doc.widgets ?? []).find((w) => w.id === pai) : undefined;
  const area = paiW ? { w: caixaDe(paiW).w, h: caixaDe(paiW).h } : { w: doc.layout.width ?? 1920, h: doc.layout.height ?? 1080 };
  const grupos = irmaos.filter((w) => w.type === 'group');
  if (irmaos.length === 0) return null;
  const botao = (rotulo: string, testid: string, onClick: () => void, disabled = false) => (
    <Tooltip key={testid} label={rotulo} withArrow openDelay={300}>
      <Button size="compact-xs" variant="default" aria-label={rotulo} data-testid={testid} disabled={disabled} onClick={onClick}>
        {t(`${testid.replace('canvas-', 'editor.organizar.curto.')}`)}
      </Button>
    </Tooltip>
  );
  return (
    <Stack gap={6} data-testid="canvas-organizar">
      <Text size="xs" fw={600}>{t('editor.organizar.titulo')}</Text>
      <Group gap={4}>
        {ALINHAMENTOS.map((a) => botao(t(`editor.organizar.alinhar.${a}`), `canvas-alinhar-${a}`,
          () => store.execute(setCanvasPlacements(alinhar(caixas, a, area), 'editor.comando.alinhar'))))}
      </Group>
      <Group gap={4}>
        {(['h', 'v'] as const).map((e) => botao(t(`editor.organizar.distribuir.${e}`), `canvas-distribuir-${e}`,
          () => store.execute(setCanvasPlacements(distribuir(caixas, e), 'editor.comando.distribuir')), irmaos.length < 3))}
        {botao(t('editor.organizar.agrupar'), 'canvas-agrupar', () => {
          const id = novoGrupoId();
          store.execute(agruparWidgets(irmaos.map((w) => w.id), id));
          store.select([id]);
        }, irmaos.length < 2)}
        {botao(t('editor.organizar.desagrupar'), 'canvas-desagrupar', () => {
          grupos.forEach((g) => store.execute(desagruparWidget(g.id)));
          store.select([]);
        }, grupos.length === 0)}
      </Group>
      <Group gap={4}>
        {ORDENS.map((o) => botao(t(`editor.organizar.ordem.${o}`), `canvas-ordem-${o}`,
          () => store.execute(reordenarCamadas(irmaos.map((w) => w.id), o))))}
      </Group>
    </Stack>
  );
}
