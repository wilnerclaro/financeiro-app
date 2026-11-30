import { Injectable, inject } from '@angular/core';
import { MessageService } from 'primeng/api';
import { NivelDoAlerta } from '../api/api.models';
import { mensagemDoErro } from '../../core/error-handling/erro-api';

@Injectable({ providedIn: 'root' })
export class Avisos {
  private readonly mensagens = inject(MessageService);

  sucesso(titulo: string, detalhe: string): void {
    this.mensagens.add({ severity: 'success', summary: titulo, detail: detalhe });
  }

  alerta(titulo: string, detalhe: string, nivel: NivelDoAlerta): void {
    this.mensagens.add({
      severity: nivel === 'ACIMA_DO_PREVISTO' ? 'error' : 'warn',
      summary: titulo,
      detail: detalhe,
      life: 8000,
    });
  }

  erro(titulo: string, erro: unknown): void {
    this.mensagens.add({ severity: 'error', summary: titulo, detail: mensagemDoErro(erro) });
  }
}
