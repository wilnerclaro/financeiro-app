import { expect, test } from '@playwright/test';
import { entrar, simularApiDoApp } from './api-simulada-app';

test('baixa os dados pela tela Minha conta', async ({ page }) => {
  await simularApiDoApp(page);
  await entrar(page);

  await page.getByRole('link', { name: 'Minha conta' }).click();
  await expect(page).toHaveURL(/\/minha-conta$/);
  await expect(page.getByRole('heading', { name: 'Minha conta', level: 1 })).toBeVisible();

  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Baixar meus dados' }).click();
  expect((await download).suggestedFilename()).toBe('meus-dados-financeiro-2026-11-15.json');
  await expect(page.getByText('Seus dados foram baixados.')).toBeVisible();
});

test('exclui a conta confirmando o e-mail e volta ao login com o aviso', async ({ page }) => {
  const api = await simularApiDoApp(page);
  await entrar(page);
  await page.goto('/minha-conta');

  await page.getByRole('button', { name: 'Excluir minha conta' }).click();
  const dialogo = page.getByRole('dialog', { name: 'Excluir minha conta' });
  const confirmar = dialogo.getByRole('button', { name: 'Excluir para sempre' });
  await expect(confirmar).toBeDisabled();
  await dialogo.getByLabel('Para confirmar, digite seu e-mail').fill('ana@exemplo.com');
  await confirmar.click();

  await expect(page).toHaveURL(/\/login\?contaExcluida=sim$/);
  await expect(page.getByRole('status')).toContainText('Sua conta foi excluída');
  expect(api.exclusoesDeConta).toEqual([{ email: 'ana@exemplo.com' }]);
  await page.goto('/');
  await expect(page).toHaveURL(/\/login\?voltar=%2F$/);
});

test('nada rola para o lado em Minha conta', async ({ page }) => {
  await simularApiDoApp(page);
  await entrar(page);
  await page.goto('/minha-conta');
  await expect(page.getByRole('heading', { name: 'Minha conta', level: 1 })).toBeVisible();

  const larguras = await page.evaluate(() => ({
    conteudo: document.documentElement.scrollWidth,
    tela: document.documentElement.clientWidth,
  }));
  expect(larguras.conteudo).toBeLessThanOrEqual(larguras.tela);
});
