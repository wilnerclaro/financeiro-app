import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Termos } from './termos';

describe('Termos', () => {
  it('mostra os termos, avisa que não é consultoria e liga para a privacidade', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Termos);
    await fixture.whenStable();
    const pagina = fixture.nativeElement as HTMLElement;

    expect(pagina.querySelector('h1')?.textContent).toContain('Termos de uso');
    expect(pagina.textContent).toContain('Não é consultoria');
    const links = [...pagina.querySelectorAll('a')].map((link) => link.getAttribute('href'));
    expect(links).toContain('/privacidade');
  });

  it('troca o tema pelo botão do topo', async () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const fixture = TestBed.createComponent(Termos);
    await fixture.whenStable();
    const pagina = fixture.nativeElement as HTMLElement;
    const botao = pagina.querySelector<HTMLButtonElement>('button')!;
    const rotuloAntes = botao.getAttribute('aria-label');

    botao.click();
    await fixture.whenStable();

    expect(pagina.querySelector('button')!.getAttribute('aria-label')).not.toBe(rotuloAntes);
  });
});
