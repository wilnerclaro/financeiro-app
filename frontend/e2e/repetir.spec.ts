import { expect, test } from '@playwright/test';
import { entrar, simularApiDoApp } from './api-simulada-app';

const ALUGUEL = {
  id: 'aluguel',
  contaId: 'c1',
  nomeConta: 'Banco Azul',
  categoriaId: 'mercado',
  nomeCategoria: 'Supermercado',
  descricao: 'Aluguel',
  tipo: 'DESPESA',
  valor: 1500,
  dataCompetencia: '2026-11-20',
  dataVencimento: '2026-11-20',
  dataPagamento: null,
  dataCompra: null,
  status: 'PENDENTE',
  observacao: null,
  repeticaoId: 'r1',
};

test('repete a conta fixa nos próximos meses até o mês escolhido', async ({ page }) => {
  const api = await simularApiDoApp(page);
  await entrar(page);
  await page.goto('/lancar');

  await page.getByLabel('Valor').fill('1.500,00');
  await page.getByRole('combobox', { name: 'Categoria', exact: true }).click();
  await page.getByRole('option', { name: /Alimentação/ }).click();
  await page.getByLabel('Repetir nos próximos meses').check();
  await expect(page.getByText('13 lançamentos, de 15/11/2026 a 15/11/2027.')).toBeVisible();

  await page.getByLabel('Repetir até').click();
  await expect(page.getByRole('button', { name: '2027' })).toBeVisible();
  await page.locator('.p-datepicker-month', { hasText: 'mai' }).click();
  await expect(page.getByText('7 lançamentos, de 15/11/2026 a 15/05/2027.')).toBeVisible();
  await page.getByRole('button', { name: 'Lançar', exact: true }).click();

  await expect(page.getByText(/todo mês até mai\/2027/)).toBeVisible();
  expect(api.lancamentosCriados).toEqual([
    expect.objectContaining({ valor: 1500, repetirAte: '2027-05' }),
  ]);
});

test('paga pelo valor real e cancela os próximos de uma repetição', async ({ page }) => {
  await simularApiDoApp(page);
  const pagamentos: unknown[] = [];
  const cancelamentos: string[] = [];
  await page.route('**/api/lancamentos-financeiros?**', (r) =>
    r.fulfill({
      json: {
        content: [ALUGUEL],
        page: { size: 500, number: 0, totalElements: 1, totalPages: 1 },
      },
    }),
  );
  await page.route('**/api/lancamentos-financeiros/aluguel/pagar', async (r) => {
    pagamentos.push(r.request().postDataJSON());
    await r.fulfill({ json: { ...ALUGUEL, status: 'PAGO', valor: 1530.25 } });
  });
  await page.route('**/api/lancamentos-financeiros/aluguel/cancelar-proximos', async (r) => {
    cancelamentos.push(r.request().method());
    await r.fulfill({ status: 204 });
  });
  await entrar(page);
  await page.goto('/lancamentos');

  await page.getByRole('button', { name: 'Ações de Aluguel' }).click();
  await page.getByRole('menuitem', { name: 'Pagar' }).click();
  const dialogo = page.getByRole('dialog', { name: 'Pagar lançamento' });
  await dialogo.getByLabel('Valor pago').fill('1.530,25');
  await dialogo.getByRole('button', { name: 'Confirmar pagamento' }).click();
  await expect(page.getByText(/Aluguel · R\$\s1\.530,25/)).toBeVisible();
  expect(pagamentos).toEqual([{ dataPagamento: '2026-11-15', valor: 1530.25 }]);

  await page.getByRole('button', { name: 'Ações de Aluguel' }).click();
  await page.getByRole('menuitem', { name: 'Cancelar os próximos' }).click();
  await page.getByRole('button', { name: 'Cancelar os próximos' }).click();
  await expect(page.getByText('Repetição encerrada')).toBeVisible();
  expect(cancelamentos).toEqual(['PATCH']);
});
