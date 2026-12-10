import {
  ChangeDetectionStrategy,
  Component,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { InputNumber } from 'primeng/inputnumber';
import { InputText } from 'primeng/inputtext';
import { Meta } from '../../../../shared/api/api.models';
import { MetasApi } from '../../../../shared/api/metas-api';
import { Avisos } from '../../../../shared/util/avisos';

export type PedidoDeMeta = Meta | 'nova';

@Component({
  selector: 'app-meta-dialogo',
  imports: [FormsModule, Button, Dialog, InputNumber, InputText],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './meta-dialogo.html',
  styles: `
    .corpo {
      display: flex;
      flex-direction: column;
      gap: var(--e4);
    }

    .erro {
      color: var(--des);
    }
  `,
})
export class MetaDialogo {
  private readonly metasApi = inject(MetasApi);
  private readonly avisos = inject(Avisos);

  readonly pedido = input<PedidoDeMeta | null>(null);
  readonly fechar = output();
  readonly salva = output<Meta>();

  protected readonly nome = signal('');
  protected readonly valorNecessario = signal<number | null>(null);
  protected readonly investimentoInicial = signal<number | null>(null);
  protected readonly salvando = signal(false);
  protected readonly tentouSalvar = signal(false);

  private readonly emEdicao = computed(() => {
    const pedido = this.pedido();
    return pedido && pedido !== 'nova' ? pedido : null;
  });
  protected readonly titulo = computed(() => (this.emEdicao() ? 'Editar meta' : 'Nova meta'));
  protected readonly erros = computed(() => ({
    nome: this.nome().trim() ? '' : 'Dê um nome para a meta.',
    valorNecessario: (this.valorNecessario() ?? 0) > 0 ? '' : 'Informe quanto você quer juntar.',
  }));

  constructor() {
    effect(() => {
      const meta = this.emEdicao();
      this.pedido();
      untracked(() => {
        this.nome.set(meta?.nome ?? '');
        this.valorNecessario.set(meta?.valorNecessario ?? null);
        this.investimentoInicial.set(meta?.investimentoInicial ?? null);
        this.tentouSalvar.set(false);
      });
    });
  }

  protected salvar(): void {
    this.tentouSalvar.set(true);
    if (this.erros().nome || this.erros().valorNecessario || this.salvando()) {
      return;
    }
    this.salvando.set(true);
    const pedido = {
      nome: this.nome().trim(),
      valorNecessario: this.valorNecessario()!,
      investimentoInicial: this.investimentoInicial() ?? 0,
    };
    const meta = this.emEdicao();
    const chamada = meta ? this.metasApi.atualizar(meta.id, pedido) : this.metasApi.criar(pedido);
    chamada.subscribe({
      next: (salva) => {
        this.salvando.set(false);
        this.avisos.sucesso(meta ? 'Meta atualizada' : 'Meta criada', salva.nome);
        this.salva.emit(salva);
      },
      error: (erro: unknown) => {
        this.salvando.set(false);
        this.avisos.erro('Não foi possível salvar a meta', erro);
      },
    });
  }
}
