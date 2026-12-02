import { ComponentFixture, TestBed } from '@angular/core/testing';
import { LinhaDoPrevisto } from './linhas-do-previsto';
import { BlocoDoPrevisto, PrevistoPorGrupo } from './previsto-por-grupo';

const linha = (dados: Partial<LinhaDoPrevisto>): LinhaDoPrevisto => ({
  id: 'x',
  nome: 'X',
  previsto: 0,
  realizado: 0,
  editavel: true,
  sub: true,
  raiz: false,
  filhos: [],
  ...dados,
});

const BLOCOS: BlocoDoPrevisto[] = [
  {
    titulo: 'Receitas',
    tipo: 'RECEITA',
    linhas: [
      linha({
        id: 'renda',
        nome: 'Receitas ativas',
        sub: false,
        raiz: true,
        editavel: false,
        previsto: 10000,
        filhos: ['decimo', 'salario'],
      }),
      linha({ id: 'decimo', nome: '13º Salário' }),
      linha({ id: 'salario', nome: 'Salários', previsto: 10000, realizado: 12130 }),
      linha({ id: 'avulsa', nome: 'Renda extra', sub: false, raiz: true }),
    ],
  },
  {
    titulo: 'Despesas',
    tipo: 'DESPESA',
    linhas: [
      linha({
        id: 'alimentacao',
        nome: 'Alimentação',
        sub: false,
        raiz: true,
        editavel: false,
        previsto: 1200,
        filhos: ['mercado', 'padaria'],
      }),
      linha({ id: 'mercado', nome: 'Supermercado', previsto: 1200 }),
      linha({ id: 'padaria', nome: 'Padaria' }),
      linha({
        id: 'moradia',
        nome: 'Moradia',
        sub: false,
        raiz: true,
        editavel: false,
        previsto: 50,
        filhos: ['luz', 'antiga'],
      }),
      linha({ id: 'luz', nome: 'Conta de luz' }),
      linha({ id: 'antiga', nome: 'Inativa', editavel: false, previsto: 50 }),
    ],
  },
];

describe('PrevistoPorGrupo', () => {
  let fixture: ComponentFixture<PrevistoPorGrupo>;
  const tela = () => fixture.componentInstance;
  const el = () => fixture.nativeElement as HTMLElement;
  const texto = () => el().textContent!.replace(/\s+/g, ' ');
  const cabecalhos = () => Array.from(el().querySelectorAll<HTMLButtonElement>('.cab-grupo'));

  beforeEach(async () => {
    fixture = TestBed.createComponent(PrevistoPorGrupo);
    fixture.componentRef.setInput('blocos', BLOCOS);
    await fixture.whenStable();
  });

  it('começa em Receitas com os grupos fechados e o total de cada um', () => {
    expect(cabecalhos().map((b) => b.getAttribute('aria-expanded'))).toEqual(['false']);
    expect(el().querySelector('.preenchidos')!.textContent!.trim()).toBe('1 de 2 com valor');
    expect(texto()).toContain('1 de 3 categorias com valor');
    expect(texto()).toContain('R$ 0,00');
    expect(el().querySelector('#previsto-salario')).toBeNull();
    expect(el().querySelector('#previsto-avulsa')).not.toBeNull();
  });

  it('abre e fecha um grupo e todos de uma vez', async () => {
    cabecalhos()[0].click();
    await fixture.whenStable();
    expect(el().querySelector('#previsto-salario')).not.toBeNull();
    expect(texto()).toContain('Fechar todos os grupos');

    cabecalhos()[0].click();
    await fixture.whenStable();
    expect(el().querySelector('#previsto-salario')).toBeNull();

    tela()['trocarTipo']('DESPESA');
    await fixture.whenStable();
    tela()['alternarTodos']();
    await fixture.whenStable();
    expect(cabecalhos().map((b) => b.getAttribute('aria-expanded'))).toEqual(['true', 'true']);
    tela()['alternarTodos']();
    await fixture.whenStable();
    expect(cabecalhos().map((b) => b.getAttribute('aria-expanded'))).toEqual(['false', 'false']);
  });

  it('soma no total do grupo o que foi editado nos filhos e avisa a edição', async () => {
    const editar = vi.fn();
    tela().editar.subscribe(editar);
    tela()['trocarTipo']('DESPESA');
    fixture.componentRef.setInput('editados', new Map([['padaria', 300]]));
    await fixture.whenStable();

    expect(cabecalhos()[0].textContent!.replace(/\s+/g, ' ')).toContain('R$ 1.500,00');
    tela()['alternar'](tela()['grupos']()[0]);
    tela()['alternar'](tela()['grupos']()[1]);
    await fixture.whenStable();
    expect(texto()).toContain('R$ 50,00');
    expect(el().querySelector('#previsto-antiga')).toBeNull();
  });

  it('busca sem acento e abre os grupos com resultado', async () => {
    tela()['trocarTipo']('DESPESA');
    tela()['busca'].set('LUZ');
    await fixture.whenStable();

    expect(
      tela()
        ['grupos']()
        .map((g) => [g.raiz.nome, g.filhos.map((f) => f.nome)]),
    ).toEqual([['Moradia', ['Conta de luz']]]);
    expect(cabecalhos()[0].getAttribute('aria-expanded')).toBe('true');
    expect(texto()).not.toContain('Abrir todos os grupos');
    tela()['alternar'](tela()['grupos']()[0]);
    expect(tela()['abertos']().size).toBe(0);

    tela()['busca'].set('aliment');
    expect(tela()['grupos']()[0].filhos).toHaveLength(2);
  });

  it('sem resultado no tipo aberto, oferece o outro tipo', async () => {
    tela()['trocarTipo']('DESPESA');
    tela()['busca'].set('salario');
    await fixture.whenStable();

    expect(texto()).toContain('Nenhuma categoria com “salario” em Despesas.');
    const ver = Array.from(el().querySelectorAll<HTMLButtonElement>('button')).find((b) =>
      b.textContent?.includes('Ver 2 em Receitas'),
    )!;
    ver.click();
    await fixture.whenStable();
    expect(tela()['tipo']()).toBe('RECEITA');
    expect(el().querySelector('#previsto-salario')).not.toBeNull();

    tela()['busca'].set('nada disso');
    await fixture.whenStable();
    expect(tela()['resultadoNoOutroTipo']()).toBeNull();
  });

  it('mostra aviso quando não há categorias', async () => {
    fixture.componentRef.setInput('blocos', [{ titulo: 'Receitas', tipo: 'RECEITA', linhas: [] }]);
    await fixture.whenStable();
    expect(texto()).toContain('Nenhuma categoria disponível.');
    expect(tela()['resultadoNoOutroTipo']()).toBeNull();
  });

  it('mostra o total de cada tipo nas abas e quantas categorias do grupo têm valor', async () => {
    fixture.componentRef.setInput('editados', new Map([['padaria', 300]]));
    await fixture.whenStable();
    const abas = Array.from(el().querySelectorAll('.opcao-tipo')).map((a) =>
      Array.from(a.children).map((parte) => parte.textContent!.replace(/\s+/g, ' ').trim()),
    );
    expect(abas).toEqual([
      ['Receitas', 'R$ 10.000,00'],
      ['Despesas', 'R$ 1.550,00'],
    ]);

    tela()['trocarTipo']('DESPESA');
    await fixture.whenStable();
    const chips = Array.from(el().querySelectorAll('.preenchidos'));
    expect(chips.map((c) => c.textContent!.trim())).toEqual([
      '2 de 2 com valor',
      '1 de 2 com valor',
    ]);
    expect(chips[0].classList).toContain('completo');

    fixture.componentRef.setInput('editados', new Map());
    await fixture.whenStable();
    expect(el().querySelectorAll('.preenchidos')[0].textContent!.trim()).toBe('1 de 2 com valor');
    tela()['busca'].set('luz');
    await fixture.whenStable();
    expect(el().querySelector('.preenchidos')!.textContent!.trim()).toBe('1 de 2 com valor');
  });

  it('conta as categorias no singular quando o grupo tem uma só sem valor', async () => {
    fixture.componentRef.setInput('blocos', [
      {
        titulo: 'Despesas',
        tipo: 'DESPESA',
        linhas: [
          linha({
            id: 'pet',
            nome: 'Pet',
            sub: false,
            raiz: true,
            editavel: false,
            filhos: ['racao'],
          }),
          linha({ id: 'racao', nome: 'Ração' }),
        ],
      },
    ]);
    await fixture.whenStable();
    expect(el().querySelector('.preenchidos')!.textContent!.trim()).toBe('1 categoria');
    expect(el().querySelector('.cab-grupo strong')!.classList).toContain('zerado');
  });

  it('filtra só as categorias com valor e abre os grupos que sobram', async () => {
    tela()['trocarTipo']('DESPESA');
    tela()['soComValor'].set(true);
    fixture.componentRef.setInput('editados', new Map([['luz', 0]]));
    await fixture.whenStable();

    expect(
      tela()
        ['grupos']()
        .map((g) => [g.raiz.nome, g.filhos.map((f) => f.nome)]),
    ).toEqual([
      ['Alimentação', ['Supermercado']],
      ['Moradia', ['Conta de luz', 'Inativa']],
    ]);
    expect(cabecalhos().map((b) => b.getAttribute('aria-expanded'))).toEqual(['true', 'true']);
    expect(texto()).not.toContain('Abrir todos os grupos');
    tela()['alternar'](tela()['grupos']()[0]);
    expect(tela()['abertos']().size).toBe(0);

    tela()['trocarTipo']('RECEITA');
    tela()['busca'].set('renda');
    await fixture.whenStable();
    expect(tela()['grupos']()).toEqual([]);
    tela()['busca'].set('');
    await fixture.whenStable();
    expect(
      tela()
        ['grupos']()
        .map((g) => g.raiz.nome),
    ).toEqual(['Receitas ativas']);
  });

  it('avisa quando nenhuma categoria tem valor e volta a mostrar todas', async () => {
    fixture.componentRef.setInput('blocos', [
      {
        titulo: 'Despesas',
        tipo: 'DESPESA',
        linhas: [linha({ id: 'luz', nome: 'Luz', sub: false, raiz: true })],
      },
    ]);
    tela()['soComValor'].set(true);
    await fixture.whenStable();
    expect(texto()).toContain('Nenhuma categoria com valor em Despesas.');
    Array.from(el().querySelectorAll<HTMLButtonElement>('button'))
      .find((b) => b.textContent?.includes('Mostrar todas'))!
      .click();
    await fixture.whenStable();
    expect(tela()['soComValor']()).toBe(false);
    expect(el().querySelector('#previsto-luz')).not.toBeNull();
  });

  it('marca a linha alterada e esconde o realizado quando pedido', async () => {
    fixture.componentRef.setInput(
      'editados',
      new Map([
        ['avulsa', 50],
        ['salario', 10000],
      ]),
    );
    fixture.componentRef.setInput('comRealizado', false);
    tela()['alternarTodos']();
    await fixture.whenStable();

    expect(el().querySelectorAll('.alterado')).toHaveLength(1);
    expect(el().querySelector('label[for="previsto-avulsa"] .alterado')).not.toBeNull();
    expect(el().classList).toContain('sem-realizado');
    expect(texto()).not.toContain('Realizado');
    expect(texto()).not.toContain('R$ 12.130,00');
  });

  it('Enter leva ao próximo campo e fica no último', async () => {
    tela()['alternarTodos']();
    await fixture.whenStable();
    const campos = Array.from(el().querySelectorAll<HTMLInputElement>('input.campo-previsto'));
    expect(campos.map((c) => c.id)).toEqual([
      'previsto-decimo',
      'previsto-salario',
      'previsto-avulsa',
    ]);

    campos[0].focus();
    const enter = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    campos[0].dispatchEvent(enter);
    expect(document.activeElement).toBe(campos[1]);
    expect(enter.defaultPrevented).toBe(true);

    campos[2].focus();
    const ultimo = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true });
    campos[2].dispatchEvent(ultimo);
    expect(document.activeElement).toBe(campos[2]);
    expect(ultimo.defaultPrevented).toBe(false);
  });

  it('começa no primeiro tipo recebido e mantém a escolha quando os blocos mudam', async () => {
    fixture.componentRef.setInput('blocos', [...BLOCOS].reverse());
    await fixture.whenStable();
    expect(tela()['tipo']()).toBe('DESPESA');

    tela()['trocarTipo']('RECEITA');
    fixture.componentRef.setInput('blocos', [...BLOCOS].reverse());
    await fixture.whenStable();
    expect(tela()['tipo']()).toBe('RECEITA');
  });
});
