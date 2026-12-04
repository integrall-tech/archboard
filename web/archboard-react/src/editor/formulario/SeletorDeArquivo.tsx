// Editor do campo `asset` (widget `image`; RFC-003, seção 4): escolhe um arquivo do repositório do tenant
// ou envia um novo. O tipo é conferido de novo no servidor, pelo conteúdo; o `accept` só filtra a janela.
import { useCallback, useEffect, useState } from 'react';
import { Button, FileButton, Group, Select, Stack, Text } from '@mantine/core';
import { useArchBoard } from '../../provider/ArchBoardProvider';
import { problemMessage } from '../../api/cliente';
import type { AssetInfo } from '../../api/tipos';
import type { FieldEditor, FieldEditorProps } from '../../contrato/widget';

const IMAGENS = ['image/png', 'image/jpeg', 'image/webp'];

export const SeletorDeArquivo: FieldEditor = ({ value, onChange }: FieldEditorProps) => {
  const { api, i18n } = useArchBoard();
  const [arquivos, setArquivos] = useState<AssetInfo[] | null>(null);
  const [erro, setErro] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  const carregar = useCallback((signal?: AbortSignal) => api.listAssets({ signal })
    .then((l) => setArquivos(l.filter((a) => IMAGENS.includes(a.mediaType))))
    .catch((e) => { if (!signal?.aborted) setErro(problemMessage(e, i18n.t)); }), [api, i18n]);

  useEffect(() => {
    const ctrl = new AbortController();
    void carregar(ctrl.signal);
    return () => ctrl.abort();
  }, [carregar]);

  const enviar = async (file: File | null) => {
    if (!file) return;
    setErro(null);
    setEnviando(true);
    try {
      const novo = await api.uploadAsset(file, file.name);
      await carregar();
      onChange(novo.id);
    } catch (e) {
      setErro(problemMessage(e, i18n.t));
    } finally {
      setEnviando(false);
    }
  };

  const atual = typeof value === 'string' ? value : null;
  const dados = (arquivos ?? []).map((a) => ({ value: a.id, label: a.name }));
  // Arquivo escolhido que não está na lista (apagado, de outro tenant): aparece pelo id.
  if (atual && arquivos && !dados.some((d) => d.value === atual)) dados.unshift({ value: atual, label: atual });
  return (
    <Stack gap={4} data-testid="asset-picker">
      <Select size="xs" aria-label={i18n.t('widget.config.arquivo')} data={dados} value={atual} clearable searchable
        placeholder={arquivos === null ? i18n.t('editor.arquivo.carregando') : i18n.t('editor.arquivo.escolher')}
        nothingFoundMessage={i18n.t('editor.arquivo.nenhum')} onChange={(v) => onChange(v ?? undefined)} />
      <Group gap={4}>
        <FileButton onChange={(f) => void enviar(f)} accept={IMAGENS.join(',')}>
          {(p) => <Button {...p} size="compact-xs" variant="light" loading={enviando} data-testid="asset-upload">{i18n.t('editor.arquivo.enviar')}</Button>}
        </FileButton>
      </Group>
      {erro && <Text size="xs" role="alert" c="red">{erro}</Text>}
    </Stack>
  );
};
