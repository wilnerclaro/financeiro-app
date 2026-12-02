import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { Select } from 'primeng/select';
import {
  CATEGORIAS,
  CONTAS,
  categoria,
  conta,
  pagina,
  provedoresDeTeste,
} from '../../../../../testing/dados-de-teste';
import { ItemExtrato } from '../../../../shared/api/importacoes-api';
import { ImportacaoDeExtrato } from '../../state/importacao-de-extrato';
import { ImportarExtrato } from './importar-extrato';

const ITEM: ItemExtrato = {
  identificador: 'fit1',
  data: '2026-11-10',
  descricao: 'Mercado',
  valor: 100,
  tipo: 'DESPESA',
  jaImportado: false,
  possivelDuplicado: false,
  importavel: true,
  motivo: null,
};

const URL_CONTAS = '/api/contas?ativa=true&size=200&sort=nome';
const URL_CATEGORIAS = '/api/categorias?ativa=true&size=500&sort=nome';

describe('Importar extrato', () => {
  let fixture: ComponentFixture<ImportarExtrato>;
  let http: HttpTestingController;
  let importacao: ImportacaoDeExtrato;
  const tela = () => fixture.componentInstance;
  const elemento = () => fixture.nativeElement as HTMLElement;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        ...provedoresDeTeste(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    importacao = TestBed.inject(ImportacaoDeExtrato);
    fixture = TestBed.createComponent(ImportarExtrato);
  });
  afterEach(() => http.verify());

  async function abrir(contas = CONTAS, contaId: string | null = null) {
    importacao.abrir(contaId);
    TestBed.tick();
    http.expectOne(URL_CONTAS).flush(pagina(contas));
    http.expectOne(URL_CATEGORIAS).flush(pagina(CATEGORIAS));
    await fixture.whenStable();
  }

  function arquivo(nome = 'extrato.ofx', tamanho = 20) {
    const input = document.createElement('input');
    input.type = 'file';
    const file = new File([new Uint8Array(tamanho)], nome);
    Object.defineProperty(input, 'files', { value: [file] });
    tela()['escolherArquivo']({ target: input } as unknown as Event);
    return file;
  }

  function responderRevisao(
    itens = [ITEM],
    contaId = 'c1',
    vencimentoDaFatura: string | null = null,
  ) {
    const req = http.expectOne('/api/importacoes/revisar');
    expect(req.request.body).toBeInstanceOf(FormData);
    expect(req.request.body.get('contaId')).toBe(contaId);
    expect(req.request.headers.has('Content-Type')).toBe(false);
    req.flush({
      formato: 'OFX',
      banco: null,
      vencimentoDaFatura,
      contaId,
      nomeConta: contaId === 'c3' ? 'Cartão Roxo' : 'Banco Azul',
      moeda: 'BRL',
      itens,
    });
  }

  it('só busca contas e categorias quando o modal abre', async () => {
    await fixture.whenStable();
    http.expectNone(URL_CONTAS);
    await abrir();
    expect(
      tela()
        ['contas']()
        .map((c) => c.id),
    ).toEqual(['c1', 'c3']);
    expect(elemento().textContent).toContain('Arraste o extrato aqui');
    expect(elemento().textContent).toContain('PDF, CSV ou OFX de até 2 MB');
  });

  it('já vem com a conta escolhida em Contas', async () => {
    const poupanca = conta({ id: 'c9', nome: 'Poupança', tipo: 'POUPANCA' });
    await abrir([...CONTAS, poupanca], 'c9');
    expect(tela()['contaId']()).toBe('c9');
    arquivo();
    tela()['revisar']();
    responderRevisao([ITEM], 'c9');
  });

  it('sugere a conta bancária antes do cartão e mostra o tipo de cada conta', async () => {
    await abrir([CONTAS[2], CONTAS[0]]);
    expect(tela()['contaId']()).toBe('c1');
    expect(
      tela()
        ['opcoesContas']()
        .map((o) => o.tipo),
    ).toEqual(['Cartão de crédito', 'Conta corrente']);
  });

  it('sugere o cartão quando ele é a única conta que recebe importação', async () => {
    await abrir([CONTAS[2]]);
    expect(tela()['contaId']()).toBe('c3');
  });

  it('importa a fatura no cartão e avisa o vencimento em que as compras entram', async () => {
    await abrir(CONTAS, 'c3');
    expect(tela()['contaId']()).toBe('c3');
    arquivo('fatura.pdf');
    tela()['revisar']();
    responderRevisao([ITEM], 'c3', '2026-12-01');
    await fixture.whenStable();
    expect(tela()['vencimentoDaFatura']()).toBe('2026-12-01');
    expect(elemento().textContent).toContain('Fatura com vencimento em 01/12/2026');
    tela()['recomecar']();
    expect(tela()['vencimentoDaFatura']()).toBeNull();
  });

  it('marca a fatura importada como paga pela conta do banco ligada ao cartão', async () => {
    const nubank = conta({ id: 'c4', nome: 'Nubank' });
    const cartaoNubank = conta({
      id: 'c5',
      nome: 'Cartão Nubank',
      tipo: 'CARTAO_CREDITO',
      contaPagamentoId: 'c4',
    });
    await abrir([...CONTAS, nubank, cartaoNubank], 'c4');
    arquivo('fatura.pdf');
    tela()['revisar']();
    http.expectOne('/api/importacoes/revisar').flush({
      formato: 'PDF',
      banco: 'Inter',
      vencimentoDaFatura: '2026-12-01',
      contaId: 'c5',
      nomeConta: 'Cartão Nubank',
      moeda: 'BRL',
      itens: [ITEM],
    });
    await fixture.whenStable();

    expect(elemento().textContent).toContain('Esta fatura já foi paga');
    expect(elemento().textContent).toContain('Marque se já pagou');
    expect(tela()['contaPagamentoId']()).toBe('c4');
    expect(tela()['dataPagamento']()).toEqual(new Date(2026, 10, 15));
    tela()['categorizar']('fit1', 'cat-mercado');
    tela()['faturaPaga'].set(true);
    await fixture.whenStable();
    expect(elemento().textContent).toContain('Pago com');
    tela()['contaPagamentoId'].set(null);
    expect(tela()['podeConfirmar']()).toBe(false);
    tela()['contaPagamentoId'].set('c4');
    tela()['confirmar']();

    const confirmar = http.expectOne('/api/importacoes/confirmar');
    expect(confirmar.request.body.get('contaId')).toBe('c4');
    expect(confirmar.request.body.get('contaPagamentoId')).toBe('c4');
    expect(confirmar.request.body.get('dataPagamento')).toBe('2026-11-15');
    confirmar.flush({ importados: 1, ignorados: 0, parcelasFuturas: 0, faturaPaga: 100 });
    await fixture.whenStable();
    expect(elemento().textContent?.replace(/\s+/g, ' ')).toContain(
      'Fatura de R$ 100,00 paga com Nubank.',
    );
  });

  it('sugere a data do vencimento já passado e não manda pagamento sem marcar', async () => {
    await abrir(CONTAS, 'c3');
    arquivo('fatura.pdf');
    tela()['revisar']();
    responderRevisao([ITEM], 'c3', '2026-11-10');
    await fixture.whenStable();
    expect(tela()['contaPagamentoId']()).toBe('c1');
    expect(tela()['dataPagamento']()).toEqual(new Date(2026, 10, 10));
    tela()['categorizar']('fit1', 'cat-mercado');
    tela()['confirmar']();

    const confirmar = http.expectOne('/api/importacoes/confirmar');
    expect(confirmar.request.body.get('contaPagamentoId')).toBeNull();
    confirmar.flush({ importados: 1, ignorados: 0, parcelasFuturas: 0, faturaPaga: null });
    await fixture.whenStable();
    expect(elemento().textContent).not.toContain('paga com');
  });

  it('rejeita outros formatos, arquivos vazios e maiores que 2 MB', async () => {
    await abrir();
    arquivo('planilha.xlsx');
    expect(tela()['arquivo']()).toBeNull();
    expect(tela()['erro']()).toBe('Escolha o extrato em PDF, CSV ou OFX.');
    arquivo('vazio.ofx', 0);
    expect(tela()['arquivo']()).toBeNull();
    arquivo('grande.ofx', 2 * 1024 * 1024 + 1);
    expect(tela()['arquivo']()).toBeNull();
    arquivo('extrato.csv');
    expect(tela()['arquivo']()?.name).toBe('extrato.csv');
    arquivo('extrato.OFX');
    expect(tela()['arquivo']()?.name).toBe('extrato.OFX');
    expect(tela()['erro']()).toBe('');
    tela()['trocarArquivo']();
    expect(tela()['arquivo']()).toBeNull();
  });

  it('aceita o arquivo arrastado para a área de envio', async () => {
    await abrir();
    const preventDefault = vi.fn();
    tela()['arrastar']({ preventDefault } as unknown as DragEvent);
    expect(tela()['arrastando']()).toBe(true);
    const file = new File([new Uint8Array(10)], 'extrato.ofx');
    tela()['soltar']({ preventDefault, dataTransfer: { files: [file] } } as unknown as DragEvent);
    expect(preventDefault).toHaveBeenCalledTimes(2);
    expect(tela()['arrastando']()).toBe(false);
    expect(tela()['arquivo']()).toBe(file);
    await fixture.whenStable();
    expect(elemento().textContent).toContain('extrato.ofx');
  });

  it('revisa sem criar lançamentos e só confirma linhas válidas com categoria', async () => {
    await abrir();
    const file = arquivo();
    tela()['revisar']();
    responderRevisao([
      ITEM,
      { ...ITEM, identificador: 'fit2', jaImportado: true },
      { ...ITEM, identificador: 'fit3', importavel: false, motivo: 'Transferência' },
    ]);
    await fixture.whenStable();
    expect(elemento().textContent).toContain('Revise antes de importar');
    expect(tela()['selecionadas']()).toHaveLength(1);
    expect(tela()['faltamCategorias']()).toBe(1);
    expect(tela()['podeConfirmar']()).toBe(false);
    tela()['selecionar']('fit2', true);
    tela()['selecionar']('fit3', true);
    expect(tela()['selecionadas']()).toHaveLength(1);
    tela()['confirmar']();
    http.expectNone('/api/importacoes/confirmar');
    tela()['categorizar']('fit1', 'cat-mercado');
    expect(tela()['podeConfirmar']()).toBe(true);
    expect(tela()['totalDespesas']()).toBe(100);
    tela()['confirmar']();
    const confirmar = http.expectOne('/api/importacoes/confirmar');
    expect(confirmar.request.body.get('arquivo')).toEqual(file);
    expect(JSON.parse(confirmar.request.body.get('selecoes'))).toEqual([
      { identificador: 'fit1', categoriaId: 'cat-mercado' },
    ]);
    confirmar.flush({ importados: 1, ignorados: 2, parcelasFuturas: 3 });
    await fixture.whenStable();
    expect(elemento().textContent).toContain('Importação concluída');
    expect(elemento().textContent?.replace(/\s+/g, ' ')).toContain(
      '3 parcela(s) seguinte(s) já lançada(s) nas próximas faturas.',
    );
    expect(importacao.concluidas()).toBe(1);
    http.expectNone('/api/lancamentos-financeiros');
    tela()['recomecar']();
    expect(tela()['arquivo']()).toBeNull();
    expect(tela()['linhas']()).toEqual([]);
    expect(tela()['resultado']()).toBeNull();
    expect(tela()['etapa']()).toBe('enviar');
  });

  it('separa receitas e despesas em blocos que recolhem, cada um com as categorias do tipo', async () => {
    await abrir();
    arquivo();
    tela()['revisar']();
    responderRevisao([
      ITEM,
      { ...ITEM, identificador: 'fit2', descricao: 'Padaria', valor: 20.5 },
      { ...ITEM, identificador: 'fit3', descricao: 'Salário', valor: 8000, tipo: 'RECEITA' },
    ]);
    await fixture.whenStable();

    const resumo = tela()
      ['secoes']()
      .map((s) => [s.titulo, s.linhas.length, s.total, s.semCategoria]);
    expect(resumo).toEqual([
      ['Receitas', 1, 8000, 1],
      ['Despesas', 2, 120.5, 2],
    ]);
    const cabecalhos = () =>
      Array.from(elemento().querySelectorAll<HTMLButtonElement>('.cab-secao'));
    expect(cabecalhos().map((b) => b.getAttribute('aria-expanded'))).toEqual(['true', 'true']);
    expect(cabecalhos()[1].textContent).toContain('2 sem categoria');
    expect(
      tela()
        ['categoriasPorTipo']()
        .RECEITA.map((o) => o.label),
    ).toEqual(['Receitas ativas', 'Receitas ativas › Salários']);

    cabecalhos()[1].click();
    await fixture.whenStable();
    expect(cabecalhos()[1].getAttribute('aria-expanded')).toBe('false');
    expect(elemento().querySelector('#lista-DESPESA')).toBeNull();
    expect(elemento().querySelector('#lista-RECEITA')).not.toBeNull();

    tela()['categorizar']('fit3', 'cat-salario');
    expect(tela()['secoes']()[0].semCategoria).toBe(0);
    tela()['alternarSecao']('DESPESA');
    expect(tela()['recolhidas']().size).toBe(0);
    tela()['alternarSecao']('RECEITA');
    tela()['recomecar']();
    expect(tela()['recolhidas']().size).toBe(0);
  });

  it('cadastra a categoria que faltou e já aplica na linha', async () => {
    await abrir();
    arquivo();
    tela()['revisar']();
    responderRevisao([{ ...ITEM, tipo: 'RECEITA', descricao: 'Freela' }]);
    await fixture.whenStable();
    const seletor = { hide: vi.fn() } as unknown as Select;
    tela()['filtroDaCategoria'].set('Freelance');
    tela()['cadastrarCategoria'](tela()['linhas']()[0], seletor);
    expect(seletor.hide).toHaveBeenCalled();
    expect(tela()['novaCategoria']()).toEqual({
      tipo: 'RECEITA',
      categoriaPaiId: null,
      nome: 'Freelance',
    });
    expect(tela()['gruposParaNovaCategoria']()).toEqual([
      { label: 'Receitas ativas', value: 'cat-renda' },
    ]);

    const freelance = categoria({
      id: 'cat-freela',
      categoriaPaiId: 'cat-renda',
      nomeCategoriaPai: 'Receitas ativas',
      nome: 'Freelance',
      tipo: 'RECEITA',
    });
    tela()['categoriaCriada'](freelance);
    expect(tela()['novaCategoria']()).toBeNull();
    expect(tela()['linhas']()[0].categoriaId).toBe('cat-freela');
    expect(
      tela()
        ['categoriasPorTipo']()
        .RECEITA.map((o) => o.label),
    ).toContain('Receitas ativas › Freelance');

    tela()['fecharNovaCategoria']();
    tela()['categoriaCriada'](freelance);
    expect(tela()['categoriasPorTipo']().RECEITA).toHaveLength(3);
    tela()['recomecar']();
    expect(tela()['categoriasPorTipo']().RECEITA).toHaveLength(2);
  });

  it('mostra só o bloco do tipo que veio no extrato', async () => {
    await abrir();
    arquivo();
    tela()['revisar']();
    responderRevisao();
    await fixture.whenStable();
    expect(
      tela()
        ['secoes']()
        .map((s) => s.titulo),
    ).toEqual(['Despesas']);
  });

  it('deixa desmarcado o que parece já lançado e mostra o banco do arquivo', async () => {
    await abrir();
    arquivo('extrato.PDF');
    expect(tela()['erro']()).toBe('');
    tela()['revisar']();
    http.expectOne('/api/importacoes/revisar').flush({
      formato: 'PDF',
      banco: 'Itaú',
      vencimentoDaFatura: null,
      contaId: 'c1',
      nomeConta: 'Banco Azul',
      moeda: 'BRL',
      itens: [ITEM, { ...ITEM, identificador: 'fit2', possivelDuplicado: true }],
    });
    await fixture.whenStable();
    expect(
      tela()
        ['selecionadas']()
        .map((l) => l.identificador),
    ).toEqual(['fit1']);
    expect(elemento().textContent).toContain('Parece já lançada');
    expect(elemento().textContent).toContain('Itaú');
    tela()['selecionar']('fit2', true);
    expect(tela()['selecionadas']()).toHaveLength(2);
    tela()['recomecar']();
    expect(tela()['banco']()).toBeNull();
  });

  it('mantém a revisão para nova tentativa quando a confirmação falha', async () => {
    await abrir();
    arquivo();
    tela()['revisar']();
    responderRevisao();
    tela()['categorizar']('fit1', 'cat-mercado');
    tela()['confirmar']();
    expect(tela()['ocupado']()).toBe(true);
    tela()['fechar']();
    expect(importacao.aberta()).toBe(true);
    http
      .expectOne('/api/importacoes/confirmar')
      .flush({ message: 'Tente novamente.' }, { status: 503, statusText: 'Unavailable' });
    expect(tela()['etapa']()).toBe('revisar');
    expect(tela()['linhas']()[0].categoriaId).toBe('cat-mercado');
    expect(tela()['erro']()).toContain('Tente novamente');
    expect(tela()['podeConfirmar']()).toBe(true);
    expect(importacao.concluidas()).toBe(0);
    tela()['selecionar']('fit1', false);
    expect(tela()['podeConfirmar']()).toBe(false);
  });

  it('permite corrigir arquivo inválido após falha de leitura', async () => {
    await abrir();
    arquivo();
    tela()['revisar']();
    http
      .expectOne('/api/importacoes/revisar')
      .flush({ message: 'Arquivo inválido.' }, { status: 400, statusText: 'Bad Request' });
    expect(tela()['etapa']()).toBe('enviar');
    expect(tela()['erro']()).toContain('Arquivo inválido');
    expect(tela()['ocupado']()).toBe(false);
  });

  it('oferece cadastro de conta quando não há conta bancária', async () => {
    const navegar = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    await abrir([]);
    expect(elemento().textContent).toContain(
      'Cadastre uma conta corrente, poupança ou cartão de crédito',
    );
    expect(elemento().querySelector('input[type=file]')).toBeNull();
    tela()['irPara']('/contas');
    expect(importacao.aberta()).toBe(false);
    expect(navegar).toHaveBeenCalledWith('/contas');
  });

  it('repete o carregamento após falha de conexão', async () => {
    importacao.abrir();
    TestBed.tick();
    http.expectOne(URL_CONTAS).flush({}, { status: 503, statusText: 'Unavailable' });
    http.expectOne(URL_CATEGORIAS);
    await fixture.whenStable();
    expect(elemento().textContent).toContain('Não foi possível carregar suas contas');
    tela()['dados'].reload();
    TestBed.tick();
    http.expectOne(URL_CONTAS).flush(pagina(CONTAS));
    http.expectOne(URL_CATEGORIAS).flush(pagina(CATEGORIAS));
    await fixture.whenStable();
    expect(tela()['contas']()).toHaveLength(2);
  });

  it('fecha e recomeça do zero na próxima abertura', async () => {
    await abrir();
    arquivo();
    tela()['fechar']();
    expect(importacao.aberta()).toBe(false);
    tela()['aoFechar']();
    expect(tela()['arquivo']()).toBeNull();
    expect(tela()['etapa']()).toBe('enviar');
  });
});
