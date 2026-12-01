import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { UsuarioResponse } from '../../../../core/auth/autenticacao.models';
import { Sessao } from '../../../../core/auth/sessao';
import { AvisoDeConfirmacao } from './aviso-de-confirmacao';

describe('AvisoDeConfirmacao', () => {
  let fixture: ComponentFixture<AvisoDeConfirmacao>;
  let http: HttpTestingController;
  const usuario = signal<UsuarioResponse | null>(null);

  function elemento(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function botao(): HTMLButtonElement | null {
    return elemento().querySelector<HTMLButtonElement>('button');
  }

  async function abrir(emailConfirmado: boolean | null): Promise<void> {
    usuario.set(
      emailConfirmado === null
        ? null
        : { id: '1', nome: 'Ana', email: 'ana@exemplo.com', emailConfirmado },
    );
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: Sessao, useValue: { usuario } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(AvisoDeConfirmacao);
    await fixture.whenStable();
  }

  afterEach(() => http.verify());

  it('não aparece para quem já confirmou ou não está logado', async () => {
    await abrir(true);
    expect(elemento().textContent?.trim()).toBe('');

    usuario.set(null);
    await fixture.whenStable();
    expect(elemento().textContent?.trim()).toBe('');
  });

  it('pede a confirmação e reenvia o link uma vez', async () => {
    await abrir(false);
    expect(elemento().textContent).toContain('Confirme seu e-mail.');
    expect(elemento().textContent).toContain('ana@exemplo.com');

    botao()!.click();
    botao()!.click();
    await fixture.whenStable();

    const requisicao = http.expectOne('/api/auth/reenviar-confirmacao');
    expect(requisicao.request.method).toBe('POST');
    expect(elemento().textContent).toContain('Reenviando…');

    requisicao.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(elemento().textContent).toContain('Enviamos um novo link para ana@exemplo.com.');
    expect(botao()).toBeNull();
  });

  it('mostra o motivo quando o reenvio é recusado e deixa tentar de novo', async () => {
    await abrir(false);
    botao()!.click();
    await fixture.whenStable();

    http
      .expectOne('/api/auth/reenviar-confirmacao')
      .flush(
        { status: 429, message: 'Muitas tentativas seguidas. Tente de novo em 50 minutos.' },
        { status: 429, statusText: 'Too Many Requests' },
      );
    await fixture.whenStable();

    expect(elemento().querySelector('.erro')?.textContent).toContain('50 minutos');
    expect(botao()!.disabled).toBe(false);
  });

  it('some quando o e-mail é confirmado', async () => {
    await abrir(false);

    usuario.set({ id: '1', nome: 'Ana', email: 'ana@exemplo.com', emailConfirmado: true });
    await fixture.whenStable();

    expect(elemento().textContent?.trim()).toBe('');
  });
});
