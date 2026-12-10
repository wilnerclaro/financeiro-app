import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ChevronRight, EllipsisVertical, Plus, Target } from 'lucide';
import { MenuItem } from 'primeng/api';
import { Button } from 'primeng/button';
import { Menu } from 'primeng/menu';
import { ProgressBar } from 'primeng/progressbar';
import { Skeleton } from 'primeng/skeleton';
import { ToggleSwitch } from 'primeng/toggleswitch';
import { Meta } from '../../../../shared/api/api.models';
import { MetasApi } from '../../../../shared/api/metas-api';
import { EstadoErro } from '../../../../shared/components/estado-erro/estado-erro';
import { EstadoVazio } from '../../../../shared/components/estado-vazio/estado-vazio';
import { Icone } from '../../../../shared/components/icone/icone';
import { AGORA } from '../../../../shared/util/agora';
import { Avisos } from '../../../../shared/util/avisos';
import { brl, percentual } from '../../../../shared/util/formatacao';
import { valorDe } from '../../../../shared/util/recurso';
import { MetaDialogo, PedidoDeMeta } from '../../components/meta-dialogo/meta-dialogo';

@Component({
  selector: 'app-metas',
  imports: [
    FormsModule,
    RouterLink,
    Button,
    Menu,
    ProgressBar,
    Skeleton,
    ToggleSwitch,
    EstadoErro,
    EstadoVazio,
    Icone,
    MetaDialogo,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './metas.html',
  styleUrl: './metas.scss',
})
export class Metas {
  private readonly metasApi = inject(MetasApi);
  private readonly avisos = inject(Avisos);
  private readonly ano = inject(AGORA)().getFullYear();

  protected readonly icones = { ChevronRight, EllipsisVertical, Plus, Target };
  protected readonly brl = brl;
  protected readonly percentual = percentual;

  protected readonly mostrarPausadas = signal(false);
  protected readonly acoes = signal<MenuItem[]>([]);
  protected readonly pedido = signal<PedidoDeMeta | null>(null);

  protected readonly painel = rxResource({
    params: () => this.mostrarPausadas(),
    stream: ({ params }) => this.metasApi.painel(this.ano, params),
  });

  protected readonly dados = computed(() => valorDe(this.painel));
  protected readonly metas = computed(() => this.dados()?.metas ?? []);
  protected readonly vazio = computed(() => !this.metas().length && !this.mostrarPausadas());

  protected progresso(meta: Pick<Meta, 'percentualAtingido'>): number {
    return Math.min(meta.percentualAtingido, 1) * 100;
  }

  protected novaMeta(): void {
    this.pedido.set('nova');
  }

  protected metaSalva(): void {
    this.pedido.set(null);
    this.painel.reload();
  }

  protected abrirAcoes(menu: Menu, evento: Event, meta: Meta): void {
    this.acoes.set([
      { label: 'Editar', command: () => this.pedido.set(meta) },
      meta.ativa
        ? { label: 'Pausar', command: () => this.pausar(meta) }
        : { label: 'Retomar', command: () => this.retomar(meta) },
    ]);
    menu.toggle(evento);
  }

  private pausar(meta: Meta): void {
    this.metasApi.pausar(meta.id).subscribe({
      next: () => {
        this.avisos.sucesso('Meta pausada', `${meta.nome} sai da lista; o histórico fica.`);
        this.painel.reload();
      },
      error: (erro: unknown) => this.avisos.erro('Não foi possível pausar', erro),
    });
  }

  private retomar(meta: Meta): void {
    this.metasApi.retomar(meta.id).subscribe({
      next: () => {
        this.avisos.sucesso('Meta retomada', meta.nome);
        this.painel.reload();
      },
      error: (erro: unknown) => this.avisos.erro('Não foi possível retomar', erro),
    });
  }
}
