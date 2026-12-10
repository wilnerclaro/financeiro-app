import { expect, test } from '@playwright/test';
import { entrar, simularApiDoApp } from './api-simulada-app';

test('abre Metas pelo menu, cria uma meta e registra o aporte do mês', async ({
  page,
  isMobile,
}) => {
  const api = await simularApiDoApp(page);
  await entrar(page);

  const abrir = isMobile
    ? page.getByRole('banner').getByRole('link', { name: 'Metas e sonhos' })
    : page.getByRole('navigation', { name: 'Principal' }).getByRole('link', { name: 'Metas' });
  await abrir.click();
  await expect(page.getByRole('heading', { name: 'Metas e sonhos', level: 1 })).toBeVisible();
  await expect(page.getByText('Faltam R$ 5.470,00')).toBeVisible();

  await page.getByRole('button', { name: 'Nova meta' }).click();
  const dialogo = page.getByRole('dialog', { name: 'Nova meta' });
  await dialogo.getByLabel('Nome').fill('Viagem');
  await dialogo.getByLabel('Quanto quer juntar').fill('5.000,00');
  await dialogo.getByRole('button', { name: 'Salvar meta' }).click();
  await expect(page.getByText('Meta criada')).toBeVisible();
  expect(api.metasCriadas).toEqual([
    { nome: 'Viagem', valorNecessario: 5000, investimentoInicial: 0 },
  ]);

  await page.getByRole('link', { name: 'Reserva de emergência' }).click();
  await expect(page).toHaveURL(/\/metas\/m1$/);
  await expect(page.getByRole('heading', { name: 'Reserva de emergência' })).toBeVisible();
  await expect(page.getByRole('img', { name: /Acumulado em novembro de 2026/ })).toBeVisible();

  await page.getByLabel('Valor', { exact: true }).pressSequentially('250');
  await page.getByRole('button', { name: 'Registrar', exact: true }).click();
  await expect(page.getByText('Aporte registrado')).toBeVisible();
  expect(api.movimentosDeMetas).toEqual([
    {
      url: expect.stringContaining('/api/metas/m1/movimentos/2026/11'),
      corpo: { aporte: 250, juros: 0 },
    },
  ]);
});

test('edita os juros de um mês pela tabela da meta', async ({ page }) => {
  const api = await simularApiDoApp(page);
  await entrar(page);
  await page.goto('/metas/m1');

  await page.getByRole('button', { name: 'Editar Março de 2026' }).click();
  const dialogo = page.getByRole('dialog', { name: 'Março de 2026' });
  await dialogo.getByLabel('Juros ou variação').fill('-35,50');
  await dialogo.getByRole('button', { name: 'Salvar mês' }).click();
  await expect(page.getByText('Mês salvo')).toBeVisible();
  expect(api.movimentosDeMetas.map((m) => m.corpo)).toEqual([{ aporte: 0, juros: -35.5 }]);
});

test('o cartão inteiro abre a meta e o Registrar aporte já foca o valor', async ({ page }) => {
  await simularApiDoApp(page);
  await entrar(page);
  await page.goto('/metas');

  await page.getByRole('listitem').filter({ hasText: 'Faltam R$ 5.470,00' }).click();
  await expect(page).toHaveURL(/\/metas\/m1$/);
  await page.goto('/metas');

  await page.getByRole('button', { name: 'Ações de Reserva de emergência' }).click();
  await expect(page.getByRole('menuitem', { name: 'Pausar' })).toBeVisible();
  await expect(page).toHaveURL(/\/metas$/);
  await page.keyboard.press('Escape');

  await page.getByRole('button', { name: 'Registrar aporte em Reserva de emergência' }).click();
  await expect(page).toHaveURL(/\/metas\/m1\?registrar=aporte$/);
  await expect(page.getByLabel('Valor', { exact: true })).toBeFocused();
});
