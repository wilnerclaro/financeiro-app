import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Button } from 'primeng/button';
import { Checkbox } from 'primeng/checkbox';
import { Copy } from 'lucide';
import { ConfirmationService } from 'primeng/api';
import { ConfirmDialog } from 'primeng/confirmdialog';
import { Skeleton } from 'primeng/skeleton';
import { forkJoin, of, switchMap } from 'rxjs';
import { CategoriasApi } from '../../../../shared/api/categorias-api';
import { OrcamentoApi } from '../../../../shared/api/orcamento-api';
import { EsqueletoLista } from '../../../../shared/components/esqueleto/esqueleto-lista';
import { EstadoErro } from '../../../../shared/components/estado-erro/estado-erro';
import { Icone } from '../../../../shared/components/icone/icone';
import {
  linhasDoPrevisto,
  totalDoPrevisto,
} from '../../../../shared/components/previsto-por-grupo/linhas-do-previsto';
import {
  BlocoDoPrevisto,
  PrevistoPorGrupo,
} from '../../../../shared/components/previsto-por-grupo/previsto-por-grupo';
import { SeletorMes } from '../../../../shared/components/seletor-mes/seletor-mes';
import { AGORA } from '../../../../shared/util/agora';
import { Avisos } from '../../../../shared/util/avisos';
import { MesDoAno, competenciaIso, mesAtual, somarMeses } from '../../../../shared/util/datas';
import { MESES_LONGOS, brl } from '../../../../shared/util/formatacao';
import { AbasOrcamento } from '../../components/abas-orcamento/abas-orcamento';
import { valorDe } from '../../../../shared/util/recurso';

@Component({
  selector: 'app-orcamento-previsto',
  imports: [
    FormsModule,
    Button,
    Checkbox,
    ConfirmDialog,
    Skeleton,
    EsqueletoLista,
    EstadoErro,
    Icone,
    PrevistoPorGrupo,
    SeletorMes,
    AbasOrcamento,
  ],
  providers: [ConfirmationService],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './orcamento-previsto.html',
  styleUrl: './orcamento-previsto.scss',
})
export class OrcamentoPrevisto {
  private readonly orcamentoApi = inject(OrcamentoApi);
  private readonly categoriasApi = inject(CategoriasApi);
  private readonly confirmacao = inject(ConfirmationService);
  private readonly avisos = inject(Avisos);
  private readonly agora = inject(AGORA);

  protected readonly icones = { Copy };
  protected readonly brl = brl;
  protected readonly mes = signal<MesDoAno>(mesAtual(this.agora()));
  protected readonly editados = signal<ReadonlyMap<string, number>>(new Map());
  protected readonly repetirAteDezembro = signal(false);
  protected readonly salvando = signal(false);
  protected readonly copiando = signal(false);
  protected readonly nomeDoMes = computed(() => MESES_LONGOS[this.mes().mes - 1]);
  protected readonly nomeDoMesAnterior = computed(
    () => MESES_LONGOS[somarMeses(this.mes(), -1).mes - 1],
  );
  protected readonly podeRepetir = computed(() => this.mes().mes < 12);

  protected readonly base = rxResource({
    params: () => this.mes(),
    stream: ({ params }) =>
      forkJoin({
        categorias: this.categoriasApi.listar(true),
        relatorio: this.orcamentoApi.doMes(params.ano, params.mes),
      }),
  });

  protected readonly blocos = computed<BlocoDoPrevisto[]>(() => {
    const dados = valorDe(this.base);
    const categorias = (dados?.categorias ?? []).filter((c) => c.ativa);
    const relatorio = dados?.relatorio ?? null;
    return [
      {
        titulo: 'Despesas',
        tipo: 'DESPESA',
        linhas: linhasDoPrevisto(categorias, relatorio, 'DESPESA'),
      },
      {
        titulo: 'Receitas',
        tipo: 'RECEITA',
        linhas: linhasDoPrevisto(categorias, relatorio, 'RECEITA'),
      },
    ];
  });

  private readonly originais = computed(
    () =>
      new Map(
        this.blocos()
          .flatMap((bloco) => bloco.linhas)
          .map((linha) => [linha.id, linha.previsto]),
      ),
  );

  protected readonly alterados = computed(() => {
    const originais = this.originais();
    return [...this.editados().entries()].filter(
      ([id, valor]) => (originais.get(id) ?? 0) !== valor,
    );
  });

  protected readonly totais = computed(() => {
    const [despesas, receitas] = this.blocos().map((bloco) =>
      totalDoPrevisto(bloco.linhas, this.editados()),
    );
    return { despesas, receitas, sobra: Math.round((receitas - despesas) * 100) / 100 };
  });

  protected editar(categoriaId: string, valor: number | null): void {
    const editados = new Map(this.editados());
    editados.set(categoriaId, valor ?? 0);
    this.editados.set(editados);
  }

  protected trocarMes(mes: MesDoAno): void {
    this.mes.set(mes);
    this.editados.set(new Map());
  }

  protected confirmarCopia(): void {
    this.confirmacao.confirm({
      header: `Copiar o previsto de ${this.nomeDoMesAnterior()}?`,
      message: `Os valores previstos de ${this.nomeDoMesAnterior()} entram em ${this.nomeDoMes()}. Categorias que já têm previsto neste mês ficam como estão.`,
      acceptLabel: 'Copiar',
      rejectLabel: 'Voltar',
      rejectButtonProps: { severity: 'secondary', outlined: true },
      accept: () => this.copiarMesAnterior(),
    });
  }

  protected descartar(): void {
    this.editados.set(new Map());
  }

  protected salvar(): void {
    const alterados = this.alterados();
    if (!alterados.length || this.salvando()) {
      return;
    }
    const { ano, mes } = this.mes();
    const itens = alterados.map(([categoriaId, valorPrevisto]) => ({ categoriaId, valorPrevisto }));
    const proximos = this.repetirAteDezembro() && this.podeRepetir() ? this.mesesAteDezembro() : [];
    this.salvando.set(true);
    this.orcamentoApi
      .definir(ano, mes, itens)
      .pipe(
        switchMap(() =>
          proximos.length
            ? forkJoin(
                itens.map((i) =>
                  this.orcamentoApi.repetir(i.categoriaId, i.valorPrevisto, proximos, true),
                ),
              )
            : of([]),
        ),
      )
      .subscribe({
        next: () => {
          this.salvando.set(false);
          this.editados.set(new Map());
          this.avisos.sucesso(
            'Previsto salvo',
            `${itens.length} ${itens.length === 1 ? 'categoria atualizada' : 'categorias atualizadas'}${
              proximos.length ? ' até dezembro' : ` em ${this.nomeDoMes()}`
            }.`,
          );
          this.base.reload();
        },
        error: (erro: unknown) => {
          this.salvando.set(false);
          this.avisos.erro('Não foi possível salvar o previsto', erro);
        },
      });
  }

  private copiarMesAnterior(): void {
    const origem = somarMeses(this.mes(), -1);
    this.copiando.set(true);
    this.orcamentoApi
      .copiar(origem.ano, origem.mes, [competenciaIso(this.mes())], false)
      .subscribe({
        next: (copia) => {
          this.copiando.set(false);
          const gravadas = copia.meses.reduce((total, m) => total + m.gravadas, 0);
          this.avisos.sucesso(
            'Previsto copiado',
            gravadas
              ? `${gravadas} ${gravadas === 1 ? 'categoria recebeu' : 'categorias receberam'} o previsto de ${this.nomeDoMesAnterior()}.`
              : 'Nenhuma categoria nova para copiar.',
          );
          this.base.reload();
        },
        error: (erro: unknown) => {
          this.copiando.set(false);
          this.avisos.erro('Não foi possível copiar', erro);
        },
      });
  }

  private mesesAteDezembro(): string[] {
    const meses: string[] = [];
    for (
      let alvo = somarMeses(this.mes(), 1);
      alvo.ano === this.mes().ano;
      alvo = somarMeses(alvo, 1)
    ) {
      meses.push(competenciaIso(alvo));
    }
    return meses;
  }
}
