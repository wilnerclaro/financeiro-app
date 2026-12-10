import { expect, test } from '@playwright/test';
import { simularApiDeAutenticacao } from './api-simulada';

test.beforeEach(async ({ page }) => {
  await simularApiDeAutenticacao(page);
});

test('a criação de conta liga para os termos e a política, que abrem sem login', async ({
  page,
}) => {
  await page.goto('/criar-conta');
  await expect(page.getByText('Ao criar a conta, com e-mail ou com o Google')).toBeVisible();

  await page.locator('.aceite').getByRole('link', { name: 'Termos de uso' }).click();
  await expect(page).toHaveURL(/\/termos$/);
  await expect(page.getByRole('heading', { level: 1, name: 'Termos de uso' })).toBeVisible();

  await page.getByRole('link', { name: 'Política de privacidade' }).first().click();
  await expect(page).toHaveURL(/\/privacidade$/);
  await expect(
    page.getByRole('heading', { level: 1, name: 'Política de privacidade' }),
  ).toBeVisible();
});

for (const [rota, titulo] of [
  ['/privacidade', 'Política de privacidade'],
  ['/termos', 'Termos de uso'],
]) {
  test(`nada rola para o lado em ${rota}`, async ({ page }) => {
    await page.goto(rota);
    await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible();

    const larguras = await page.evaluate(() => ({
      conteudo: document.documentElement.scrollWidth,
      tela: document.documentElement.clientWidth,
    }));
    expect(larguras.conteudo).toBeLessThanOrEqual(larguras.tela);
  });
}
