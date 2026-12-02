export function dividirEmParcelas(total: number, parcelas: number): number[] {
  const centavos = Math.round(total * 100);
  const parcela = Math.floor(centavos / parcelas);
  const primeira = centavos - parcela * (parcelas - 1);
  return Array.from({ length: parcelas }, (_, i) => (i === 0 ? primeira : parcela) / 100);
}
