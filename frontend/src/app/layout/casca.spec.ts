import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { UsuarioResponse } from '../core/auth/autenticacao.models';
import { Sessao } from '../core/auth/sessao';
import { Tema } from '../core/config/tema';
import { ImportacaoDeExtrato } from '../features/importar/state/importacao-de-extrato';
import { AlertasDoOrcamento } from '../features/orcamento/state/alertas-do-orcamento';
import { Casca } from './casca';

describe('Casca', () => {
  let fixture: ComponentFixture<Casca>;
  const sair = vi.fn();
  const alternar = vi.fn();
  const abrirImportacao = vi.fn();
  const recarregarAlertas = vi.fn();
  const concluidas = signal(0);
  const usuario = signal<UsuarioResponse | null>({
    id: '1',
    nome: 'Ana Souza',
    email: 'ana@exemplo.com',
    emailConfirmado: true,
  });

  beforeEach(async () => {
    sair.mockReset();
    alternar.mockReset();
    abrirImportacao.mockReset();
    recarregarAlertas.mockReset();
    concluidas.set(0);
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Sessao, useValue: { usuario, sair } },
        { provide: Tema, useValue: { escuro: signal(true), alternar } },
        {
          provide: ImportacaoDeExtrato,
          useValue: { aberta: signal(false), abrir: abrirImportacao, concluidas },
        },
        {
          provide: AlertasDoOrcamento,
          useValue: {
            mes: signal('novembro'),
            alertas: signal([]),
            percentualDeAlerta: signal(0.9),
            acimaDoPrevisto: signal(0),
            recarregar: recarregarAlertas,
          },
        },
      ],
    });
    fixture = TestBed.createComponent(Casca);
    await fixture.whenStable();
  });

  function botao(rotulo: string): HTMLButtonElement {
    const botoes = Array.from(
      (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLButtonElement>('button'),
    );
    return botoes.find(
      (b) => b.textContent?.includes(rotulo) || b.getAttribute('aria-label') === rotulo,
    )!;
  }

  it('mostra o nome de quem entrou, com link para Minha conta', () => {
    const link = (fixture.nativeElement as HTMLElement).querySelector('a.usuario');
    expect(link?.textContent).toContain('Ana Souza');
    expect(link?.getAttribute('href')).toBe('/minha-conta');
  });

  it('sai da conta pelo botão Sair', () => {
    botao('Sair').click();
    expect(sair).toHaveBeenCalledTimes(1);
  });

  it('troca o tema pelo botão de sol e lua', () => {
    botao('Usar tema claro').click();
    expect(alternar).toHaveBeenCalledTimes(1);
  });

  it('abre o novo lançamento pela tecla N fora de campos de texto', () => {
    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'n' }));
    expect(navegar).toHaveBeenCalledWith('/lancar');

    navegar.mockClear();
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'n', ctrlKey: true }));
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'x' }));
    const campo = document.createElement('input');
    document.body.appendChild(campo);
    campo.dispatchEvent(new KeyboardEvent('keydown', { key: 'N', bubbles: true }));
    campo.remove();
    expect(navegar).not.toHaveBeenCalled();
  });

  it('abre a importação de extrato pelo botão do topo e pela tecla I', () => {
    botao('Importar extrato').click();
    expect(abrirImportacao).toHaveBeenCalledTimes(1);

    const router = TestBed.inject(Router);
    const navegar = vi.spyOn(router, 'navigateByUrl').mockResolvedValue(true);
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'i' }));
    expect(abrirImportacao).toHaveBeenCalledTimes(2);
    expect(navegar).not.toHaveBeenCalled();

    const campo = document.createElement('input');
    document.body.appendChild(campo);
    campo.dispatchEvent(new KeyboardEvent('keydown', { key: 'I', bubbles: true }));
    campo.remove();
    expect(abrirImportacao).toHaveBeenCalledTimes(2);
  });

  it('atualiza os avisos do orçamento ao trocar de tela e ao concluir uma importação', async () => {
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('app-sino-de-alertas'),
    ).not.toBeNull();
    expect(recarregarAlertas).not.toHaveBeenCalled();

    await TestBed.inject(Router).navigateByUrl('/');
    expect(recarregarAlertas).toHaveBeenCalledTimes(1);

    concluidas.set(1);
    await fixture.whenStable();
    expect(recarregarAlertas).toHaveBeenCalledTimes(2);
  });
});
