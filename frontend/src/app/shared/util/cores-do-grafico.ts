export function corDoToken(documento: Document, token: string, padrao: string): string {
  const amostra = documento.createElement('span');
  amostra.style.color = `var(${token}, ${padrao})`;
  documento.body.appendChild(amostra);
  const cor = documento.defaultView?.getComputedStyle(amostra).color;
  amostra.remove();
  return cor || padrao;
}

export function comTransparencia(cor: string, alfa: number): string {
  const canais = cor.match(/\d+(\.\d+)?/g);
  return cor.startsWith('rgb') && canais && canais.length >= 3
    ? `rgba(${canais.slice(0, 3).join(', ')}, ${alfa})`
    : cor;
}
