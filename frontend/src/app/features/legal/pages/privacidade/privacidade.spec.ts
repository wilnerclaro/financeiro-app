import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Privacidade } from './privacidade';

describe('Privacidade', () => {
  async function abrir(): Promise<HTMLElement> {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Privacidade);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('mostra o título, a data da versão e o contato do responsável', async () => {
    const pagina = await abrir();

    expect(pagina.querySelector('h1')?.textContent).toContain('Política de privacidade');
    expect(pagina.textContent).toContain('Última atualização: 7 de dezembro de 2026');
    const contato = pagina.querySelector<HTMLAnchorElement>('a[href^="mailto:"]');
    expect(contato?.getAttribute('href')).toBe('mailto:privacidade@jirehfinancas.tech');
  });

  it('explica os fornecedores e leva para baixar ou excluir os dados', async () => {
    const pagina = await abrir();

    expect(pagina.textContent).toContain('Hostinger');
    expect(pagina.textContent).toContain('Brevo');
    const links = [...pagina.querySelectorAll('a')].map((link) => link.getAttribute('href'));
    expect(links).toContain('/minha-conta');
    expect(links).toContain('/termos');
  });
});
