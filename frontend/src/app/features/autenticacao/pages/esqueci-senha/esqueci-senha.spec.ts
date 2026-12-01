import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { EsqueciSenha } from './esqueci-senha';

describe('EsqueciSenha', () => {
  let fixture: ComponentFixture<EsqueciSenha>;
  let http: HttpTestingController;

  function elemento(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function digitar(valor: string): void {
    const campo = elemento().querySelector<HTMLInputElement>('#email')!;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
  }

  async function enviar(): Promise<void> {
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
    await fixture.whenStable();
  }

  function botaoPrincipal(): HTMLButtonElement {
    return elemento().querySelector<HTMLButtonElement>('button[type="submit"]')!;
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(EsqueciSenha);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('pede o e-mail e tem o caminho de volta para entrar', () => {
    expect(elemento().querySelector('h1')?.textContent).toContain('Esqueceu a senha?');
    expect(elemento().querySelector('label[for="email"]')?.textContent).toContain('E-mail');
    expect(elemento().querySelector('.trocar a')?.getAttribute('href')).toBe('/login');
  });

  it('valida o e-mail antes de chamar a API', async () => {
    await enviar();
    expect(elemento().textContent).toContain('Informe seu e-mail.');

    digitar('ana@');
    await enviar();
    expect(elemento().textContent).toContain('Informe um e-mail válido.');

    http.expectNone('/api/auth/esqueci-senha');
  });

  it('envia o pedido uma vez e mostra o aviso sem dizer se a conta existe', async () => {
    digitar(' ana@exemplo.com ');
    await enviar();
    await enviar();

    const requisicao = http.expectOne('/api/auth/esqueci-senha');
    expect(requisicao.request.body).toEqual({ email: 'ana@exemplo.com' });
    expect(botaoPrincipal().textContent).toContain('Enviando…');

    requisicao.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(elemento().querySelector('h1')?.textContent).toContain('Confira seu e-mail');
    expect(elemento().textContent).toContain('Se existir uma conta com ana@exemplo.com');
    expect(elemento().querySelector('form')).toBeNull();
  });

  it('permite pedir de novo', async () => {
    digitar('ana@exemplo.com');
    await enviar();
    http
      .expectOne('/api/auth/esqueci-senha')
      .flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    elemento().querySelector<HTMLButtonElement>('button.link')!.click();
    await fixture.whenStable();

    expect(elemento().querySelector('h1')?.textContent).toContain('Esqueceu a senha?');
    expect(elemento().querySelector<HTMLInputElement>('#email')!.value).toBe('ana@exemplo.com');
  });

  it('mostra a mensagem da API quando há muitos pedidos', async () => {
    digitar('ana@exemplo.com');
    await enviar();

    http
      .expectOne('/api/auth/esqueci-senha')
      .flush(
        { status: 429, message: 'Muitas tentativas seguidas. Tente de novo em 40 minutos.' },
        { status: 429, statusText: 'Too Many Requests' },
      );
    await fixture.whenStable();

    expect(elemento().querySelector('[role="alert"]')?.textContent).toContain(
      'Tente de novo em 40 minutos.',
    );
    expect(botaoPrincipal().disabled).toBe(false);
  });
});
