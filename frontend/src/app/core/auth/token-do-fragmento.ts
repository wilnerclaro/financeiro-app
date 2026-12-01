const PREFIXO_DO_TOKEN = 'token=';

export function tokenDoFragmento(fragmento: string | null): string | null {
  if (!fragmento?.startsWith(PREFIXO_DO_TOKEN)) {
    return null;
  }
  return fragmento.slice(PREFIXO_DO_TOKEN.length) || null;
}
