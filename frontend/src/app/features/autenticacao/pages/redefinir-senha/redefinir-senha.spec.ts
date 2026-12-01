import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, Router, provideRouter } from '@angular/router';
import { RedefinirSenha, tokenDoFragmento } from './redefinir-senha';

describe('tokenDoFragmento', () => {
  it('lê o código só do fragmento token=', () => {
    expect(tokenDoFragmento('token=abc')).toBe('abc');
    expect(tokenDoFragmento('token=')).toBeNull();
    expect(tokenDoFragmento('outra=abc')).toBeNull();
    expect(tokenDoFragmento(null)).toBeNull();
  });
});

describe('RedefinirSenha', () => {
  let fixture: ComponentFixture<RedefinirSenha>;
  let http: HttpTestingController;
  let router: Router;
  let location: Location;

  async function abrir(fragmento: string | null): Promise<void> {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: ActivatedRoute, useValue: { snapshot: { fragment: fragmento } } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    router = TestBed.inject(Router);
    location = TestBed.inject(Location);
    vi.spyOn(router, 'navigate').mockResolvedValue(true);
    vi.spyOn(location, 'replaceState');
    fixture = TestBed.createComponent(RedefinirSenha);
    await fixture.whenStable();
  }

  function elemento(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function digitar(valor: string): void {
    const campo = elemento().querySelector<HTMLInputElement>('#senha')!;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
  }

  async function enviar(): Promise<void> {
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
    await fixture.whenStable();
  }

  function alerta(): string {
    return elemento().querySelector('p-message[role="alert"]')?.textContent ?? '';
  }

  afterEach(() => http.verify());

  describe('com o link do e-mail', () => {
    beforeEach(() => abrir('token=codigo-do-email'));

    it('tira o código da barra de endereço e pede a nova senha', () => {
      expect(location.replaceState).toHaveBeenCalledWith('/redefinir-senha');
      expect(elemento().querySelector('h1')?.textContent).toContain('Crie uma nova senha');
      expect(elemento().querySelector('label[for="senha"]')?.textContent).toContain('Nova senha');
    });

    it('segue as regras da senha antes de chamar a API', async () => {
      await enviar();
      expect(elemento().textContent).toContain('Crie uma senha.');

      digitar('somenteletras');
      await enviar();
      expect(elemento().textContent).toContain('A senha precisa seguir as regras abaixo.');
      expect(elemento().querySelectorAll('.regras li.ok')).toHaveLength(2);

      http.expectNone('/api/auth/redefinir-senha');
    });

    it('salva a nova senha e volta para o login com o aviso', async () => {
      digitar('nova-senha-456');
      await enviar();
      await enviar();

      const requisicao = http.expectOne('/api/auth/redefinir-senha');
      expect(requisicao.request.body).toEqual({
        token: 'codigo-do-email',
        senha: 'nova-senha-456',
      });
      expect(elemento().querySelector('button[type="submit"]')?.textContent).toContain('Salvando…');

      requisicao.flush(null, { status: 204, statusText: 'No Content' });
      await fixture.whenStable();

      expect(router.navigate).toHaveBeenCalledWith(['/login'], {
        queryParams: { senhaAlterada: 'sim' },
      });
    });

    it('link vencido mostra a mensagem e o caminho para pedir outro', async () => {
      digitar('nova-senha-456');
      await enviar();

      http
        .expectOne('/api/auth/redefinir-senha')
        .flush(
          { status: 400, message: 'Este link para criar uma nova senha é inválido ou já expirou.' },
          { status: 400, statusText: 'Bad Request' },
        );
      await fixture.whenStable();

      expect(alerta()).toContain('já expirou');
      expect(elemento().querySelector('p-message[role="alert"] a')?.getAttribute('href')).toBe(
        '/esqueci-senha',
      );
    });

    it('erro na senha vindo da API aparece no campo e some ao digitar', async () => {
      digitar('nova-senha-456');
      await enviar();

      http.expectOne('/api/auth/redefinir-senha').flush(
        {
          status: 400,
          message: 'Existem campos inválidos na requisição.',
          fieldErrors: [{ field: 'senha', message: 'A senha deve ter entre 8 e 72 caracteres.' }],
        },
        { status: 400, statusText: 'Bad Request' },
      );
      await fixture.whenStable();

      expect(elemento().textContent).toContain('A senha deve ter entre 8 e 72 caracteres.');
      expect(elemento().querySelector('.mensagem-erro')).toBeNull();

      digitar('nova-senha-4567');
      await fixture.whenStable();
      expect(elemento().textContent).not.toContain('entre 8 e 72');
    });

    it('muitas tentativas mostra só a mensagem, sem o link', async () => {
      digitar('nova-senha-456');
      await enviar();

      http
        .expectOne('/api/auth/redefinir-senha')
        .flush(
          { status: 429, message: 'Muitas tentativas seguidas. Tente de novo em 15 minutos.' },
          { status: 429, statusText: 'Too Many Requests' },
        );
      await fixture.whenStable();

      expect(alerta()).toContain('Tente de novo em 15 minutos.');
      expect(elemento().querySelector('p-message[role="alert"] a')).toBeNull();
    });
  });

  describe('sem o código', () => {
    beforeEach(() => abrir(null));

    it('explica que o link está incompleto e não mostra o formulário', () => {
      expect(location.replaceState).not.toHaveBeenCalled();
      expect(elemento().querySelector('h1')?.textContent).toContain('Link incompleto');
      expect(elemento().querySelector('form')).toBeNull();
      expect(elemento().querySelector('.trocar a')?.getAttribute('href')).toBe('/esqueci-senha');
    });
  });
});
