// Unidades da Federação: código IBGE, sigla e nome (ADR-021). O recorte usa o código (codarea).
export const UFS: readonly { code: string; sigla: string; nome: string }[] = [
  { code: '11', sigla: 'RO', nome: 'Rondônia' }, { code: '12', sigla: 'AC', nome: 'Acre' },
  { code: '13', sigla: 'AM', nome: 'Amazonas' }, { code: '14', sigla: 'RR', nome: 'Roraima' },
  { code: '15', sigla: 'PA', nome: 'Pará' }, { code: '16', sigla: 'AP', nome: 'Amapá' },
  { code: '17', sigla: 'TO', nome: 'Tocantins' }, { code: '21', sigla: 'MA', nome: 'Maranhão' },
  { code: '22', sigla: 'PI', nome: 'Piauí' }, { code: '23', sigla: 'CE', nome: 'Ceará' },
  { code: '24', sigla: 'RN', nome: 'Rio Grande do Norte' }, { code: '25', sigla: 'PB', nome: 'Paraíba' },
  { code: '26', sigla: 'PE', nome: 'Pernambuco' }, { code: '27', sigla: 'AL', nome: 'Alagoas' },
  { code: '28', sigla: 'SE', nome: 'Sergipe' }, { code: '29', sigla: 'BA', nome: 'Bahia' },
  { code: '31', sigla: 'MG', nome: 'Minas Gerais' }, { code: '32', sigla: 'ES', nome: 'Espírito Santo' },
  { code: '33', sigla: 'RJ', nome: 'Rio de Janeiro' }, { code: '35', sigla: 'SP', nome: 'São Paulo' },
  { code: '41', sigla: 'PR', nome: 'Paraná' }, { code: '42', sigla: 'SC', nome: 'Santa Catarina' },
  { code: '43', sigla: 'RS', nome: 'Rio Grande do Sul' }, { code: '50', sigla: 'MS', nome: 'Mato Grosso do Sul' },
  { code: '51', sigla: 'MT', nome: 'Mato Grosso' }, { code: '52', sigla: 'GO', nome: 'Goiás' },
  { code: '53', sigla: 'DF', nome: 'Distrito Federal' },
];

const BY_SIGLA = new Map(UFS.map((u) => [u.sigla, u.code]));
const BY_CODE = new Map(UFS.map((u) => [u.code, u]));

/** Código IBGE da região: sigla da UF vira código; código numérico fica como texto. */
export function regionCode(value: unknown, level: 'uf' | 'municipio'): string | null {
  if (value === null || value === undefined) return null;
  const s = String(value).trim().toUpperCase();
  if (level === 'uf') {
    if (BY_SIGLA.has(s)) return BY_SIGLA.get(s)!;
    return BY_CODE.has(s) ? s : null;
  }
  return /^\d{7}$/.test(s) ? s : null;
}

export function ufName(code: string): string | undefined {
  return BY_CODE.get(code)?.nome;
}
