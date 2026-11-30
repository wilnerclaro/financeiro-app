import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MessageService } from 'primeng/api';
import { alerta, alertas, provedoresDeTeste } from '../../../../testing/dados-de-teste';
import { brl } from '../../../shared/util/formatacao';
import { AlertasDoOrcamento, detalheDoAlerta, tituloDoAlerta } from './alertas-do-orcamento';

describe('AlertasDoOrcamento', () => {
  let http: HttpTestingController;
  let estado: AlertasDoOrcamento;
  let avisos: ReturnType<typeof vi.spyOn>;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), ...provedoresDeTeste()],
    });
    http = TestBed.inject(HttpTestingController);
    avisos = vi.spyOn(TestBed.inject(MessageService), 'add');
    estado = TestBed.inject(AlertasDoOrcamento);
    TestBed.tick();
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([alerta()]));
  });

  afterEach(() => http.verify());

  it('carrega os avisos do mês atual e recarrega quando pedem', () => {
    expect(estado.mes()).toBe('novembro');
    expect(estado.alertas()).toHaveLength(1);
    expect(estado.acimaDoPrevisto()).toBe(1);
    expect(estado.percentualDeAlerta()).toBe(0.9);

    estado.recarregar();
    TestBed.tick();
    http
      .expectOne('/api/orcamentos/2026/11/alertas')
      .flush(alertas([alerta({ nivel: 'NO_LIMITE' })]));
    expect(estado.acimaDoPrevisto()).toBe(0);
  });

  it('avisa em vermelho quando a categoria lançada passou do previsto', () => {
    estado.avisarDoLancamento('cat-mercado', '2026-10-20');
    http.expectOne('/api/orcamentos/2026/10/alertas').flush(alertas([alerta()], 10));

    expect(avisos).toHaveBeenCalledWith(
      expect.objectContaining({
        severity: 'error',
        summary: 'Supermercado passou do previsto',
        detail: `${brl(1045)} de ${brl(1000)} em outubro, ${brl(45)} acima.`,
      }),
    );
    TestBed.tick();
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([]));
  });

  it('avisa em amarelo quando a categoria chegou ao limite', () => {
    const padaria = alerta({
      categoriaId: 'cat-padaria',
      nome: 'Padaria',
      nivel: 'NO_LIMITE',
      previsto: 200,
      realizado: 184,
      desvio: -16,
      percentualRealizado: 0.92,
    });
    estado.avisarDoLancamento('cat-padaria', '2026-11-15');
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([alerta(), padaria]));

    expect(avisos).toHaveBeenCalledWith(
      expect.objectContaining({
        severity: 'warn',
        summary: 'Padaria chegou a 92% do previsto',
        detail: `Restam ${brl(16)} dos ${brl(200)} de novembro.`,
      }),
    );
    TestBed.tick();
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([alerta(), padaria]));
  });

  it('não avisa quando a categoria está longe do limite ou a consulta falha', () => {
    estado.avisarDoLancamento('cat-luz', '2026-11-15');
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([alerta()]));
    TestBed.tick();
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([alerta()]));

    estado.avisarDoLancamento('cat-mercado', '2026-11-15');
    http
      .expectOne('/api/orcamentos/2026/11/alertas')
      .flush({}, { status: 503, statusText: 'Unavailable' });
    TestBed.tick();
    http.expectOne('/api/orcamentos/2026/11/alertas').flush(alertas([alerta()]));

    expect(avisos).not.toHaveBeenCalled();
  });

  it('descreve quem usou exatamente todo o previsto', () => {
    const cheio = alerta({
      nivel: 'NO_LIMITE',
      realizado: 1000,
      desvio: 0,
      percentualRealizado: 1,
    });
    expect(tituloDoAlerta(cheio)).toBe('Supermercado chegou a 100% do previsto');
    expect(detalheDoAlerta(cheio, 'novembro')).toBe(
      `Usou todo o previsto de ${brl(1000)} em novembro.`,
    );
  });
});
