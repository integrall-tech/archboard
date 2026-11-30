// Gerenciador de filtros globais (tarefa 5.2; RFC-004, seção 1.2; spec designer, "Filtros globais sem
// blueprint"): cada filtro liga uma variável à barra de filtros e marca os widgets afetados. Marcar um
// widget liga o parâmetro do dataset dele à variável (`{{chave}}`), o que faz o visualizador recarregá-lo.
import { ActionIcon, Button, Checkbox, Group, Modal, Select, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard, DashboardWidget } from '../modelo';
import { addFilter, removeFilter, setFilterTarget } from './comandos';
import type { EditorStore } from './store';
import type { DatasetsState } from './useDatasets';
import { useLayerName } from './Camadas';
import { useStrongColor } from './cores';

interface Props {
  store: EditorStore;
  doc: Dashboard;
  datasets: DatasetsState;
  chrome: ThemeTokens;
  opened: boolean;
  onClose: () => void;
}

/** Próximo id livre `f<n>`. */
function nextFilterId(doc: Dashboard): string {
  const used = new Set((doc.filters ?? []).map((f) => f.id));
  let n = 1;
  while (used.has(`f${n}`)) n++;
  return `f${n}`;
}

export function Filtros({ store, doc, datasets, chrome, opened, onClose }: Props) {
  const { i18n } = useArchBoard();
  const t = i18n.t;
  const nameOf = useLayerName();
  const strong = useStrongColor();
  const filters = doc.filters ?? [];
  const free = (doc.variables ?? []).filter((v) => !filters.some((f) => f.variable === v.key));
  const withData = (doc.widgets ?? []).filter((w) => w.data?.dataset);
  const paramsOf = (w: DashboardWidget) =>
    datasets.status === 'ready' ? (datasets.list.find((d) => d.key === w.data!.dataset)?.params ?? []).map((p) => p.name) : [];

  return (
    <Modal opened={opened} onClose={onClose} title={t('editor.filtros.titulo')} size="lg"
      styles={{ content: { ['--mantine-color-dimmed' as string]: chrome.dimmed } }}>
      <Stack gap="md" data-testid="filters-manager">
        {filters.length === 0 && <Text size="sm" c="dimmed">{t('editor.filtros.nenhum')}</Text>}
        {filters.map((f) => {
          const variable = (doc.variables ?? []).find((v) => v.key === f.variable);
          const ref = `{{${f.variable}}}`;
          return (
            <Stack key={f.id} gap={6} data-filter={f.id} style={{ borderBottom: `1px solid ${chrome.border}`, paddingBottom: 8 }}>
              <Group justify="space-between">
                <Text size="sm" fw={600}>{typeof variable?.label === 'string' && variable.label ? variable.label : f.variable}
                  <Text span size="xs" c="dimmed"> · {f.variable} · {t('editor.filtros.afeta', { n: f.targets.length })}</Text>
                </Text>
                <ActionIcon variant="subtle" color="red" size="sm" aria-label={t('editor.filtros.excluir', { key: f.variable })}
                  onClick={() => store.execute(removeFilter(f.id))}><span aria-hidden>✕</span></ActionIcon>
              </Group>
              {withData.length === 0 && <Text size="xs" c="dimmed">{t('editor.filtros.sem-widgets')}</Text>}
              {withData.map((w) => {
                const params = paramsOf(w);
                const bound = Object.entries(w.data!.params ?? {}).find(([, v]) => v === ref)?.[0];
                const checked = f.targets.includes(w.id);
                const auto = params.includes(f.variable) ? f.variable : undefined;
                return (
                  <Group key={w.id} gap="xs" wrap="nowrap">
                    <Checkbox size="xs" style={{ flex: 1 }} label={`${nameOf(w)} · ${w.id}`} checked={checked}
                      onChange={(e) => store.execute(setFilterTarget(f.id, w.id, e.currentTarget.checked, e.currentTarget.checked ? auto : undefined))} />
                    {checked && (
                      <Select size="xs" w={150} aria-label={t('editor.filtros.parametro', { name: nameOf(w) })} placeholder={t('editor.filtros.escolha-parametro')}
                        data={params} value={bound ?? null}
                        onChange={(p) => p && store.execute(setFilterTarget(f.id, w.id, true, p))} />
                    )}
                  </Group>
                );
              })}
            </Stack>
          );
        })}
        <Group gap="xs">
          <Select size="xs" placeholder={t('editor.filtros.nova-variavel')} aria-label={t('editor.filtros.nova-variavel')}
            data={free.map((v) => v.key)} value={null} disabled={free.length === 0}
            onChange={(key) => key && store.execute(addFilter({ id: nextFilterId(doc), variable: key, targets: [] }))} />
          {free.length === 0 && (doc.variables ?? []).length === 0 && <Text size="xs" c="dimmed">{t('editor.filtros.crie-variavel')}</Text>}
        </Group>
        <Group justify="flex-end"><Button size="xs" color={strong} autoContrast onClick={onClose}>{t('editor.fechar')}</Button></Group>
      </Stack>
    </Modal>
  );
}
