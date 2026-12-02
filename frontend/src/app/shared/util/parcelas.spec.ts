import { dividirEmParcelas } from './parcelas';

describe('dividirEmParcelas', () => {
  it('deixa os centavos que sobram na primeira parcela', () => {
    expect(dividirEmParcelas(100, 3)).toEqual([33.34, 33.33, 33.33]);
    expect(dividirEmParcelas(0.05, 3)).toEqual([0.03, 0.01, 0.01]);
  });

  it('divide valor exato e à vista sem sobra', () => {
    expect(dividirEmParcelas(90, 3)).toEqual([30, 30, 30]);
    expect(dividirEmParcelas(45.9, 1)).toEqual([45.9]);
  });
});
