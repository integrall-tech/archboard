// Diálogo de publicação (tarefas 6.2 e 6.3; spec designer, "Publicação validada e com destino" e
// "Destinos da publicação"). Grava o rascunho, valida (contrato dos widgets aqui; documento e regras do
// tenant no núcleo) e só então pede os destinos: papel, usuário e slot, sugeridos pelo `TargetDirectory`
// do hospedeiro ou digitados quando não há diretório. Um problema na lista leva ao widget.
import { useEffect, useRef, useState } from 'react';
import { ActionIcon, Autocomplete, Button, Group, Loader, Stack, Text, UnstyledButton } from '@mantine/core';
import { Dialogo } from '../telas/Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import { UnsavedDraftError } from './salvamento';
import { ArchBoardProblem } from '../api/problema';
import type { DatasetInfo, Release, ReleaseTarget, TargetKind, TargetOption } from '../api/tipos';
import type { ThemeTokens } from '../contrato/widget';
import type { Dashboard } from '../modelo';
import { problemsFromViolations, validateForPublish, type Problem } from './validacao';
import { useLayerName } from './Camadas';
import { useStrongColor } from './cores';

interface Props {
  opened: boolean;
  onClose: () => void;
  doc: Dashboard;
  dashboardId: string;
  datasets: readonly DatasetInfo[] | undefined;
  chrome: ThemeTokens;
  saveNow: () => Promise<void>;
  /** Slots do tenant (`publish.slots`), sugeridos junto com os do diretório. */
  slots?: readonly string[];
  /** Clique num problema: seleciona o widget no editor. */
  onGoTo: (widgetId: string) => void;
  onPublished: (release: Release) => void;
}

type Phase = { name: 'checking' } | { name: 'problems'; problems: Problem[] } | { name: 'targets' } | { name: 'done'; release: Release };

const EMPTY: ReleaseTarget = { role: '', userId: '', slot: '' };
const clean = (s: string | null | undefined) => (s ?? '').trim() || null;

const NO_SLOTS: readonly string[] = [];

/** Campo de destino: sugestões do diretório do hospedeiro e, no slot, as do tenant; aceita o que for digitado. */
function CampoDestino({ kind, value, onChange, label, extra = NO_SLOTS }: {
  kind: TargetKind; value: string; onChange: (v: string) => void; label: string; extra?: readonly string[];
}) {
  const { api } = useArchBoard();
  const [options, setOptions] = useState<TargetOption[]>([]);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  useEffect(() => {
    const controller = new AbortController();
    clearTimeout(timer.current);
    timer.current = setTimeout(() => {
      api.searchTargets(kind, value.trim(), { signal: controller.signal }).then(setOptions, () => setOptions([]));
    }, 200);
    return () => { clearTimeout(timer.current); controller.abort(); };
  }, [api, kind, value]);
  // O Autocomplete grava o texto da opção: os dados são os valores, e o nome legível vem no desenho da opção.
  const labels = new Map(options.map((o) => [o.value, o.label === o.value ? o.value : `${o.label} · ${o.value}`]));
  const query = value.trim().toLowerCase();
  for (const s of extra) if (!labels.has(s) && s.toLowerCase().includes(query)) labels.set(s, s);
  // Sem a sugestão idêntica ao texto do campo: com o valor completo, a lista ficava aberta por cima do botão de publicar.
  const data = [...labels.keys()].filter((k) => k.toLowerCase() !== query);
  return <Autocomplete size="xs" style={{ flex: 1 }} label={label} value={value} data={data} filter={({ options: o }) => o}
    renderOption={({ option }) => labels.get(option.value) ?? option.value} onChange={onChange} />;
}

export function Publicacao({ opened, onClose, doc, dashboardId, datasets, chrome, saveNow, slots, onGoTo, onPublished }: Props) {
  const { api, i18n, widgets: registry } = useArchBoard();
  const t = i18n.t;
  const nameOf = useLayerName();
  const strong = useStrongColor();
  const [phase, setPhase] = useState<Phase>({ name: 'checking' });
  const [targets, setTargets] = useState<ReleaseTarget[]>([EMPTY]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const docRef = useRef(doc);
  docRef.current = doc;

  useEffect(() => {
    if (!opened) return;
    let live = true;
    setPhase({ name: 'checking' });
    setError(null);
    setTargets([EMPTY]);
    (async () => {
      try {
        await saveNow();
      } catch (e) {
        if (live) { setError(e); setPhase({ name: 'problems', problems: [] }); }
        return;
      }
      const problems = validateForPublish(docRef.current, registry, datasets);
      if (live) setPhase(problems.length > 0 ? { name: 'problems', problems } : { name: 'targets' });
    })();
    return () => { live = false; };
  }, [opened, saveNow, registry, datasets]);

  const valid = targets.map((x) => ({ slot: clean(x.slot), role: clean(x.role), userId: clean(x.userId) })).filter((x) => x.slot || x.role || x.userId);
  const publish = async () => {
    setBusy(true);
    setError(null);
    try {
      const release = await api.publish(dashboardId, valid);
      setPhase({ name: 'done', release });
      onPublished(release);
    } catch (e) {
      const violations = e instanceof ArchBoardProblem ? e.extensions.violations : undefined;
      if (Array.isArray(violations) && violations.length > 0) setPhase({ name: 'problems', problems: problemsFromViolations(docRef.current, violations) });
      setError(e);
    } finally {
      setBusy(false);
    }
  };
  const widgetName = (id: string) => {
    const w = (doc.widgets ?? []).find((x) => x.id === id);
    return w ? nameOf(w) : id;
  };

  return (
    <Dialogo opened={opened} onClose={onClose} title={t('editor.publicar.titulo')} size="lg">
      <Stack gap="sm" data-testid="publish-dialog">
        {error !== null && <Text size="sm" role="alert">{(error instanceof UnsavedDraftError ? t('editor.nao-gravado') : problemMessage(error, t))}</Text>}
        {phase.name === 'checking' && <Group gap="xs"><Loader size="xs" /><Text size="sm">{t('editor.publicar.validando')}</Text></Group>}

        {phase.name === 'problems' && phase.problems.length > 0 && (
          <Stack gap={4} data-testid="publish-problems">
            <Text size="sm" fw={600}>{t('editor.publicar.problemas', { n: phase.problems.length })}</Text>
            {phase.problems.map((p, i) => {
              const text = t(p.key, p.params);
              return p.widgetId
                ? <UnstyledButton key={i} data-problem-widget={p.widgetId} onClick={() => { onGoTo(p.widgetId!); onClose(); }}
                    style={{ textAlign: 'left', padding: '4px 6px', borderRadius: 4, border: `1px solid ${chrome.border}` }}>
                    <Text size="sm"><b>{widgetName(p.widgetId)}</b> · {text}</Text>
                  </UnstyledButton>
                : <Text key={i} size="sm" style={{ padding: '4px 6px' }}>{text}</Text>;
            })}
          </Stack>
        )}

        {phase.name === 'targets' && (
          <Stack gap="xs" data-testid="publish-targets">
            <Text size="sm" c="dimmed">{t('editor.publicar.destinos-dica')}</Text>
            {targets.map((x, i) => (
              <Group key={i} gap="xs" align="flex-end" wrap="nowrap" data-target={i}>
                <CampoDestino kind="role" label={t('editor.publicar.papel')} value={x.role ?? ''} onChange={(v) => setTargets((l) => l.map((y, j) => (j === i ? { ...y, role: v } : y)))} />
                <CampoDestino kind="user" label={t('editor.publicar.usuario')} value={x.userId ?? ''} onChange={(v) => setTargets((l) => l.map((y, j) => (j === i ? { ...y, userId: v } : y)))} />
                <CampoDestino kind="slot" extra={slots} label={t('editor.publicar.slot')} value={x.slot ?? ''} onChange={(v) => setTargets((l) => l.map((y, j) => (j === i ? { ...y, slot: v } : y)))} />
                <ActionIcon variant="subtle" size="sm" mb={4} aria-label={t('editor.publicar.remover-destino', { n: i + 1 })} disabled={targets.length === 1}
                  onClick={() => setTargets((l) => l.filter((_, j) => j !== i))}><span aria-hidden>✕</span></ActionIcon>
              </Group>
            ))}
            <Group justify="space-between">
              <Button size="xs" variant="default" onClick={() => setTargets((l) => [...l, EMPTY])}>{t('editor.publicar.adicionar-destino')}</Button>
              <Button size="xs" color={strong} autoContrast loading={busy} disabled={valid.length === 0} data-testid="confirm-publish" onClick={() => void publish()}>
                {t('editor.publicar.confirmar')}
              </Button>
            </Group>
            {valid.length === 0 && <Text size="xs" c="dimmed">{t('editor.publicar.sem-destino')}</Text>}
          </Stack>
        )}

        {phase.name === 'done' && (
          <Stack gap="xs">
            <Text size="sm" role="status">{t('editor.publicar.feito', { n: phase.release.number })}</Text>
            <Group justify="flex-end"><Button size="xs" color={strong} autoContrast onClick={onClose}>{t('editor.fechar')}</Button></Group>
          </Stack>
        )}
      </Stack>
    </Dialogo>
  );
}
