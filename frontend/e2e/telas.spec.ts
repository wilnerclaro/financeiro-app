import { expect, test } from '@playwright/test';
import { CONTAS, entrar, simularApiDoApp } from './api-simulada-app';

test('lança uma despesa escolhendo categoria e subcategoria', async ({ page, isMobile }) => {
  const api = await simularApiDoApp(page);
  await entrar(page);
  await expect(page.getByRole('heading', { name: 'Resumo de novembro' })).toBeVisible();

  const abrir = isMobile
    ? page
        .getByRole('navigation', { name: 'Atalhos do celular' })
        .getByRole('link', { name: 'Novo lançamento' })
    : page.getByRole('banner').getByRole('button', { name: 'Novo lançamento' });
  await abrir.click();
  await expect(page.getByLabel('Valor')).toBeFocused();
  await page.keyboard.type('45,90');
  await page.getByRole('combobox', { name: 'Categoria', exact: true }).click();
  await page.getByRole('option', { name: /Alimentação/ }).click();
  await page.getByRole('combobox', { name: 'Subcategoria', exact: true }).click();
  await page.getByRole('option', { name: 'Supermercado' }).click();
  await page.getByRole('button', { name: 'Lançar', exact: true }).click();

  await expect(page.getByText('Lançamento salvo')).toBeVisible();
  await expect(page).toHaveURL(/\/lancamentos$/);
  expect(api.lancamentosCriados).toEqual([
    expect.objectContaining({
      contaId: 'c1',
      categoriaId: 'mercado',
      descricao: 'Supermercado',
      valor: 45.9,
      dataPagamento: '2026-11-15',
    }),
  ]);
});

test('parcela no crédito a compra da conta com cartão ligado', async ({ page }) => {
  const api = await simularApiDoApp(page);
  const nubank = { ...CONTAS[0], id: 'nubank', nome: 'Nubank' };
  const cartaoNubank = {
    ...CONTAS[1],
    id: 'cartao-nubank',
    nome: 'Cartão Nubank',
    diaFechamento: 23,
    diaVencimento: 1,
    contaPagamentoId: 'nubank',
  };
  const contas = [cartaoNubank, ...CONTAS, nubank];
  await page.route('**/api/contas?**', (r) =>
    r.fulfill({
      json: {
        content: contas,
        page: { size: 200, number: 0, totalElements: contas.length, totalPages: 1 },
      },
    }),
  );
  await entrar(page);
  await page.goto('/lancar');

  await page.getByLabel('Valor').fill('1.200,00');
  await page.getByRole('combobox', { name: 'Categoria', exact: true }).click();
  await page.getByRole('option', { name: /Alimentação/ }).click();
  await page.getByRole('combobox', { name: 'Conta', exact: true }).click();
  await expect(page.getByRole('option', { name: 'Cartão Nubank' })).toHaveCount(0);
  await page.getByRole('option', { name: 'Nubank', exact: true }).click();
  await page.getByRole('button', { name: 'Crédito', exact: true }).click();
  await page.getByRole('combobox', { name: 'Parcelas' }).click();
  await page.getByRole('option', { name: /^10x de R\$\s120,00$/ }).click();
  await expect(page.getByText('Uma parcela em cada fatura')).toBeVisible();
  await page.getByRole('button', { name: 'Lançar', exact: true }).click();

  await expect(page.getByText('Lançamento salvo')).toBeVisible();
  expect(api.lancamentosCriados).toEqual([
    expect.objectContaining({ contaId: 'cartao-nubank', dataPagamento: null, parcelas: 10 }),
  ]);
});

test('avisa quando a despesa passa do previsto e mostra no sino', async ({ page, isMobile }) => {
  await simularApiDoApp(page);
  await entrar(page);
  const sino = page.getByRole('button', { name: /Avisos do orçamento/ });
  await expect(sino).toHaveAccessibleName('Avisos do orçamento, nenhum agora');

  await page.route('**/api/orcamentos/*/*/alertas', (r) =>
    r.fulfill({
      json: {
        ano: 2026,
        mes: 11,
        percentualDeAlerta: 0.9,
        alertas: [
          {
            categoriaId: 'mercado',
            nome: 'Supermercado',
            grupo: 'Alimentação',
            nivel: 'ACIMA_DO_PREVISTO',
            previsto: 1000,
            realizado: 1045,
            desvio: 45,
            percentualRealizado: 1.045,
          },
        ],
      },
    }),
  );
  const abrir = isMobile
    ? page
        .getByRole('navigation', { name: 'Atalhos do celular' })
        .getByRole('link', { name: 'Novo lançamento' })
    : page.getByRole('banner').getByRole('button', { name: 'Novo lançamento' });
  await abrir.click();
  await page.getByLabel('Valor').click();
  await page.keyboard.type('105,00');
  await page.getByRole('combobox', { name: 'Categoria', exact: true }).click();
  await page.getByRole('option', { name: /Alimentação/ }).click();
  await page.getByRole('combobox', { name: 'Subcategoria', exact: true }).click();
  await page.getByRole('option', { name: 'Supermercado' }).click();
  await page.getByRole('button', { name: 'Lançar', exact: true }).click();

  await expect(page.getByText('Supermercado passou do previsto')).toBeVisible();
  await expect(sino).toHaveAccessibleName(/1 categoria perto ou acima do previsto/);
  await sino.click();
  const painel = page.getByRole('region', { name: 'Avisos do orçamento' });
  await expect(painel).toContainText('104,5%');
  await painel.getByRole('link', { name: /Supermercado passou do previsto/ }).click();
  await expect(page).toHaveURL(/\/orcamento$/);
});

test('paga a fatura do cartão pela tela de contas', async ({ page }) => {
  const api = await simularApiDoApp(page);
  await entrar(page);
  await page.goto('/contas');
  await page.getByRole('button', { name: 'Ver fatura' }).click();
  await page.getByRole('button', { name: 'Pagar fatura' }).click();
  await page.getByRole('button', { name: 'Confirmar pagamento' }).click();

  await expect(page.getByText('Fatura paga')).toBeVisible();
  await expect(page.getByRole('dialog').getByText('Paga', { exact: true })).toBeVisible();
  expect(api.faturasPagas).toEqual([
    { contaId: 'c3', ano: 2026, mes: 11, contaPagamentoId: 'c1', dataPagamento: '2026-11-15' },
  ]);
});

test('atualiza o saldo da caixinha e lança o rendimento', async ({ page }) => {
  const api = await simularApiDoApp(page);
  await entrar(page);
  await expect(page.getByText('Total investido')).toBeVisible();
  await page.getByRole('link', { name: 'Atualizar saldo dos investimentos' }).click();
  await expect(page).toHaveURL(/\/contas$/);
  await page.getByRole('button', { name: 'Atualizar saldo' }).click();

  const dialogo = page.getByRole('dialog');
  await dialogo.getByLabel('Saldo no banco').click();
  await page.keyboard.type('16104,93');
  await expect(dialogo.getByRole('status')).toContainText('+ R$ 120,55');
  await expect(dialogo).toContainText('Rendimento caixinha');
  await dialogo.getByRole('button', { name: 'Lançar rendimento' }).click();

  await expect(page.getByText('Rendimento lançado')).toBeVisible();
  expect(api.rendimentosLancados).toEqual([
    { contaId: 'c4', categoriaId: 'rendimento', saldoInformado: 16104.93, data: '2026-11-15' },
  ]);
});

test('edita o previsto por grupo, com busca, Enter, só com valor e cópia do mês anterior', async ({
  page,
}) => {
  await simularApiDoApp(page);
  const gravados: unknown[] = [];
  const copias: unknown[] = [];
  await page.route('**/api/orcamentos/2026/11', async (rota) => {
    if (rota.request().method() === 'PUT') {
      gravados.push(rota.request().postDataJSON());
    }
    await rota.fallback();
  });
  await page.route('**/api/orcamentos/2026/10/copiar', async (rota) => {
    copias.push(rota.request().postDataJSON());
    await rota.fulfill({ json: { meses: [{ competencia: '2026-11', gravadas: 1, mantidas: 1 }] } });
  });
  await entrar(page);
  await page.goto('/orcamento/previsto');

  const alimentacao = page.getByRole('button', { name: /^Alimentação/ });
  await expect(alimentacao).toHaveAttribute('aria-expanded', 'false');
  await expect(alimentacao).toContainText('1 de 2 com valor');
  await expect(page.getByLabel('Padaria, previsto')).toHaveCount(0);

  await alimentacao.click();
  const mercado = page.getByLabel('Supermercado, previsto');
  const padaria = page.getByLabel('Padaria, previsto');
  await padaria.click();
  await page.keyboard.type('150');
  await page.keyboard.press('Enter');
  await expect(mercado).toBeFocused();
  await expect(alimentacao).toContainText('R$ 1.150,00');
  await expect(alimentacao).toContainText('2 de 2 com valor');
  await expect(page.getByText('1 alteração')).toBeVisible();

  await page.getByRole('switch', { name: 'Só com valor' }).click();
  await page.getByRole('searchbox', { name: 'Buscar categoria' }).fill('mercado');
  await expect(padaria).toHaveCount(0);
  await expect(mercado).toBeVisible();
  await page.getByRole('searchbox', { name: 'Buscar categoria' }).fill('');

  await page.getByRole('button', { name: 'Salvar previsto' }).click();
  await expect
    .poll(() => gravados)
    .toEqual([{ itens: [{ categoriaId: 'padaria', valorPrevisto: 150 }] }]);

  await page.getByRole('button', { name: 'Copiar de outubro' }).click();
  await page.getByRole('button', { name: 'Copiar', exact: true }).click();
  await expect(page.getByText('1 categoria recebeu o previsto de outubro.')).toBeVisible();
  expect(copias).toEqual([{ meses: ['2026-11'], substituirExistentes: false }]);
});

for (const [rota, titulo] of [
  ['/', 'Resumo de novembro'],
  ['/lancar', 'Novo lançamento'],
  ['/lancamentos', 'Lançamentos'],
  ['/orcamento', 'Orçamento'],
  ['/orcamento/ano', 'Orçamento de 2026'],
  ['/orcamento/previsto', 'Editar previsto'],
  ['/contas', 'Contas'],
  ['/categorias', 'Categorias'],
  ['/metas', 'Metas e sonhos'],
  ['/metas/m1', 'Reserva de emergência'],
]) {
  test(`${rota} abre sem rolagem lateral`, async ({ page }) => {
    await simularApiDoApp(page);
    await entrar(page);
    await page.goto(rota);

    await expect(page.getByRole('heading', { level: 1, name: titulo })).toBeVisible();
    const larguras = await page.evaluate(() => ({
      pagina: document.documentElement.scrollWidth,
      janela: window.innerWidth,
    }));
    expect(larguras.pagina).toBeLessThanOrEqual(larguras.janela);
  });
}

for (const rota of [
  '/',
  '/orcamento',
  '/orcamento/ano',
  '/lancamentos',
  '/contas',
  '/metas',
  '/metas/m1',
]) {
  test(`${rota} mostra o esqueleto animado enquanto carrega, sem rolagem lateral`, async ({
    page,
  }) => {
    await simularApiDoApp(page);
    await entrar(page);
    await page.route(/\/api\/(?!auth)/, () => undefined);
    await page.goto(rota);

    const esqueleto = page.locator('.p-skeleton').first();
    await expect(esqueleto).toBeVisible();
    const brilho = () => esqueleto.evaluate((el) => getComputedStyle(el, '::after').animationName);
    expect(await brilho()).not.toBe('none');
    const larguras = await page.evaluate(() => ({
      pagina: document.documentElement.scrollWidth,
      janela: window.innerWidth,
    }));
    expect(larguras.pagina).toBeLessThanOrEqual(larguras.janela);

    await page.emulateMedia({ reducedMotion: 'reduce' });
    expect(await brilho()).toBe('none');
  });
}

test('cadastra pela lista a categoria que não encontrou e lança nela', async ({ page }) => {
  const api = await simularApiDoApp(page);
  const criadas: unknown[] = [];
  await page.route('**/api/categorias', async (rota) => {
    const corpo = rota.request().postDataJSON();
    criadas.push(corpo);
    await rota.fulfill({
      status: 201,
      json: { ...corpo, id: 'feira', nomeCategoriaPai: 'Alimentação', ativa: true },
    });
  });
  await entrar(page);
  await page.goto('/lancar');
  await page.getByLabel('Valor').fill('30');
  await page.getByRole('combobox', { name: 'Categoria', exact: true }).click();
  await page.getByRole('option', { name: /Alimentação/ }).click();
  const filtro = page.locator('input.p-select-filter');
  await expect(filtro).toHaveCount(0);
  await page.getByRole('combobox', { name: 'Subcategoria', exact: true }).click();
  await expect(page.getByRole('option', { name: 'Supermercado' })).toBeVisible();
  await filtro.fill('Feira');
  await expect(page.getByText('Nenhuma subcategoria com esse nome').first()).toBeVisible();
  await page.getByRole('button', { name: 'Cadastrar “Feira”' }).click();

  const dialogo = page.getByRole('dialog', { name: 'Nova subcategoria' });
  await expect(dialogo.getByLabel('Nome')).toHaveValue('Feira');
  await dialogo.getByRole('button', { name: 'Salvar categoria' }).click();
  await expect(dialogo).toBeHidden();
  await expect(page.getByRole('combobox', { name: 'Subcategoria', exact: true })).toHaveText(
    'Feira',
  );
  await page.getByRole('button', { name: 'Lançar', exact: true }).click();

  await expect(page).toHaveURL(/\/lancamentos$/);
  expect(criadas).toEqual([
    { nome: 'Feira', tipo: 'DESPESA', categoriaPaiId: 'g1', fonteReceita: null },
  ]);
  expect(api.lancamentosCriados).toEqual([
    expect.objectContaining({ categoriaId: 'feira', descricao: 'Feira', valor: 30 }),
  ]);
});
