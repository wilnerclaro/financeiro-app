import { expect, test } from '@playwright/test';
import { TOKEN_DO_EMAIL, simularApiDeAutenticacao } from './api-simulada';

test.beforeEach(async ({ page }) => {
  await simularApiDeAutenticacao(page);
});

test('confirma o e-mail pelo link e tira o código da barra', async ({ page }) => {
  await page.goto(`/confirmar-email#token=${TOKEN_DO_EMAIL}`);

  await expect(page.getByRole('heading', { name: 'E-mail confirmado' })).toBeVisible();
  await expect(page).toHaveURL(/\/confirmar-email$/);
  await expect(page.getByRole('link', { name: 'Ir para o app' })).toBeVisible();
});

test('link vencido explica o que fazer', async ({ page }) => {
  await page.goto('/confirmar-email#token=vencido');

  await expect(page.getByRole('heading', { name: 'Não deu para confirmar' })).toBeVisible();
  await expect(page.getByRole('alert')).toContainText('Peça um novo dentro do app.');
});
