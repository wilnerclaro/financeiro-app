import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { MessageService } from 'primeng/api';
import { UsuarioResponse } from '../../../../core/auth/autenticacao.models';
import { Sessao } from '../../../../core/auth/sessao';
import { MinhaConta } from './minha-conta';

describe('MinhaConta', () => {
  let fixture: ComponentFixture<MinhaConta>;
  let http: HttpTestingController;
  let mensagens: MessageService;
  const encerrarContaExcluida = vi.fn();
  const usuario = signal<UsuarioResponse | null>({
    id: '1',
    nome: 'Ana Souza',
    email: 'ana@exemplo.com',
    emailConfirmado: true,
  });

  function elemento(): HTMLElement {
    return fixture.nativeElement as HTMLElement;
  }

  function botao(texto: string): HTMLButtonElement {
    return [...document.querySelectorAll<HTMLButtonElement>('button')].find((b) =>
      b.textContent?.includes(texto),
    )!;
  }

  async function digitarEmail(valor: string): Promise<void> {
    const campo = document.querySelector<HTMLInputElement>('#confirmar-email')!;
    campo.value = valor;
    campo.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function abrirExclusao(): Promise<void> {
    botao('Excluir minha conta').click();
    await fixture.whenStable();
  }

  async function confirmar(): Promise<void> {
    fixture.debugElement.query(By.css('form')).triggerEventHandler('ngSubmit');
    await fixture.whenStable();
  }

  beforeEach(async () => {
    encerrarContaExcluida.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        MessageService,
        { provide: Sessao, useValue: { usuario, encerrarContaExcluida } },
      ],
    });
    http = TestBed.inject(HttpTestingController);
    mensagens = TestBed.inject(MessageService);
    fixture = TestBed.createComponent(MinhaConta);
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  it('mostra nome, e-mail e os links da privacidade', () => {
    expect(elemento().textContent).toContain('Ana Souza');
    expect(elemento().textContent).toContain('ana@exemplo.com');
    expect(elemento().textContent).toContain('· confirmado');
    const links = [...elemento().querySelectorAll('a')].map((link) => link.getAttribute('href'));
    expect(links).toEqual(expect.arrayContaining(['/privacidade', '/termos']));
  });

  it('baixa os dados num arquivo JSON', async () => {
    const criarUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:dados');
    const revogar = vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => undefined);
    const clique = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);
    const avisos = vi.spyOn(mensagens, 'add');

    botao('Baixar meus dados').click();
    await fixture.whenStable();
    expect(elemento().textContent).toContain('Preparando o arquivo…');
    http.expectOne('/api/minha-conta/dados').flush(new Blob(['{}']));
    await fixture.whenStable();

    expect(criarUrl).toHaveBeenCalled();
    expect(clique).toHaveBeenCalledTimes(1);
    expect(revogar).toHaveBeenCalledWith('blob:dados');
    expect(avisos).toHaveBeenCalledWith(expect.objectContaining({ severity: 'success' }));
    expect(elemento().textContent).toContain('Baixar meus dados');
  });

  it('avisa quando não consegue baixar os dados', async () => {
    const avisos = vi.spyOn(mensagens, 'add');

    botao('Baixar meus dados').click();
    http.expectOne('/api/minha-conta/dados').flush(new Blob(), { status: 500, statusText: 'Erro' });
    await fixture.whenStable();

    expect(avisos).toHaveBeenCalledWith(expect.objectContaining({ severity: 'error' }));
  });

  it('só libera a exclusão com o e-mail da conta e encerra a sessão depois', async () => {
    await abrirExclusao();
    expect(botao('Excluir para sempre').disabled).toBe(true);

    await digitarEmail('outra@exemplo.com');
    expect(botao('Excluir para sempre').disabled).toBe(true);
    await confirmar();
    http.expectNone('/api/minha-conta');

    await digitarEmail(' ANA@exemplo.com ');
    expect(botao('Excluir para sempre').disabled).toBe(false);
    await confirmar();

    const pedido = http.expectOne('/api/minha-conta');
    expect(pedido.request.method).toBe('DELETE');
    expect(pedido.request.body).toEqual({ email: 'ANA@exemplo.com' });
    pedido.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(encerrarContaExcluida).toHaveBeenCalledTimes(1);
  });

  it('mostra o erro da API dentro do diálogo e deixa tentar de novo', async () => {
    await abrirExclusao();
    await digitarEmail('ana@exemplo.com');
    await confirmar();

    http
      .expectOne('/api/minha-conta')
      .flush(
        { message: 'O e-mail digitado não é o desta conta.' },
        { status: 400, statusText: 'Bad Request' },
      );
    await fixture.whenStable();

    expect(document.querySelector('[role="alert"]')?.textContent).toContain(
      'O e-mail digitado não é o desta conta.',
    );
    expect(encerrarContaExcluida).not.toHaveBeenCalled();

    botao('Cancelar').click();
    await fixture.whenStable();
    expect(document.querySelector('#confirmar-email')).toBeNull();
  });
});
