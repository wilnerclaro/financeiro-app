import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, provideRouter } from '@angular/router';
import { Sessao } from '../../../../core/auth/sessao';
import { ConfirmarEmail } from './confirmar-email';

describe('ConfirmarEmail', () => {
  let fixture: ComponentFixture<ConfirmarEmail>;
  let http: HttpTestingController;
  let location: Location;
  const marcarEmailConfirmado = vi.fn();

  async function abrir(fragmento: string | null): Promise<void> {
    marcarEmailConfirmado.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: fragmento } } },
        { provide: Sessao, useValue: { marcarEmailConfirmado } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    location = TestBed.inject(Location);
    vi.spyOn(location, 'replaceState');
    fixture = TestBed.createComponent(ConfirmarEmail);
    await fixture.whenStable();
  }

  function elemento(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function titulo(): string {
    return elemento().querySelector('h1')?.textContent ?? '';
  }

  afterEach(() => http.verify());

  it('confirma com o código do link, tira o código da barra e atualiza a sessão', async () => {
    await abrir('token=codigo-do-email');

    expect(location.replaceState).toHaveBeenCalledWith('/confirmar-email');
    expect(titulo()).toContain('Confirmando seu e-mail…');
    expect(elemento().querySelector('.trocar')).toBeNull();

    const requisicao = http.expectOne('/api/auth/confirmar-email');
    expect(requisicao.request.body).toEqual({ token: 'codigo-do-email' });
    requisicao.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(titulo()).toContain('E-mail confirmado');
    expect(marcarEmailConfirmado).toHaveBeenCalled();
    expect(elemento().querySelector('.trocar a')?.getAttribute('href')).toBe('/');
  });

  it('mostra o motivo quando o link é recusado', async () => {
    await abrir('token=vencido');

    http
      .expectOne('/api/auth/confirmar-email')
      .flush(
        { status: 400, message: 'Este link de confirmação é inválido ou já expirou.' },
        { status: 400, statusText: 'Bad Request' },
      );
    await fixture.whenStable();

    expect(titulo()).toContain('Não deu para confirmar');
    expect(elemento().querySelector('[role="alert"]')?.textContent).toContain('já expirou');
    expect(marcarEmailConfirmado).not.toHaveBeenCalled();
  });

  it('sem o código, explica que o link está incompleto e não chama a API', async () => {
    await abrir(null);

    expect(location.replaceState).not.toHaveBeenCalled();
    expect(titulo()).toContain('Link incompleto');
    http.expectNone('/api/auth/confirmar-email');
  });
});
