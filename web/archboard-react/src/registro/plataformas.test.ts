import { describe, expect, it } from 'vitest';
import nativos from '../modelo/gerado/plataformas-flutter.json';
import { builtinWidgets } from './catalogo';

// Tarefa 6.1 do add-flutter-renderer: cada definição declara as plataformas que suporta, pela lista comum
// schema/plataformas/flutter.json (o teste do Flutter confere a mesma lista contra o registro nativo).
describe('plataformas dos widgets do catálogo', () => {
  it('todo tipo da lista do Flutter existe no catálogo', () => {
    const tipos = new Set(builtinWidgets.map((d) => d.type));
    expect(nativos.tipos.filter((t) => !tipos.has(t))).toEqual([]);
  });

  it('só os tipos da lista declaram flutter; todos declaram web', () => {
    expect(builtinWidgets.every((d) => d.platforms.includes('web'))).toBe(true);
    const comFlutter = builtinWidgets.filter((d) => d.platforms.includes('flutter')).map((d) => d.type).sort();
    expect(comFlutter).toEqual([...nativos.tipos].sort());
    const soWeb = builtinWidgets.filter((d) => !d.platforms.includes('flutter')).map((d) => d.type).sort();
    // O goal-bar sai daqui na tarefa 3.1 do add-goal-bar-and-received-ranking.
    expect(soWeb).toEqual(['goal-bar', 'iframe', 'pivot']);
  });
});
