import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { MenuItem, MessageService } from 'primeng/api';
import { UIChart } from 'primeng/chart';
import { Menu } from 'primeng/menu';
import { meta, painelDeMetas, provedoresDeTeste } from '../../../testing/dados-de-teste';
import { Meta } from '../../shared/api/api.models';
import { MetaDialogo } from './components/meta-dialogo/meta-dialogo';
import { MetaDetalhe } from './pages/meta-detalhe/meta-detalhe';
import { Metas } from './pages/metas/metas';

const VIAGEM = meta({
  id: 'm2',
  nome: 'Viagem',
  valorNecessario: 5000,
  investimentoInicial: 0,
  acumulado: 5200,
  acumuladoNoInicioDoAno: 0,
  percentualAtingido: 1.04,
  falta: 0,
  atingida: true,
});

describe('Metas e sonhos', () => {
  let http: HttpTestingController;
  let avisos: ReturnType<typeof vi.spyOn>;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        ...provedoresDeTeste(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    avisos = vi.spyOn(TestBed.inject(MessageService), 'add');
  });

  afterEach(() => http.verify());

  const texto = (fixture: ComponentFixture<unknown>) =>
    (fixture.nativeElement as HTMLElement).textContent!.replace(/\s+/g, ' ');

  describe('lista', () => {
    let fixture: ComponentFixture<Metas>;
    const tela = () => fixture.componentInstance;

    async function abrir(painel = painelDeMetas([meta(), VIAGEM]), pausadas = false) {
      fixture = TestBed.createComponent(Metas);
      TestBed.tick();
      http.expectOne(`/api/metas?ano=2026&incluirInativas=${pausadas}`).flush(painel);
      await fixture.whenStable();
    }

    function acoesDe(m: Meta): MenuItem[] {
      tela()['abrirAcoes']({ toggle: vi.fn() } as unknown as Menu, new Event('click'), m);
      return tela()['acoes']();
    }

    it('mostra os totais e um cartão por meta, com o que falta e a atingida', async () => {
      await abrir();

      expect(texto(fixture)).toContain('GuardadoR$ 9.730,00');
      expect(texto(fixture)).toContain('NecessárioR$ 15.000,00');
      expect(texto(fixture)).toContain('Atingido no geral64,9%');
      expect(texto(fixture)).toContain('Faltam R$ 5.470,00');
      expect(texto(fixture)).toContain('Meta atingida');
      expect(texto(fixture)).toContain('Atingida');
      const barras = fixture.nativeElement.querySelectorAll('.cartao p-progressbar');
      expect(barras[1].className).toContain('ok');
      expect(tela()['progresso'](VIAGEM)).toBe(100);
      const link = fixture.nativeElement.querySelector('a.nome') as HTMLAnchorElement;
      expect(link.getAttribute('href')).toBe('/metas/m1');
      const registrar = fixture.nativeElement.querySelector(
        '[aria-label="Registrar aporte em Reserva de emergência"]',
      ) as HTMLElement;
      expect(registrar).not.toBeNull();
    });

    it('mostra o vazio com o convite para a primeira meta', async () => {
      await abrir(painelDeMetas([]));
      expect(texto(fixture)).toContain('Nenhuma meta ainda');
      expect(fixture.nativeElement.querySelector('#mostrar-pausadas')).toBeNull();

      tela()['novaMeta']();
      expect(tela()['pedido']()).toBe('nova');
    });

    it('mostra as pausadas quando pedido e as retoma', async () => {
      await abrir();
      tela()['mostrarPausadas'].set(true);
      TestBed.tick();
      const pausada = meta({ id: 'm3', nome: 'Carro', ativa: false });
      http.expectOne('/api/metas?ano=2026&incluirInativas=true').flush(painelDeMetas([pausada]));
      await fixture.whenStable();
      expect(texto(fixture)).toContain('Pausada');
      expect(texto(fixture)).toContain('Ver detalhes');
      expect(texto(fixture)).not.toContain('Registrar aporte');

      expect(acoesDe(pausada).map((a) => a.label)).toEqual(['Editar', 'Retomar']);
      acoesDe(pausada)[1].command!({});
      http.expectOne('/api/metas/m3/ativar').flush(pausada);
      expect(avisos).toHaveBeenCalledWith(expect.objectContaining({ summary: 'Meta retomada' }));
      TestBed.tick();
      http.expectOne('/api/metas?ano=2026&incluirInativas=true').flush(painelDeMetas([]));
      await fixture.whenStable();
      expect(texto(fixture)).toContain('Nenhuma meta, nem pausada.');

      tela()['retomar'](pausada);
      http.expectOne('/api/metas/m3/ativar').flush(null, { status: 500, statusText: 'x' });
      expect(avisos).toHaveBeenLastCalledWith(expect.objectContaining({ severity: 'error' }));
    });

    it('pausa e edita pelo menu e recarrega depois de salvar', async () => {
      await abrir();
      expect(acoesDe(meta()).map((a) => a.label)).toEqual(['Editar', 'Pausar']);
      acoesDe(meta())[1].command!({});
      http.expectOne('/api/metas/m1').flush(null);
      TestBed.tick();
      http.expectOne('/api/metas?ano=2026&incluirInativas=false').flush(painelDeMetas([VIAGEM]));
      await fixture.whenStable();

      tela()['pausar'](VIAGEM);
      http.expectOne('/api/metas/m2').flush(null, { status: 500, statusText: 'x' });
      expect(avisos).toHaveBeenLastCalledWith(expect.objectContaining({ severity: 'error' }));

      acoesDe(VIAGEM)[0].command!({});
      expect(tela()['pedido']()).toBe(VIAGEM);
      tela()['metaSalva']();
      expect(tela()['pedido']()).toBeNull();
      TestBed.tick();
      http.expectOne('/api/metas?ano=2026&incluirInativas=false').flush(painelDeMetas([VIAGEM]));
    });

    it('mostra o erro e tenta de novo', async () => {
      fixture = TestBed.createComponent(Metas);
      TestBed.tick();
      http
        .expectOne('/api/metas?ano=2026&incluirInativas=false')
        .flush(null, { status: 500, statusText: 'x' });
      await fixture.whenStable();
      expect(texto(fixture)).toContain('Não foi possível carregar as metas.');
    });
  });

  describe('diálogo da meta', () => {
    let fixture: ComponentFixture<MetaDialogo>;
    const tela = () => fixture.componentInstance;

    function abrir(pedido: Meta | 'nova') {
      fixture = TestBed.createComponent(MetaDialogo);
      fixture.componentRef.setInput('pedido', pedido);
      TestBed.tick();
    }

    it('cria a meta com nome e valor, e o guardado é opcional', () => {
      abrir('nova');
      const salva = vi.fn();
      tela().salva.subscribe(salva);
      expect(tela()['titulo']()).toBe('Nova meta');

      tela()['salvar']();
      expect(tela()['erros']()).toEqual({
        nome: 'Dê um nome para a meta.',
        valorNecessario: 'Informe quanto você quer juntar.',
      });
      http.expectNone('/api/metas');

      tela()['nome'].set('  Viagem  ');
      tela()['valorNecessario'].set(5000);
      tela()['salvar']();
      const pedido = http.expectOne('/api/metas');
      expect(pedido.request.body).toEqual({
        nome: 'Viagem',
        valorNecessario: 5000,
        investimentoInicial: 0,
      });
      pedido.flush(VIAGEM);
      expect(salva).toHaveBeenCalledWith(VIAGEM);
      expect(avisos).toHaveBeenCalledWith(expect.objectContaining({ summary: 'Meta criada' }));
    });

    it('edita a meta existente e mostra o erro da API', () => {
      abrir(meta());
      expect(tela()['titulo']()).toBe('Editar meta');
      expect(tela()['nome']()).toBe('Reserva de emergência');
      expect(tela()['investimentoInicial']()).toBe(2000);

      tela()['valorNecessario'].set(12000);
      tela()['salvar']();
      const pedido = http.expectOne((r) => r.method === 'PUT' && r.url === '/api/metas/m1');
      expect(pedido.request.body.valorNecessario).toBe(12000);
      pedido.flush({ message: 'Já existe.' }, { status: 400, statusText: 'x' });
      expect(avisos).toHaveBeenCalledWith(expect.objectContaining({ detail: 'Já existe.' }));
    });
  });

  describe('detalhe', () => {
    let fixture: ComponentFixture<MetaDetalhe>;
    const tela = () => fixture.componentInstance;

    async function abrir(m = meta(), ano = 2026) {
      fixture = TestBed.createComponent(MetaDetalhe);
      fixture.componentRef.setInput('id', m.id);
      TestBed.tick();
      http.expectOne(`/api/metas/${m.id}?ano=${ano}`).flush(m);
      await fixture.whenStable();
    }

    function grafico(): UIChart {
      return fixture.debugElement.query(By.directive(UIChart)).componentInstance as UIChart;
    }

    it('mostra a situação, o acumulado mês a mês e os totais do ano', async () => {
      await abrir();

      expect(texto(fixture)).toContain('Juntar R$ 10.000,00 · começou com R$ 2.000,00');
      expect(texto(fixture)).toContain('Falta R$ 5.470,00');
      const linhas = tela()['linhas']();
      expect(linhas.map((l) => l.acumulado).slice(0, 3)).toEqual([3550, 4530, 4530]);
      expect(linhas[10].acumulado).toBe(4530);
      expect(linhas[11].acumulado).toBeNull();
      expect(tela()['totaisDoAno']()).toEqual({ aporte: 2000, juros: 30 });
      expect(texto(fixture)).toContain('TotalR$ 2.000,00R$ 30,00');

      const [acumulado, necessario] = grafico().data()!.datasets;
      expect(acumulado.data.slice(0, 2)).toEqual([3550, 4530]);
      expect(acumulado.data[11]).toBeNull();
      expect(necessario.data[0]).toBe(10000);
      const resumo = fixture.nativeElement.querySelector('.area').getAttribute('aria-label');
      expect(resumo.replace(/\s/g, ' ')).toContain(
        'Acumulado em novembro de 2026: R$ 4.530,00 de R$ 10.000,00 necessários.',
      );
    });

    it('registra aporte e resgate somando ao que já está no mês', async () => {
      const comNovembro = meta({
        meses: meta().meses.map((m) => (m.mes === 11 ? { ...m, aporte: 300, juros: 12 } : m)),
      });
      await abrir(comNovembro);
      expect(texto(fixture)).toContain('Registrar em novembro');

      tela()['registrarMovimento']();
      http.expectNone('/api/metas/m1/movimentos/2026/11');

      tela()['valorDoMovimento'].set(200);
      tela()['registrarMovimento']();
      const aporte = http.expectOne('/api/metas/m1/movimentos/2026/11');
      expect(aporte.request.body).toEqual({ aporte: 500, juros: 12 });
      aporte.flush(comNovembro);
      expect(tela()['valorDoMovimento']()).toBeNull();
      expect(avisos).toHaveBeenCalledWith(
        expect.objectContaining({ summary: 'Aporte registrado' }),
      );

      tela()['tipoDoMovimento'].set('RESGATE');
      tela()['valorDoMovimento'].set(100.1);
      tela()['registrarMovimento']();
      const resgate = http.expectOne('/api/metas/m1/movimentos/2026/11');
      expect(resgate.request.body).toEqual({ aporte: 199.9, juros: 12 });
      resgate.flush({ message: 'Falhou.' }, { status: 400, statusText: 'x' });
      expect(tela()['registrando']()).toBe(false);
      expect(avisos).toHaveBeenLastCalledWith(expect.objectContaining({ detail: 'Falhou.' }));
    });

    it('edita aporte e juros de um mês pela tabela', async () => {
      await abrir();
      tela()['salvarMesEmEdicao']();
      tela()['editarMes'](tela()['linhas']()[2]);
      expect(tela()['mesEmEdicao']()?.rotulo).toBe('Março de 2026');
      tela()['aporteDoMes'].set(-300);
      tela()['jurosDoMes'].set(null);
      tela()['salvarMesEmEdicao']();

      const pedido = http.expectOne('/api/metas/m1/movimentos/2026/3');
      expect(pedido.request.body).toEqual({ aporte: -300, juros: 0 });
      pedido.flush(meta());
      expect(tela()['mesEmEdicao']()).toBeNull();
      expect(avisos).toHaveBeenCalledWith(expect.objectContaining({ summary: 'Mês salvo' }));
    });

    it('troca de ano: anos passados mostram os 12 meses e não registram aporte', async () => {
      await abrir();
      tela()['mudarAno'](-1);
      TestBed.tick();
      http.expectOne('/api/metas/m1?ano=2025').flush(meta({ acumuladoNoInicioDoAno: 2000 }));
      await fixture.whenStable();
      expect(tela()['linhas']()[11].acumulado).toBe(4030);
      expect(tela()['podeRegistrar']()).toBe(false);
      expect(texto(fixture)).not.toContain('Registrar em');

      tela()['mudarAno'](2);
      TestBed.tick();
      const vazio = meta({ meses: meta().meses.map((m) => ({ ...m, aporte: 0, juros: 0 })) });
      http.expectOne('/api/metas/m1?ano=2027').flush(vazio);
      await fixture.whenStable();
      expect(
        tela()
          ['linhas']()
          .every((l) => l.acumulado === null),
      ).toBe(true);
      expect(tela()['resumoDoGrafico']()).toBe('Nada registrado em 2027.');
    });

    it('meta pausada pede para retomar antes de registrar', async () => {
      await abrir(meta({ ativa: false }));
      expect(texto(fixture)).toContain('Meta pausada. Retome para registrar aportes.');
      expect(fixture.nativeElement.querySelector('[aria-label^="Editar Janeiro"]')).toBeNull();

      tela()['retomar']();
      http.expectOne('/api/metas/m1/ativar').flush(meta());
      TestBed.tick();
      http.expectOne('/api/metas/m1?ano=2026').flush(meta());
      await fixture.whenStable();
      expect(texto(fixture)).toContain('Registrar em novembro');

      tela()['retomar']();
      http.expectOne('/api/metas/m1/ativar').flush(null, { status: 500, statusText: 'x' });
      expect(avisos).toHaveBeenLastCalledWith(expect.objectContaining({ severity: 'error' }));
    });

    it('edita a meta e recarrega; mostra o erro de carga', async () => {
      await abrir();
      tela()['pedido'].set(meta());
      tela()['metaSalva']();
      expect(tela()['pedido']()).toBeNull();
      TestBed.tick();
      http.expectOne('/api/metas/m1?ano=2026').flush(null, { status: 404, statusText: 'x' });
      await fixture.whenStable();
      expect(texto(fixture)).toContain('Não foi possível carregar a meta.');
      tela()['retomar']();
      tela()['registrarMovimento']();
    });

    it('não anima o gráfico quando o sistema pede menos movimento', async () => {
      vi.stubGlobal('matchMedia', (consulta: string) => ({ matches: consulta.includes('reduce') }));
      await abrir();
      expect(grafico().options()!.animation).toBe(false);
      vi.unstubAllGlobals();
    });
  });
});
