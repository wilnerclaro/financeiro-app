import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { rxResource, takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { ChevronDown, ChevronUp, CreditCard, Plus, Repeat } from 'lucide';
import { Button } from 'primeng/button';
import { DatePicker } from 'primeng/datepicker';
import { InputNumber } from 'primeng/inputnumber';
import { InputText } from 'primeng/inputtext';
import { Select } from 'primeng/select';
import { SelectButton } from 'primeng/selectbutton';
import { Skeleton } from 'primeng/skeleton';
import { Textarea } from 'primeng/textarea';
import { ToggleSwitch } from 'primeng/toggleswitch';
import { Observable, catchError, forkJoin, map, of, switchMap } from 'rxjs';
import {
  Categoria,
  Conta,
  Inicio,
  Lancamento,
  LancamentoRequest,
  TipoCategoria,
  TipoLancamento,
  TransferenciaRequest,
} from '../../../../shared/api/api.models';
import { CategoriasApi } from '../../../../shared/api/categorias-api';
import { ContasApi } from '../../../../shared/api/contas-api';
import { ConfiguracaoInicialApi } from '../../../../shared/api/configuracao-inicial-api';
import { InicioApi } from '../../../../shared/api/inicio-api';
import { LancamentosApi } from '../../../../shared/api/lancamentos-api';
import { TransferenciasApi } from '../../../../shared/api/transferencias-api';
import { EstadoErro } from '../../../../shared/components/estado-erro/estado-erro';
import { Icone } from '../../../../shared/components/icone/icone';
import { AGORA } from '../../../../shared/util/agora';
import { Avisos } from '../../../../shared/util/avisos';
import {
  MesDoAno,
  competenciaIso,
  deDate,
  hojeIso,
  mesesEntre,
  mesmoDiaMesesDepois,
  paraDate,
} from '../../../../shared/util/datas';
import { brl, competenciaCurta, dataCompleta } from '../../../../shared/util/formatacao';
import { dividirEmParcelas } from '../../../../shared/util/parcelas';
import { valorDe } from '../../../../shared/util/recurso';
import {
  CategoriaDialogo,
  NovaCategoria,
} from '../../../categorias/components/categoria-dialogo/categoria-dialogo';
import { ContaDialogo } from '../../../contas/components/conta-dialogo/conta-dialogo';
import { AlertasDoOrcamento } from '../../../orcamento/state/alertas-do-orcamento';

type TipoDoFormulario = TipoLancamento | 'TRANSFERENCIA';
type FormaDePagamento = 'DEBITO' | 'CREDITO';

interface DadosDoFormulario {
  contas: Conta[];
  categorias: Categoria[];
  rapido: Inicio['lancamentoRapido'] | null;
  lancamento: Lancamento | null;
}

interface Opcao {
  label: string;
  value: string;
}

interface GrupoDeCategoria extends Opcao {
  subcategorias: Opcao[];
}

const FORMAS_DE_PAGAMENTO: { label: string; value: FormaDePagamento }[] = [
  { label: 'Débito', value: 'DEBITO' },
  { label: 'Crédito', value: 'CREDITO' },
];

const MAXIMO_DE_PARCELAS = 24;
const MAXIMO_DE_MESES_REPETIDOS = 24;
const MESES_REPETIDOS_SUGERIDOS = 12;

const mesDe = (data: Date): MesDoAno => ({ ano: data.getFullYear(), mes: data.getMonth() + 1 });

const porRotulo = (a: Opcao, b: Opcao) => a.label.localeCompare(b.label, 'pt-BR');

const TIPOS: { label: string; value: TipoDoFormulario }[] = [
  { label: 'Despesa', value: 'DESPESA' },
  { label: 'Receita', value: 'RECEITA' },
  { label: 'Transferência', value: 'TRANSFERENCIA' },
];

@Component({
  selector: 'app-lancar',
  imports: [
    FormsModule,
    RouterLink,
    Button,
    DatePicker,
    InputNumber,
    InputText,
    Select,
    SelectButton,
    Skeleton,
    Textarea,
    ToggleSwitch,
    EstadoErro,
    Icone,
    CategoriaDialogo,
    ContaDialogo,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './lancar.html',
  styleUrl: './lancar.scss',
})
export class Lancar {
  private readonly lancamentosApi = inject(LancamentosApi);
  private readonly transferenciasApi = inject(TransferenciasApi);
  private readonly contasApi = inject(ContasApi);
  private readonly categoriasApi = inject(CategoriasApi);
  private readonly inicioApi = inject(InicioApi);
  private readonly avisos = inject(Avisos);
  private readonly alertasDoOrcamento = inject(AlertasDoOrcamento);
  private readonly router = inject(Router);
  private readonly agora = inject(AGORA);
  private readonly configuracaoApi = inject(ConfiguracaoInicialApi);
  private readonly destroyRef = inject(DestroyRef);

  readonly id = input<string>();
  readonly configuracaoInicial = input<string>();
  protected readonly primeirosPassos = computed(
    () => this.configuracaoInicial() === 'true' && !this.id(),
  );
  protected readonly lancamentoRegistrado = signal(false);
  protected readonly concluindoConfiguracao = signal(false);
  protected readonly erroNaConclusao = signal(false);

  protected readonly icones = { ChevronDown, ChevronUp, CreditCard, Plus, Repeat };
  protected readonly tipos = TIPOS;
  protected readonly formasDePagamento = FORMAS_DE_PAGAMENTO;

  protected readonly tipo = signal<TipoDoFormulario>('DESPESA');
  protected readonly valor = signal<number | null>(null);
  protected readonly grupoId = signal<string | null>(null);
  protected readonly subcategoriaId = signal<string | null>(null);
  protected readonly categoriaId = computed(() => this.subcategoriaId() ?? this.grupoId());
  protected readonly contaId = signal<string | null>(null);
  protected readonly contaDestinoId = signal<string | null>(null);
  protected readonly formaDePagamento = signal<FormaDePagamento>('DEBITO');
  protected readonly parcelas = signal(1);
  protected readonly repetir = signal(false);
  private readonly repetirAteEscolhido = signal<Date | null>(null);
  protected readonly data = signal<Date>(paraDate(hojeIso(this.agora())));
  protected readonly pago = signal(true);
  protected readonly descricao = signal('');
  protected readonly vencimento = signal<Date | null>(null);
  protected readonly observacao = signal('');
  protected readonly maisDetalhes = signal(false);
  protected readonly salvando = signal(false);
  protected readonly tentouSalvar = signal(false);
  protected readonly cadastrandoConta = signal(false);
  protected readonly novaCategoria = signal<NovaCategoria | null>(null);
  protected readonly filtroDoGrupo = signal('');
  protected readonly filtroDaSubcategoria = signal('');
  private readonly categoriasCriadas = signal<Categoria[]>([]);

  protected readonly base = rxResource({
    params: () => ({ id: this.id() }),
    stream: ({ params }) => this.carregar(params.id),
  });

  protected readonly editando = computed(() => !!this.id());
  protected readonly ehTransferencia = computed(() => this.tipo() === 'TRANSFERENCIA');
  protected readonly contas = computed(() => valorDe(this.base)?.contas ?? []);
  private readonly todasAsOpcoesDeConta = computed<Opcao[]>(() =>
    this.contas().map((c) => ({ label: c.nome, value: c.id })),
  );
  protected readonly opcoesDeConta = computed<Opcao[]>(() =>
    this.tipo() === 'DESPESA'
      ? this.todasAsOpcoesDeConta().filter((o) => !this.bancoDoCartao(o.value))
      : this.todasAsOpcoesDeConta(),
  );
  protected readonly opcoesDeDestino = computed<Opcao[]>(() =>
    this.todasAsOpcoesDeConta().filter((o) => o.value !== this.contaId()),
  );
  protected readonly cartaoLigado = computed(() =>
    this.contas().find(
      (c) =>
        c.tipo === 'CARTAO_CREDITO' && c.contaPagamentoId && c.contaPagamentoId === this.contaId(),
    ),
  );
  protected readonly podeEscolherCredito = computed(
    () => this.tipo() === 'DESPESA' && !!this.cartaoLigado(),
  );
  protected readonly noCredito = computed(
    () => this.podeEscolherCredito() && this.formaDePagamento() === 'CREDITO',
  );
  private readonly contaDoLancamento = computed(() =>
    this.noCredito() ? this.cartaoLigado()!.id : this.contaId(),
  );
  protected readonly contaSelecionada = computed(() =>
    this.contas().find((c) => c.id === this.contaDoLancamento()),
  );
  protected readonly ehCartao = computed(
    () => !this.ehTransferencia() && this.contaSelecionada()?.tipo === 'CARTAO_CREDITO',
  );
  protected readonly podeParcelar = computed(
    () => this.ehCartao() && this.tipo() === 'DESPESA' && !this.editando(),
  );
  protected readonly opcoesDeParcelas = computed(() =>
    Array.from({ length: MAXIMO_DE_PARCELAS }, (_, i) => i + 1).map((quantidade) => ({
      value: quantidade,
      label: this.rotuloDaParcela(quantidade),
    })),
  );
  protected readonly valoresDasParcelas = computed(() =>
    dividirEmParcelas(this.valor() ?? 0, this.podeParcelar() ? this.parcelas() : 1),
  );
  protected readonly avisoDoCartao = computed(() => {
    const [primeira, outra] = this.valoresDasParcelas();
    if (outra === undefined) {
      return 'Entra na fatura do cartão e fica pendente até você pagar a fatura.';
    }
    const centavos = primeira === outra ? '' : ` A 1ª fica com os centavos: ${brl(primeira)}.`;
    return `Uma parcela em cada fatura, a partir da fatura desta compra.${centavos} Ficam pendentes até você pagar cada fatura.`;
  });
  protected readonly podeRepetir = computed(
    () =>
      !this.editando() && !this.ehTransferencia() && !(this.podeParcelar() && this.parcelas() > 1),
  );
  protected readonly vaiRepetir = computed(() => this.podeRepetir() && this.repetir());
  protected readonly repetirAte = computed(() => {
    const escolhido = this.repetirAteEscolhido();
    if (escolhido) {
      return escolhido;
    }
    const sugerido = mesmoDiaMesesDepois(deDate(this.data()), MESES_REPETIDOS_SUGERIDOS);
    return paraDate(sugerido);
  });
  protected readonly limitesDoRepetir = computed(() => {
    const data = deDate(this.data());
    const primeiro = paraDate(mesmoDiaMesesDepois(data, 1));
    return {
      minimo: new Date(primeiro.getFullYear(), primeiro.getMonth(), 1),
      maximo: paraDate(mesmoDiaMesesDepois(data, MAXIMO_DE_MESES_REPETIDOS)),
    };
  });
  private readonly mesesRepetidos = computed(() =>
    mesesEntre(mesDe(this.data()), mesDe(this.repetirAte())),
  );
  protected readonly resumoDaRepeticao = computed(() => {
    const meses = this.mesesRepetidos();
    const data = deDate(this.data());
    const periodo = `${meses + 1} lançamentos, de ${dataCompleta(data)} a ${dataCompleta(
      mesmoDiaMesesDepois(data, meses),
    )}.`;
    if (this.ehCartao()) {
      return `${periodo} Uma compra em cada fatura.`;
    }
    return this.ficaPago()
      ? `${periodo} O primeiro já entra pago; os outros ficam pendentes.`
      : `${periodo} Ficam pendentes até você pagar cada um.`;
  });
  protected readonly dataFutura = computed(() => deDate(this.data()) > hojeIso(this.agora()));
  protected readonly podeMarcarPago = computed(() => !this.ehCartao() && !this.dataFutura());
  protected readonly ficaPago = computed(() => this.podeMarcarPago() && this.pago());

  private readonly categorias = computed(() => {
    const todas = [...(valorDe(this.base)?.categorias ?? []), ...this.categoriasCriadas()];
    return [...new Map(todas.map((c) => [c.id, c])).values()];
  });

  protected readonly grupos = computed<GrupoDeCategoria[]>(() => {
    const tipo = this.tipo();
    const doTipo = this.categorias().filter((c) => c.tipo === tipo);
    const ids = new Set(doTipo.map((c) => c.id));
    return doTipo
      .filter((c) => !c.categoriaPaiId || !ids.has(c.categoriaPaiId))
      .map((raiz) => ({
        label: raiz.nomeCategoriaPai ? `${raiz.nomeCategoriaPai} › ${raiz.nome}` : raiz.nome,
        value: raiz.id,
        subcategorias: doTipo
          .filter((c) => c.categoriaPaiId === raiz.id)
          .map((c) => ({ label: c.nome, value: c.id }))
          .sort(porRotulo),
      }))
      .sort(porRotulo);
  });

  protected readonly grupoEscolhido = computed(() =>
    this.grupos().find((g) => g.value === this.grupoId()),
  );

  protected readonly subcategorias = computed(() => this.grupoEscolhido()?.subcategorias ?? []);

  protected readonly placeholderDaSubcategoria = computed(() => {
    if (!this.grupoEscolhido()) {
      return 'Escolha a categoria antes';
    }
    return this.subcategorias().length ? 'Escolha a subcategoria' : 'Nenhuma ainda';
  });

  protected readonly gruposParaNovaCategoria = computed(() =>
    this.categorias()
      .filter((c) => c.tipo === this.tipo() && !c.categoriaPaiId)
      .map((c) => ({ label: c.nome, value: c.id }))
      .sort(porRotulo),
  );

  protected readonly nomeDaCategoria = computed(() => {
    const categoria = this.categorias().find((c) => c.id === this.categoriaId());
    return categoria?.nome ?? '';
  });

  protected readonly erros = computed(() => ({
    valor: !this.valor() || this.valor()! <= 0 ? 'Informe um valor maior que zero.' : '',
    categoria: !this.ehTransferencia() && !this.categoriaId() ? 'Escolha uma categoria.' : '',
    conta: !this.contaId() ? 'Escolha uma conta.' : '',
    destino: this.ehTransferencia() && !this.contaDestinoId() ? 'Escolha a conta de destino.' : '',
    repetir:
      this.vaiRepetir() &&
      (this.mesesRepetidos() < 1 || this.mesesRepetidos() > MAXIMO_DE_MESES_REPETIDOS)
        ? 'Escolha um mês depois do lançamento, em até 24 meses.'
        : '',
  }));

  protected readonly valido = computed(() => Object.values(this.erros()).every((e) => !e));

  protected readonly rotuloDoPago = computed(() =>
    this.tipo() === 'RECEITA' ? 'Já recebi' : 'Já paguei',
  );

  constructor() {
    effect(() => {
      const dados = valorDe(this.base);
      if (dados) {
        untracked(() => this.preencher(dados));
      }
    });
  }

  protected escolherTipo(tipo: TipoDoFormulario): void {
    if (tipo === this.tipo()) {
      return;
    }
    this.tipo.set(tipo);
    this.escolherGrupo(null);
    this.contaDestinoId.set(null);
    this.escolherContaDoLancamento(this.contaId());
  }

  protected escolherGrupo(grupoId: string | null): void {
    this.grupoId.set(grupoId);
    this.subcategoriaId.set(null);
  }

  protected cadastrarGrupo(seletor: Select): void {
    this.abrirNovaCategoria(seletor, null, this.filtroDoGrupo());
  }

  protected cadastrarSubcategoria(seletor: Select): void {
    this.abrirNovaCategoria(seletor, this.grupoId(), this.filtroDaSubcategoria());
  }

  protected categoriaCriada(categoria: Categoria): void {
    this.categoriasCriadas.update((criadas) => [...criadas, categoria]);
    this.escolherCategoria(this.categorias(), categoria.id);
    this.novaCategoria.set(null);
  }

  protected escolherRepetirAte(data: Date | null): void {
    this.repetirAteEscolhido.set(data);
  }

  protected escolherConta(contaId: string | null): void {
    this.contaId.set(contaId);
    if (this.contaDestinoId() === contaId) {
      this.contaDestinoId.set(null);
    }
  }

  protected tentarDeNovo(): void {
    this.base.reload();
  }

  protected contaCriada(conta: Conta): void {
    this.base.update((dados) => dados && { ...dados, contas: [...dados.contas, conta] });
    if (this.ehTransferencia() && this.contaId()) {
      this.contaDestinoId.set(conta.id);
    } else {
      this.escolherConta(conta.id);
    }
    this.cadastrandoConta.set(false);
  }

  protected salvar(fazerOutro: boolean): void {
    this.tentouSalvar.set(true);
    if (!this.valido() || this.salvando() || this.lancamentoRegistrado()) {
      return;
    }
    this.salvando.set(true);
    const descricao = this.descricaoFinal();
    const valor = this.valor()!;
    const parcelado = this.podeParcelar() && this.parcelas() > 1 ? ` em ${this.parcelas()}x` : '';
    const ate = mesDe(this.repetirAte());
    const repetido = this.vaiRepetir()
      ? ` · todo mês até ${competenciaCurta(ate.ano, ate.mes)}`
      : '';
    const pedido: Observable<Lancamento | null> = this.ehTransferencia()
      ? this.transferenciasApi.criar(this.pedidoDeTransferencia()).pipe(map(() => null))
      : this.editando()
        ? this.lancamentosApi.atualizar(this.id()!, this.pedidoDeLancamento())
        : this.lancamentosApi.criar(this.pedidoDeLancamento());

    pedido.subscribe({
      next: (salvo) => {
        this.salvando.set(false);
        this.avisos.sucesso(
          this.editando() ? 'Lançamento atualizado' : 'Lançamento salvo',
          `${descricao} · ${brl(valor)}${parcelado}${repetido}`,
        );
        this.avisarSeChegouAoLimite(salvo);
        if (this.primeirosPassos()) {
          this.lancamentoRegistrado.set(true);
          this.concluirConfiguracao();
        } else if (fazerOutro) {
          this.limparParaOutro();
        } else {
          void this.router.navigateByUrl('/lancamentos');
        }
      },
      error: (erro: unknown) => {
        this.salvando.set(false);
        this.avisos.erro('Não foi possível salvar', erro);
      },
    });
  }

  private avisarSeChegouAoLimite(lancamento: Lancamento | null): void {
    if (lancamento?.tipo === 'DESPESA' && lancamento.status !== 'CANCELADO') {
      this.alertasDoOrcamento.avisarDoLancamento(
        lancamento.categoriaId,
        lancamento.dataCompetencia,
      );
    }
  }

  protected concluirConfiguracao(): void {
    if (!this.lancamentoRegistrado() || this.concluindoConfiguracao()) {
      return;
    }
    this.concluindoConfiguracao.set(true);
    this.erroNaConclusao.set(false);
    this.configuracaoApi
      .buscar()
      .pipe(
        switchMap((configuracao) =>
          this.configuracaoApi.salvar({
            ...configuracao,
            etapa: 'CONCLUIDO',
            pausado: false,
          }),
        ),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => {
          this.concluindoConfiguracao.set(false);
          void this.router.navigateByUrl('/configuracao-inicial', { replaceUrl: true });
        },
        error: () => {
          this.concluindoConfiguracao.set(false);
          this.erroNaConclusao.set(true);
        },
      });
  }

  private carregar(id: string | undefined): Observable<DadosDoFormulario> {
    return forkJoin({
      contas: this.contasApi.listar(true),
      categorias: this.categoriasApi.listar(true),
      rapido: id
        ? of(null)
        : this.inicioApi.buscar().pipe(
            catchError(() => of(null)),
            map((inicio) => inicio?.lancamentoRapido ?? null),
          ),
      lancamento: id ? this.lancamentosApi.buscar(id) : of(null),
    });
  }

  private preencher(dados: DadosDoFormulario): void {
    const lancamento = dados.lancamento;
    if (lancamento) {
      this.tipo.set(lancamento.tipo);
      this.valor.set(lancamento.valor);
      this.escolherCategoria(dados.categorias, lancamento.categoriaId);
      this.escolherContaDoLancamento(lancamento.contaId, dados.contas);
      this.data.set(paraDate(lancamento.dataCompra ?? lancamento.dataCompetencia));
      this.pago.set(lancamento.status === 'PAGO');
      this.descricao.set(lancamento.descricao);
      this.vencimento.set(lancamento.dataVencimento ? paraDate(lancamento.dataVencimento) : null);
      this.observacao.set(lancamento.observacao ?? '');
      this.maisDetalhes.set(true);
      return;
    }
    if (!this.contaId()) {
      const sugerida = dados.contas.find((c) => c.id === dados.rapido?.contaId);
      const primeira = dados.contas.find((c) => !this.bancoDoCartao(c.id, dados.contas));
      this.escolherContaDoLancamento((sugerida ?? primeira)?.id ?? null, dados.contas);
    }
  }

  private escolherContaDoLancamento(contaId: string | null, contas = this.contas()): void {
    const banco = this.tipo() === 'DESPESA' ? this.bancoDoCartao(contaId, contas) : undefined;
    this.contaId.set(banco ? banco.id : contaId);
    if (banco) {
      this.formaDePagamento.set('CREDITO');
    }
  }

  private bancoDoCartao(contaId: string | null, contas = this.contas()): Conta | undefined {
    const cartao = contas.find((c) => c.id === contaId && c.tipo === 'CARTAO_CREDITO');
    return contas.find((c) => c.id === cartao?.contaPagamentoId);
  }

  private rotuloDaParcela(quantidade: number): string {
    if (quantidade === 1) {
      return 'À vista (1x)';
    }
    const valor = this.valor();
    return valor
      ? `${quantidade}x de ${brl(dividirEmParcelas(valor, quantidade)[1])}`
      : `${quantidade}x`;
  }

  private abrirNovaCategoria(seletor: Select, categoriaPaiId: string | null, nome: string): void {
    seletor.hide();
    this.novaCategoria.set({ tipo: this.tipo() as TipoCategoria, categoriaPaiId, nome });
  }

  private escolherCategoria(categorias: Categoria[], categoriaId: string): void {
    const categoria = categorias.find((c) => c.id === categoriaId);
    const temGrupo = categorias.some((c) => c.id === categoria?.categoriaPaiId);
    this.grupoId.set(temGrupo ? categoria!.categoriaPaiId : categoriaId);
    this.subcategoriaId.set(temGrupo ? categoriaId : null);
  }

  private descricaoFinal(): string {
    const digitada = this.descricao().trim();
    if (digitada) {
      return digitada;
    }
    if (this.ehTransferencia()) {
      const destino = this.contas().find((c) => c.id === this.contaDestinoId());
      return `Transferência para ${destino?.nome ?? 'outra conta'}`;
    }
    return this.nomeDaCategoria();
  }

  private pedidoDeLancamento(): LancamentoRequest {
    const data = deDate(this.data());
    const vencimento = this.vencimento();
    return {
      contaId: this.contaDoLancamento()!,
      categoriaId: this.categoriaId()!,
      descricao: this.descricaoFinal(),
      tipo: this.tipo() as TipoLancamento,
      valor: this.valor()!,
      dataCompetencia: data,
      dataVencimento: vencimento ? deDate(vencimento) : data,
      dataPagamento: this.ficaPago() ? data : null,
      observacao: this.observacao().trim() || null,
      ...(this.podeParcelar() ? { parcelas: this.parcelas() } : {}),
      ...(this.vaiRepetir() ? { repetirAte: competenciaIso(mesDe(this.repetirAte())) } : {}),
    };
  }

  private pedidoDeTransferencia(): TransferenciaRequest {
    return {
      contaOrigemId: this.contaId()!,
      contaDestinoId: this.contaDestinoId()!,
      valor: this.valor()!,
      dataTransferencia: deDate(this.data()),
      descricao: this.descricaoFinal(),
    };
  }

  private limparParaOutro(): void {
    this.valor.set(null);
    this.parcelas.set(1);
    this.repetir.set(false);
    this.repetirAteEscolhido.set(null);
    this.escolherGrupo(null);
    this.descricao.set('');
    this.vencimento.set(null);
    this.observacao.set('');
    this.tentouSalvar.set(false);
  }
}
