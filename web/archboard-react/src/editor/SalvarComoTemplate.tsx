// Salvar o painel como template do tenant (add-templates-packages-server, B.3; RFC-004, seção 4). Grava o
// rascunho antes (o template parte do rascunho gravado) e gera a miniatura no navegador, com o mesmo desenho
// da exportação PNG. Sem miniatura (falha ao desenhar), o template é salvo assim mesmo.
import { useEffect, useState, type RefObject } from 'react';
import { Button, Group, Stack, Text, TextInput } from '@mantine/core';
import { Dialogo } from '../telas/Dialogo';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import { thumbnailPng } from '../exportar/exportar';
import { useStrongColor } from './cores';

interface Props {
  opened: boolean;
  onClose: () => void;
  dashboardId: string;
  name: string;
  /** Área desenhada na miniatura (a mesma da exportação). */
  target: RefObject<HTMLElement | null>;
  background: string;
  /** Grava o rascunho e espera a tela sem seleção. */
  before: () => Promise<void>;
}

export function SalvarComoTemplate({ opened, onClose, dashboardId, name, target, background, before }: Props) {
  const { api, i18n } = useArchBoard();
  const t = i18n.t;
  const strong = useStrongColor();
  const [nome, setNome] = useState(name);
  const [categoria, setCategoria] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [salvo, setSalvo] = useState(false);
  useEffect(() => { if (opened) { setNome(name); setCategoria(''); setError(null); setSalvo(false); } }, [opened, name]);

  const salvar = async () => {
    setBusy(true);
    setError(null);
    try {
      await before();
      let thumbnail: string | undefined;
      try { if (target.current) thumbnail = await thumbnailPng(target.current, background); } catch { thumbnail = undefined; }
      await api.saveTemplate({ dashboardId, name: nome.trim(), ...(categoria.trim() ? { category: categoria.trim() } : {}),
        ...(thumbnail ? { thumbnail } : {}) });
      setSalvo(true);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Dialogo opened={opened} onClose={onClose} title={t('editor.template.titulo')}>
      <Stack gap="sm" data-testid="save-template-dialog">
        {salvo
          ? <Text size="sm" role="status">{t('editor.template.salvo', { nome: nome.trim() })}</Text>
          : (<>
            <Text size="sm">{t('editor.template.explica')}</Text>
            <TextInput label={t('editor.template.nome')} value={nome} maxLength={100} onChange={(e) => setNome(e.currentTarget.value)} data-autofocus />
            <TextInput label={t('editor.template.categoria')} value={categoria} maxLength={100} onChange={(e) => setCategoria(e.currentTarget.value)} />
          </>)}
        {error !== null && <Text size="sm" role="alert">{problemMessage(error, t)}</Text>}
        <Group justify="flex-end">
          <Button size="xs" variant="default" onClick={onClose}>{salvo ? t('telas.templates.fechar') : t('editor.cancelar')}</Button>
          {!salvo && (
            <Button size="xs" color={strong} autoContrast loading={busy} disabled={!nome.trim()} data-testid="save-template-confirm"
              onClick={() => void salvar()}>{t('editor.template.salvar')}</Button>
          )}
        </Group>
      </Stack>
    </Dialogo>
  );
}
