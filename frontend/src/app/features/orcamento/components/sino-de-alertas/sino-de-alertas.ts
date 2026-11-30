import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Bell, CircleAlert, TriangleAlert } from 'lucide';
import { Button } from 'primeng/button';
import { Popover } from 'primeng/popover';
import { Tooltip } from 'primeng/tooltip';
import { AlertaDoOrcamento } from '../../../../shared/api/api.models';
import { Icone } from '../../../../shared/components/icone/icone';
import { brl, percentual } from '../../../../shared/util/formatacao';
import { AlertasDoOrcamento, tituloDoAlerta } from '../../state/alertas-do-orcamento';

@Component({
  selector: 'app-sino-de-alertas',
  imports: [RouterLink, Button, Popover, Tooltip, Icone],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './sino-de-alertas.html',
  styleUrl: './sino-de-alertas.scss',
})
export class SinoDeAlertas {
  protected readonly estado = inject(AlertasDoOrcamento);
  protected readonly icones = { Bell, CircleAlert, TriangleAlert };
  protected readonly titulo = tituloDoAlerta;

  protected readonly quantidade = computed(() => this.estado.alertas().length);

  protected readonly rotulo = computed(() => {
    const quantidade = this.quantidade();
    if (!quantidade) {
      return 'Avisos do orçamento, nenhum agora';
    }
    return `Avisos do orçamento, ${quantidade} ${quantidade === 1 ? 'categoria' : 'categorias'} perto ou acima do previsto`;
  });

  protected readonly limiar = computed(() => {
    const fracao = this.estado.percentualDeAlerta();
    return fracao === null ? '' : percentual(fracao);
  });

  protected detalhe(alerta: AlertaDoOrcamento): string {
    const grupo = alerta.grupo ? `${alerta.grupo} · ` : '';
    return `${grupo}${brl(alerta.realizado)} de ${brl(alerta.previsto)}`;
  }

  protected uso(alerta: AlertaDoOrcamento): string {
    return percentual(alerta.percentualRealizado);
  }

  protected largura(alerta: AlertaDoOrcamento): number {
    return Math.min(100, Math.max(0, alerta.percentualRealizado * 100));
  }
}
