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
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Button } from 'primeng/button';
import { DatePicker } from 'primeng/datepicker';
import { Dialog } from 'primeng/dialog';
import { InputNumber } from 'primeng/inputnumber';
import { Select } from 'primeng/select';
import { map, of } from 'rxjs';
import { Conta } from '../../../../shared/api/api.models';
import { CategoriasApi } from '../../../../shared/api/categorias-api';
import { LancamentosApi } from '../../../../shared/api/lancamentos-api';
import { AGORA } from '../../../../shared/util/agora';
import { Avisos } from '../../../../shared/util/avisos';
import { deDate, hojeIso, paraDate } from '../../../../shared/util/datas';
import { brl } from '../../../../shared/util/formatacao';
import { valorDe } from '../../../../shared/util/recurso';

const CATEGORIA_SUGERIDA = 'rendimento caixinha';

@Component({
  selector: 'app-rendimento-dialogo',
  imports: [FormsModule, Button, DatePicker, Dialog, InputNumber, Select],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './rendimento-dialogo.html',
  styleUrl: './rendimento-dialogo.scss',
})
export class RendimentoDialogo {
  private readonly lancamentosApi = inject(LancamentosApi);
  private readonly categoriasApi = inject(CategoriasApi);
  private readonly avisos = inject(Avisos);
  private readonly agora = inject(AGORA);

  readonly conta = input<Conta | null>(null);
  readonly fechar = output();
  readonly lancado = output();

  protected readonly brl = brl;
  protected readonly hoje = paraDate(hojeIso(this.agora()));

  protected readonly saldoInformado = signal<number | null>(null);
  protected readonly categoriaId = signal<string | null>(null);
  protected readonly data = signal<Date>(this.hoje);
  protected readonly salvando = signal(false);

  protected readonly categorias = rxResource({
    params: () => this.conta(),
    stream: ({ params }) =>
      params
        ? this.categoriasApi
            .listar(true)
            .pipe(
              map((todas) =>
                todas.filter((c) => c.tipo === 'RECEITA' && c.fonteReceita === 'PASSIVA'),
              ),
            )
        : of([]),
  });

  protected readonly opcoesDeCategoria = computed(() =>
    (valorDe(this.categorias) ?? []).map((c) => ({ label: c.nome, value: c.id })),
  );

  protected readonly rendimento = computed(() => {
    const conta = this.conta();
    const saldo = this.saldoInformado();
    return conta && saldo !== null ? Math.round((saldo - conta.saldoAtual) * 100) / 100 : null;
  });

  protected readonly podeLancar = computed(
    () => (this.rendimento() ?? 0) > 0 && !!this.categoriaId(),
  );

  constructor() {
    effect(() => {
      if (this.conta()) {
        untracked(() => this.limpar());
      }
    });
    effect(() => {
      const opcoes = this.opcoesDeCategoria();
      untracked(() => {
        if (!this.categoriaId() && opcoes.length) {
          const sugerida = opcoes.find((o) => o.label.toLowerCase() === CATEGORIA_SUGERIDA);
          this.categoriaId.set((sugerida ?? opcoes[0]).value);
        }
      });
    });
  }

  protected lancar(): void {
    const conta = this.conta();
    const categoriaId = this.categoriaId();
    const saldoInformado = this.saldoInformado();
    if (
      !conta ||
      !categoriaId ||
      saldoInformado === null ||
      !this.podeLancar() ||
      this.salvando()
    ) {
      return;
    }
    this.salvando.set(true);
    this.lancamentosApi
      .lancarRendimento({
        contaId: conta.id,
        categoriaId,
        saldoInformado,
        data: deDate(this.data()),
      })
      .subscribe({
        next: (lancamento) => {
          this.salvando.set(false);
          this.avisos.sucesso('Rendimento lançado', `${conta.nome} · + ${brl(lancamento.valor)}`);
          this.lancado.emit();
        },
        error: (erro: unknown) => {
          this.salvando.set(false);
          this.avisos.erro('Não foi possível lançar o rendimento', erro);
        },
      });
  }

  protected selecionar(evento: Event): void {
    if (evento.target instanceof HTMLInputElement) {
      evento.target.select();
    }
  }

  private limpar(): void {
    this.saldoInformado.set(null);
    this.categoriaId.set(null);
    this.data.set(this.hoje);
  }
}
