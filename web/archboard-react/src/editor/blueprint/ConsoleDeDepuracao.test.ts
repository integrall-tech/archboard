// Console de depuração do blueprint (add-blueprint, 4.3): guarda só as linhas mais recentes.
import { describe, expect, it } from 'vitest';
import { appendLog, CONSOLE_MAX_LINES } from './ConsoleDeDepuracao';
import type { MotorLog } from '../../blueprint/motor';

describe('console de depuração', () => {
  it('acrescenta no fim e descarta as mais antigas acima do máximo', () => {
    let linhas: MotorLog[] = [];
    for (let i = 1; i <= CONSOLE_MAX_LINES + 5; i++) linhas = appendLog(linhas, { type: 'step', trigger: i, node: 'n1', port: 'in', value: i });
    expect(linhas).toHaveLength(CONSOLE_MAX_LINES);
    expect(linhas[0]!.trigger).toBe(6);
    expect(linhas.at(-1)!.trigger).toBe(CONSOLE_MAX_LINES + 5);
  });
});
