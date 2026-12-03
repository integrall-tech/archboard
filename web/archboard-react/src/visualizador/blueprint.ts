// Blueprint no visualizador (add-blueprint, 4.1 e 4.2): cria o motor do painel com os parâmetros do tenant
// (`blueprint.enabled`, `blueprint.max-steps` e os limites das expressões, de /settings/viewer ou, no telão, de
// /display/settings) e liga os efeitos ao visualizador. Visibilidade, popup e navegação entram nas tarefas 4.4 e
// 4.5; até lá, o motor calcula e o visualizador ainda não aplica.
import { useEffect, useRef, useState, type MutableRefObject } from 'react';
import type { EditorSettings } from '../api/tipos';
import type { Dashboard } from '../modelo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { LIMITES_PADRAO, type Limites, type Valor } from '../blueprint/expressoes';
import { BlueprintMotor, DEFAULT_MAX_STEPS } from '../blueprint/motor';

export interface BlueprintBindings {
  /** Valores atuais das variáveis globais. */
  values: Readonly<Record<string, unknown>>;
  setVariable: (key: string, value: unknown) => void;
  /** Ação `recarregar`: busca de novo os dados do widget. */
  reload: (widgetId: string) => void;
}

const num = (s: EditorSettings | null, k: string, d: number) => (typeof s?.[k] === 'number' ? (s[k] as number) : d);

export function motorLimits(s: EditorSettings | null): { maxSteps: number; limits: Limites } {
  return {
    maxSteps: num(s, 'blueprint.max-steps', DEFAULT_MAX_STEPS),
    limits: {
      profundidade: num(s, 'blueprint.max-expression-depth', LIMITES_PADRAO.profundidade),
      operacoes: num(s, 'blueprint.max-expression-ops', LIMITES_PADRAO.operacoes),
      lista: num(s, 'blueprint.max-list-size', LIMITES_PADRAO.lista),
    },
  };
}

/** O motor do painel, ou nada enquanto os parâmetros não chegam, sem blueprint ou com o blueprint desligado. */
export function useBlueprintMotor(doc: Dashboard, bindings: BlueprintBindings, provided?: EditorSettings | null): MutableRefObject<BlueprintMotor | undefined> {
  const { api } = useArchBoard();
  const motor = useRef<BlueprintMotor | undefined>(undefined);
  const hasNodes = (doc.blueprint?.nodes?.length ?? 0) > 0;
  // Parâmetros só para painel com blueprint: painel sem nós não faz chamada a mais. Sem resposta, os padrões.
  const [own, setSettings] = useState<EditorSettings | null>(null);
  const settings = provided === undefined ? own : provided;
  useEffect(() => {
    if (!hasNodes || provided !== undefined) return undefined;
    const controller = new AbortController();
    api.getViewerSettings({ signal: controller.signal }).then(
      (s) => { if (!controller.signal.aborted) setSettings(s); },
      () => { if (!controller.signal.aborted) setSettings({}); },
    );
    return () => controller.abort();
  }, [api, hasNodes, provided !== undefined]);
  // Os efeitos leem sempre o estado mais recente, sem recriar o motor (e os temporizadores) a cada render.
  const latest = useRef(bindings);
  latest.current = bindings;
  const blueprint = doc.blueprint;
  useEffect(() => {
    if (!settings || settings['blueprint.enabled'] === false || !(blueprint?.nodes?.length)) return undefined;
    const { maxSteps, limits } = motorLimits(settings);
    const m = new BlueprintMotor({ ...doc, blueprint }, {
      variables: () => JSON.parse(JSON.stringify(latest.current.values)) as Record<string, Valor>,
      setVariable: (k, v) => latest.current.setVariable(k, v),
      widgetAction: (id, action) => { if (action === 'recarregar') latest.current.reload(id); },
      visibility: () => {},
      openPopup: () => {},
      closePopup: () => {},
      navigate: () => {},
    }, { maxSteps, limits });
    motor.current = m;
    return () => { m.dispose(); if (motor.current === m) motor.current = undefined; };
    // eslint-disable-next-line react-hooks/exhaustive-deps -- o motor muda só com o grafo e os parâmetros.
  }, [blueprint, settings]);
  return motor;
}
