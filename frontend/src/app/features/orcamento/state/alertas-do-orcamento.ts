import { Injectable, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { catchError, of } from 'rxjs';
import { AlertaDoOrcamento } from '../../../shared/api/api.models';
import { OrcamentoApi } from '../../../shared/api/orcamento-api';
import { AGORA } from '../../../shared/util/agora';
import { Avisos } from '../../../shared/util/avisos';
import { mesAtual } from '../../../shared/util/datas';
import { MESES_LONGOS, brl, percentual } from '../../../shared/util/formatacao';
import { valorDe } from '../../../shared/util/recurso';

@Injectable({ providedIn: 'root' })
export class AlertasDoOrcamento {
  private readonly api = inject(OrcamentoApi);
  private readonly avisos = inject(Avisos);
  private readonly agora = inject(AGORA);
  private readonly versao = signal(0);

  private readonly recurso = rxResource({
    params: () => ({ versao: this.versao(), ...mesAtual(this.agora()) }),
    stream: ({ params }) => this.api.alertas(params.ano, params.mes),
  });

  readonly mes = computed(() => MESES_LONGOS[mesAtual(this.agora()).mes - 1]);
  readonly alertas = computed(() => valorDe(this.recurso)?.alertas ?? []);
  readonly percentualDeAlerta = computed(() => valorDe(this.recurso)?.percentualDeAlerta ?? null);
  readonly acimaDoPrevisto = computed(
    () => this.alertas().filter((a) => a.nivel === 'ACIMA_DO_PREVISTO').length,
  );

  recarregar(): void {
    this.versao.update((v) => v + 1);
  }

  avisarDoLancamento(categoriaId: string, dataCompetencia: string): void {
    const [ano, mes] = dataCompetencia.split('-').map(Number);
    this.api
      .alertas(ano, mes)
      .pipe(catchError(() => of(null)))
      .subscribe((resposta) => {
        const alerta = resposta?.alertas.find((a) => a.categoriaId === categoriaId);
        if (alerta) {
          this.avisos.alerta(
            tituloDoAlerta(alerta),
            detalheDoAlerta(alerta, MESES_LONGOS[mes - 1]),
            alerta.nivel,
          );
        }
        this.recarregar();
      });
  }
}

export function tituloDoAlerta(alerta: AlertaDoOrcamento): string {
  return alerta.nivel === 'ACIMA_DO_PREVISTO'
    ? `${alerta.nome} passou do previsto`
    : `${alerta.nome} chegou a ${percentual(alerta.percentualRealizado)} do previsto`;
}

export function detalheDoAlerta(alerta: AlertaDoOrcamento, mes: string): string {
  return alerta.nivel === 'ACIMA_DO_PREVISTO'
    ? `${brl(alerta.realizado)} de ${brl(alerta.previsto)} em ${mes}, ${brl(alerta.desvio)} acima.`
    : alerta.desvio === 0
      ? `Usou todo o previsto de ${brl(alerta.previsto)} em ${mes}.`
      : `Restam ${brl(-alerta.desvio)} dos ${brl(alerta.previsto)} de ${mes}.`;
}
