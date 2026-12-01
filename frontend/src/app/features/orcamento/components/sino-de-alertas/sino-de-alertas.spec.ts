import { computed, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { alerta } from '../../../../../testing/dados-de-teste';
import { AlertaDoOrcamento } from '../../../../shared/api/api.models';
import { brl } from '../../../../shared/util/formatacao';
import { AlertasDoOrcamento } from '../../state/alertas-do-orcamento';
import { SinoDeAlertas } from './sino-de-alertas';

describe('SinoDeAlertas', () => {
  let fixture: ComponentFixture<SinoDeAlertas>;
  const lista = signal<AlertaDoOrcamento[]>([]);
  const percentualDeAlerta = signal<number | null>(0.9);

  beforeEach(async () => {
    lista.set([]);
    percentualDeAlerta.set(0.9);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'orcamento', children: [] }]),
        {
          provide: AlertasDoOrcamento,
          useValue: {
            mes: signal('novembro'),
            alertas: lista,
            percentualDeAlerta,
            acimaDoPrevisto: computed(
              () => lista().filter((a) => a.nivel === 'ACIMA_DO_PREVISTO').length,
            ),
          },
        },
      ],
    });
    fixture = TestBed.createComponent(SinoDeAlertas);
    await fixture.whenStable();
  });

  const el = () => fixture.nativeElement as HTMLElement;
  const texto = () => document.body.textContent!.replace(/\s+/g, ' ');
  const sino = () => el().querySelector<HTMLButtonElement>('button')!;

  async function abrir(): Promise<void> {
    sino().click();
    await fixture.whenStable();
  }

  it('sem avisos não mostra contador e explica que está tudo dentro do previsto', async () => {
    expect(el().querySelector('.contador')).toBeNull();
    expect(sino().getAttribute('aria-label')).toBe('Avisos do orçamento, nenhum agora');

    await abrir();
    expect(texto()).toContain('Orçamento de novembro');
    expect(texto()).toContain('Avisa a partir de 90% do previsto');
    expect(texto()).toContain('Nenhuma categoria perto do limite.');
  });

  it('conta as categorias e fica vermelho quando alguma passou', async () => {
    lista.set([alerta({ nivel: 'NO_LIMITE', percentualRealizado: 0.92 })]);
    await fixture.whenStable();
    expect(el().querySelector('.contador')!.textContent!.trim()).toBe('1');
    expect(el().querySelector('.contador.acima')).toBeNull();
    expect(sino().getAttribute('aria-label')).toContain('1 categoria perto ou acima');

    lista.set([alerta(), alerta({ categoriaId: 'cat-padaria', nome: 'Padaria', grupo: null })]);
    await fixture.whenStable();
    expect(el().querySelector('.contador.acima')!.textContent!.trim()).toBe('2');
    expect(sino().getAttribute('aria-label')).toContain('2 categorias');
  });

  it('lista cada categoria com o uso e leva ao orçamento', async () => {
    lista.set([
      alerta(),
      alerta({
        categoriaId: 'cat-padaria',
        nome: 'Padaria',
        grupo: null,
        nivel: 'NO_LIMITE',
        previsto: 200,
        realizado: 184,
        desvio: -16,
        percentualRealizado: 0.92,
      }),
    ]);
    percentualDeAlerta.set(null);
    await fixture.whenStable();
    await abrir();

    expect(texto()).toContain('Supermercado passou do previsto');
    expect(texto()).toContain(`Alimentação · ${brl(1045)} de ${brl(1000)}`.replace(/\s+/g, ' '));
    expect(texto()).toContain('104,5%');
    expect(texto()).toContain('Padaria chegou a 92% do previsto');
    expect(texto()).not.toContain('Avisa a partir');
    const itens = document.querySelectorAll<HTMLAnchorElement>('a.item');
    expect(itens).toHaveLength(2);
    expect(itens[0].getAttribute('href')).toBe('/orcamento');
    expect(itens[0].classList).toContain('acima');
    expect(document.querySelector<HTMLElement>('a.item .enchimento')!.style.width).toBe('100%');
    itens[1].click();
    await fixture.whenStable();
    expect(TestBed.inject(Router).url).toBe('/orcamento');
  });
});
