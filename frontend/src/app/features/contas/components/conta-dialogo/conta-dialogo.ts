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
import { Select } from 'primeng/select';
import { ToggleSwitch } from 'primeng/toggleswitch';
import { Observable } from 'rxjs';
import { Conta, TipoConta } from '../../../../shared/api/api.models';
import { ContasApi } from '../../../../shared/api/contas-api';
import { Avisos } from '../../../../shared/util/avisos';
import { TIPOS_DE_CONTA } from '../../tipos-de-conta';

export type ModoDoDialogo = 'criar' | 'editar' | 'saldo';

@Component({
  selector: 'app-conta-dialogo',
  imports: [FormsModule, Button, Dialog, InputNumber, InputText, Select, ToggleSwitch],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './conta-dialogo.html',
  styles: `
    .corpo {
      display: flex;
      flex-direction: column;
      gap: var(--e4);
    }

    .duas {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: var(--e3);
    }

    .erro {
      color: var(--des);
    }

    .alternar {
      display: inline-flex;
      align-items: center;
      gap: var(--e2);
    }
  `,
})
export class ContaDialogo {
  private readonly contasApi = inject(ContasApi);
  private readonly avisos = inject(Avisos);

  readonly modo = input<ModoDoDialogo | null>(null);
  readonly conta = input<Conta | null>(null);
  readonly contas = input<Conta[]>([]);
  readonly fechar = output();
  readonly salvo = output<Conta>();

  protected readonly tipos = TIPOS_DE_CONTA;
  protected readonly nome = signal('');
  protected readonly tipo = signal<TipoConta>('CONTA_CORRENTE');
  protected readonly saldoInicial = signal<number | null>(0);
  protected readonly diaFechamento = signal<number | null>(null);
  protected readonly diaVencimento = signal<number | null>(null);
  protected readonly contaPagamentoId = signal<string | null>(null);
  protected readonly temCartao = signal(false);
  protected readonly cartaoFechamento = signal<number | null>(null);
  protected readonly cartaoVencimento = signal<number | null>(null);
  protected readonly salvando = signal(false);
  protected readonly tentouSalvar = signal(false);

  protected readonly titulo = computed(() => {
    switch (this.modo()) {
      case 'editar':
        return 'Editar conta';
      case 'saldo':
        return 'Corrigir saldo inicial';
      default:
        return 'Nova conta';
    }
  });
  protected readonly ehCartao = computed(() => this.tipo() === 'CARTAO_CREDITO');
  protected readonly ehBancaria = computed(
    () => this.tipo() === 'CONTA_CORRENTE' || this.tipo() === 'POUPANCA',
  );
  protected readonly cartaoLigado = computed(() => {
    const conta = this.conta();
    return conta ? (cartaoAtivoDe(this.contas(), conta.id) ?? null) : null;
  });
  protected readonly opcoesDeContaPagamento = computed(() => {
    const id = this.conta()?.id;
    return this.contas()
      .filter(
        (c) =>
          c.ativa &&
          c.id !== id &&
          (c.tipo === 'CONTA_CORRENTE' || c.tipo === 'POUPANCA') &&
          (cartaoAtivoDe(this.contas(), c.id)?.id ?? id) === id,
      )
      .map((c) => ({ label: c.nome, value: c.id }));
  });
  protected readonly erros = computed(() => ({
    nome: this.modo() !== 'saldo' && !this.nome().trim() ? 'Informe o nome da conta.' : '',
    saldo:
      this.modo() !== 'editar' && this.saldoInicial() === null ? 'Informe o saldo inicial.' : '',
    dias:
      this.modo() !== 'saldo' && this.ehCartao() && (!this.diaFechamento() || !this.diaVencimento())
        ? 'Cartão de crédito precisa do dia de fechamento e do dia de vencimento.'
        : '',
    cartao:
      this.modo() !== 'saldo' &&
      this.ehBancaria() &&
      this.temCartao() &&
      (!this.cartaoFechamento() || !this.cartaoVencimento())
        ? 'Informe o dia de fechamento e o dia de vencimento do cartão.'
        : '',
  }));

  constructor() {
    effect(() => {
      const modo = this.modo();
      const conta = this.conta();
      untracked(() => this.preencher(modo, conta));
    });
  }

  protected salvar(): void {
    this.tentouSalvar.set(true);
    if (Object.values(this.erros()).some(Boolean) || this.salvando()) {
      return;
    }
    this.salvando.set(true);
    this.pedido().subscribe({
      next: (conta) => {
        this.salvando.set(false);
        this.avisos.sucesso(
          this.modo() === 'criar' ? 'Conta criada' : 'Conta atualizada',
          conta.nome,
        );
        this.salvo.emit(conta);
      },
      error: (erro: unknown) => {
        this.salvando.set(false);
        this.avisos.erro('Não foi possível salvar a conta', erro);
      },
    });
  }

  protected selecionarSaldo(evento: Event): void {
    if (evento.target instanceof HTMLInputElement) {
      evento.target.select();
    }
  }

  private pedido(): Observable<Conta> {
    const conta = this.conta();
    const fechamento = this.cartaoFechamento();
    const vencimento = this.cartaoVencimento();
    const dados = {
      nome: this.nome().trim(),
      tipo: this.tipo(),
      diaFechamento: this.ehCartao() ? this.diaFechamento() : null,
      diaVencimento: this.ehCartao() ? this.diaVencimento() : null,
      contaPagamentoId: this.ehCartao() ? this.contaPagamentoId() : null,
      cartao:
        this.ehBancaria() && this.temCartao() && fechamento && vencimento
          ? { diaFechamento: fechamento, diaVencimento: vencimento }
          : null,
    };
    if (this.modo() === 'saldo' && conta) {
      return this.contasApi.corrigirSaldoInicial(conta.id, this.saldoInicial() ?? 0);
    }
    if (this.modo() === 'editar' && conta) {
      return this.contasApi.atualizar(conta.id, dados);
    }
    return this.contasApi.criar({ ...dados, saldoInicial: this.saldoInicial() ?? 0 });
  }

  private preencher(modo: ModoDoDialogo | null, conta: Conta | null): void {
    this.tentouSalvar.set(false);
    this.nome.set(conta?.nome ?? '');
    this.tipo.set(conta?.tipo ?? 'CONTA_CORRENTE');
    this.saldoInicial.set(conta?.saldoInicial ?? 0);
    this.diaFechamento.set(conta?.diaFechamento ?? null);
    this.diaVencimento.set(conta?.diaVencimento ?? null);
    this.contaPagamentoId.set(conta?.contaPagamentoId ?? null);
    const cartao = conta ? cartaoAtivoDe(this.contas(), conta.id) : undefined;
    this.temCartao.set(!!cartao);
    this.cartaoFechamento.set(cartao?.diaFechamento ?? null);
    this.cartaoVencimento.set(cartao?.diaVencimento ?? null);
    if (modo === 'criar') {
      this.nome.set('');
    }
  }
}

function cartaoAtivoDe(contas: Conta[], contaId: string): Conta | undefined {
  return contas.find(
    (c) => c.tipo === 'CARTAO_CREDITO' && c.ativa && c.contaPagamentoId === contaId,
  );
}
