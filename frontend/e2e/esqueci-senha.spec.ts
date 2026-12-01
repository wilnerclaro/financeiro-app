import { expect, test } from '@playwright/test';
import { TOKEN_DO_EMAIL, simularApiDeAutenticacao } from './api-simulada';

test.beforeEach(async ({ page }) => {
  await simularApiDeAutenticacao(page);
});

test('pede o link a partir do login e vê o aviso de e-mail enviado', async ({ page }) => {
  await page.goto('/login');
  await page.getByRole('link', { name: 'Esqueci minha senha' }).click();

  await expect(page).toHaveURL(/\/esqueci-senha$/);
  await page.getByLabel('E-mail').fill('ana@exemplo.com');
  await page.getByRole('button', { name: 'Enviar link' }).click();

  await expect(page.getByRole('heading', { name: 'Confira seu e-mail' })).toBeVisible();
  await expect(page.getByText('Se existir uma conta com ana@exemplo.com')).toBeVisible();
});

test('cria a nova senha pelo link e volta ao login com o aviso', async ({ page }) => {
  await page.goto(`/redefinir-senha#token=${TOKEN_DO_EMAIL}`);

  await expect(page.getByRole('heading', { name: 'Crie uma nova senha' })).toBeVisible();
  await expect(page).toHaveURL(/\/redefinir-senha$/);

  await page.getByLabel('Nova senha', { exact: true }).fill('nova-senha-456');
  await page.getByRole('button', { name: 'Salvar nova senha' }).click();

  await expect(page).toHaveURL(/\/login\?senhaAlterada=sim$/);
  await expect(page.getByRole('status')).toContainText('Senha alterada. Entre com a nova senha.');
});

test('link vencido oferece pedir outro', async ({ page }) => {
  await page.goto('/redefinir-senha#token=vencido');

  await page.getByLabel('Nova senha', { exact: true }).fill('nova-senha-456');
  await page.getByRole('button', { name: 'Salvar nova senha' }).click();

  await expect(page.getByRole('alert')).toContainText('já expirou');
  await page.getByRole('alert').getByRole('link', { name: 'Pedir um novo link' }).click();
  await expect(page).toHaveURL(/\/esqueci-senha$/);
});
