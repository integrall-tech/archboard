// Console de depuração do blueprint na pré-visualização do editor (add-blueprint, tarefa 4.3). Mostra o que o
// motor fez em cada disparo: passos (nó, porta e valor), erros de expressão e o nó em que um disparo passou do
// limite de passos (spec blueprint, "Execução limitada"). Só na pré-visualização: o visualizador não mostra console.
import { Button, Group, ScrollArea, Text } from '@mantine/core';
import type { MotorLog } from '../../blueprint/motor';
import { useArchBoard } from '../../provider/ArchBoardProvider';

/** Linhas guardadas: as mais antigas saem, para um temporizador não encher a memória da pré-visualização. */
export const CONSOLE_MAX_LINES = 200;

/** Acrescenta uma linha, mantendo só as `CONSOLE_MAX_LINES` mais recentes. */
export function appendLog(lines: readonly MotorLog[], entry: MotorLog): MotorLog[] {
  const next = [...lines, entry];
  return next.length > CONSOLE_MAX_LINES ? next.slice(next.length - CONSOLE_MAX_LINES) : next;
}

const VALOR_MAX = 120;

function valorCurto(v: unknown): string {
  const s = JSON.stringify(v) ?? 'null';
  return s.length > VALOR_MAX ? `${s.slice(0, VALOR_MAX - 1)}…` : s;
}

export function ConsoleDeDepuracao({ lines, onClear }: { lines: readonly MotorLog[]; onClear: () => void }) {
  const { i18n } = useArchBoard();
  const texto = (l: MotorLog): string => {
    switch (l.type) {
      case 'step':
        return i18n.t('blueprint.console.passo', { disparo: l.trigger, no: l.node, porta: l.port, valor: valorCurto(l.value) });
      case 'error':
        return i18n.t('blueprint.console.erro', { disparo: l.trigger, no: l.node,
          motivo: i18n.t(`blueprint.expressao.motivo.${l.reason}`), posicao: (l.position ?? 0) + 1 });
      case 'limit':
        return i18n.t('blueprint.console.limite', { disparo: l.trigger, no: l.node, limite: l.limit });
    }
  };
  return (
    <section data-testid="blueprint-console" aria-label={i18n.t('blueprint.console.titulo')}
      style={{ borderTop: '1px solid var(--mantine-color-default-border)', marginTop: 8, paddingTop: 8 }}>
      <Group justify="space-between" mb={4}>
        <Text size="sm" fw={600}>{i18n.t('blueprint.console.titulo')}</Text>
        <Button size="compact-xs" variant="subtle" onClick={onClear} disabled={lines.length === 0}>{i18n.t('blueprint.console.limpar')}</Button>
      </Group>
      <ScrollArea.Autosize mah={180}>
        {lines.length === 0
          ? <Text size="xs" c="dimmed">{i18n.t('blueprint.console.vazio')}</Text>
          : (
            <ol role="log" aria-live="polite" style={{ margin: 0, paddingLeft: 0, listStyle: 'none', fontFamily: 'var(--mantine-font-family-monospace)', fontSize: 12 }}>
              {lines.map((l, i) => (
                <li key={i} data-type={l.type} style={{ color: l.type === 'step' ? undefined : 'var(--mantine-color-red-text)' }}>{texto(l)}</li>
              ))}
            </ol>
          )}
      </ScrollArea.Autosize>
    </section>
  );
}
