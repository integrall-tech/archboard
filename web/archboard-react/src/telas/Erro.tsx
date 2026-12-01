// Erro de gravação nas telas de apoio: a mensagem do servidor (já no idioma) e, quando há, a lista de
// violações (`problem+json` com `violations`: caminho e código).
import { List, Text } from '@mantine/core';
import { useArchBoard } from '../provider/ArchBoardProvider';
import { problemMessage } from '../api/cliente';
import { ArchBoardProblem } from '../api/problema';

export function Erro({ error }: { error: unknown }) {
  const { i18n } = useArchBoard();
  if (error === null || error === undefined) return null;
  const violations = error instanceof ArchBoardProblem && Array.isArray(error.extensions.violations)
    ? (error.extensions.violations as Record<string, unknown>[]) : [];
  return (
    <div role="alert" data-testid="save-error">
      <Text size="sm" fw={500}>{problemMessage(error, i18n.t)}</Text>
      {violations.length > 0 && (
        <List size="xs" mt={4}>
          {violations.map((v, i) => (
            <List.Item key={i}><code>{String(v.path ?? '')}</code> · {String(v.code ?? '')}
              {Object.entries(v).filter(([k]) => k !== 'path' && k !== 'code').map(([k, x]) => ` · ${k}: ${String(x)}`).join('')}</List.Item>
          ))}
        </List>
      )}
    </div>
  );
}
