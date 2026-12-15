import { DOCUMENT } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ChartData, ChartOptions, TooltipItem } from 'chart.js';
import { ArrowLeft, ChevronLeft, ChevronRight, Pencil } from 'lucide';
import { Button } from 'primeng/button';
import { UIChart } from 'primeng/chart';
import { Dialog } from 'primeng/dialog';
import { InputNumber } from 'primeng/inputnumber';
import { ProgressBar } from 'primeng/progressbar';
import { SelectButton } from 'primeng/selectbutton';
import { Skeleton } from 'primeng/skeleton';
import { Tema } from '../../../../core/config/tema';
import { Meta, MesDaMeta } from '../../../../shared/api/api.models';
import { MetasApi } from '../../../../shared/api/metas-api';
import { EstadoErro } from '../../../../shared/components/estado-erro/estado-erro';
import { Icone } from '../../../../shared/components/icone/icone';
import { AGORA } from '../../../../shared/util/agora';
import { Avisos } from '../../../../shared/util/avisos';
import { comTransparencia, corDoToken } from '../../../../shared/util/cores-do-grafico';
import {
  MESES_CURTOS,
  MESES_LONGOS,
  brl,
  percentual,
  rotuloDoMes,
} from '../../../../shared/util/formatacao';
import { valorDe } from '../../../../shared/util/recurso';
import { MetaDialogo, PedidoDeMeta } from '../../components/meta-dialogo/meta-dialogo';

type TipoDoMovimento = 'APORTE' | 'RESGATE';

interface LinhaDoMes extends MesDaMeta {
  rotulo: string;
  rotuloCurto: string;
  acumulado: number | null;
}

const TIPOS_DE_MOVIMENTO: { label: string; value: TipoDoMovimento }[] = [
  { label: 'Aporte', value: 'APORTE' },
  { label: 'Resgate', value: 'RESGATE' },
];

const somar = (...valores: number[]) =>
  Math.round(valores.reduce((total, valor) => total + valor * 100, 0)) / 100;

const COMPACTO = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 });

@Component({
  selector: 'app-meta-detalhe',
  imports: [
    FormsModule,
    RouterLink,
    Button,
    Dialog,
    InputNumber,
    ProgressBar,
    SelectButton,
    Skeleton,
    UIChart,
    EstadoErro,
    Icone,
    MetaDialogo,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './meta-detalhe.html',
  styleUrl: './meta-detalhe.scss',
})
export class MetaDetalhe {
  private readonly metasApi = inject(MetasApi);
  private readonly avisos = inject(Avisos);
  private readonly documento = inject(DOCUMENT);
  private readonly tema = inject(Tema);
  private readonly hoje = inject(AGORA)();

  readonly id = input.required<string>();
  readonly registrar = input<string>();

  protected readonly icones = { ArrowLeft, ChevronLeft, ChevronRight, Pencil };
  protected readonly brl = brl;
  protected readonly percentual = percentual;
  protected readonly tiposDeMovimento = TIPOS_DE_MOVIMENTO;
  protected readonly anoAtual = this.hoje.getFullYear();
  protected readonly mesAtual = this.hoje.getMonth() + 1;
  protected readonly nomeDoMesAtual = MESES_LONGOS[this.mesAtual - 1];

  protected readonly ano = signal(this.anoAtual);
  protected readonly tipoDoMovimento = signal<TipoDoMovimento>('APORTE');
  protected readonly valorDoMovimento = signal<number | null>(null);
  protected readonly registrando = signal(false);
  protected readonly mesEmEdicao = signal<LinhaDoMes | null>(null);
  protected readonly aporteDoMes = signal<number | null>(null);
  protected readonly jurosDoMes = signal<number | null>(null);
  protected readonly salvandoMes = signal(false);
  protected readonly pedido = signal<PedidoDeMeta | null>(null);

  protected readonly recurso = rxResource({
    params: () => ({ id: this.id(), ano: this.ano() }),
    stream: ({ params }) => this.metasApi.buscar(params.id, params.ano),
  });

  protected readonly meta = computed(() => valorDe(this.recurso));
  protected readonly podeRegistrar = computed(
    () => this.ano() === this.anoAtual && !!this.meta()?.ativa,
  );

  private readonly ultimoMesComAcumulado = computed(() => {
    const meta = this.meta();
    if (!meta || this.ano() < this.anoAtual) {
      return 12;
    }
    const comMovimento = meta.meses.filter((m) => m.aporte !== 0 || m.juros !== 0);
    const ultimoMovimento = comMovimento.length ? comMovimento[comMovimento.length - 1].mes : 0;
    return this.ano() === this.anoAtual
      ? Math.max(this.mesAtual, ultimoMovimento)
      : ultimoMovimento;
  });

  protected readonly linhas = computed<LinhaDoMes[]>(() => {
    const meta = this.meta();
    if (!meta) {
      return [];
    }
    let acumulado = meta.acumuladoNoInicioDoAno;
    return meta.meses.map((m) => {
      acumulado = somar(acumulado, m.aporte, m.juros);
      return {
        ...m,
        rotulo: rotuloDoMes(this.ano(), m.mes),
        rotuloCurto: MESES_CURTOS[m.mes - 1],
        acumulado: m.mes <= this.ultimoMesComAcumulado() ? acumulado : null,
      };
    });
  });

  protected readonly totaisDoAno = computed(() => ({
    aporte: somar(...this.linhas().map((l) => l.aporte)),
    juros: somar(...this.linhas().map((l) => l.juros)),
  }));

  protected readonly resumoDoGrafico = computed(() => {
    const meta = this.meta();
    const ultima = [...this.linhas()].reverse().find((l) => l.acumulado !== null);
    if (!meta || !ultima) {
      return `Nada registrado em ${this.ano()}.`;
    }
    return `Acumulado em ${ultima.rotulo.toLowerCase()}: ${brl(ultima.acumulado!)} de ${brl(meta.valorNecessario)} necessários. Os valores de cada mês estão na tabela abaixo.`;
  });

  protected readonly dadosDoGrafico = computed<ChartData<'line'>>(() => {
    const cores = this.cores();
    const necessario = this.meta()?.valorNecessario ?? 0;
    return {
      labels: MESES_CURTOS,
      datasets: [
        {
          label: 'Acumulado',
          data: this.linhas().map((l) => l.acumulado),
          borderColor: cores.ok,
          backgroundColor: comTransparencia(cores.ok, 0.14),
          pointBackgroundColor: cores.ok,
          fill: true,
          cubicInterpolationMode: 'monotone',
          borderWidth: 2,
          pointRadius: 4,
          pointHoverRadius: 6,
        },
        {
          label: 'Necessário',
          data: MESES_CURTOS.map(() => necessario),
          borderColor: cores.texto,
          borderDash: [6, 5],
          pointStyle: 'line',
          fill: false,
          borderWidth: 2,
          pointRadius: 0,
          pointHoverRadius: 0,
        },
      ],
    };
  });

  protected readonly opcoesDoGrafico = computed<ChartOptions<'line'>>(() => {
    const cores = this.cores();
    return {
      maintainAspectRatio: false,
      animation: this.menosMovimento() ? false : { duration: 700, easing: 'easeOutQuart' },
      interaction: { mode: 'index', intersect: false },
      plugins: {
        legend: {
          position: 'bottom',
          align: 'start',
          labels: { color: cores.texto, usePointStyle: true, boxWidth: 8, boxHeight: 8 },
        },
        tooltip: {
          callbacks: {
            label: (item: TooltipItem<'line'>) =>
              `${item.dataset.label}: ${brl(item.parsed.y ?? 0)}`,
          },
        },
      },
      scales: {
        x: {
          grid: { display: false },
          ticks: { color: cores.texto, maxRotation: 0, autoSkipPadding: 8 },
          border: { display: false },
        },
        y: {
          beginAtZero: true,
          grid: { color: cores.grade },
          border: { display: false },
          ticks: { color: cores.texto, maxTicksLimit: 5, callback: (v) => COMPACTO.format(+v) },
        },
      },
    };
  });

  protected progresso(meta: Meta): number {
    return Math.min(meta.percentualAtingido, 1) * 100;
  }

  protected mudarAno(passo: number): void {
    this.ano.update((ano) => ano + passo);
  }

  protected registrarMovimento(): void {
    const meta = this.meta();
    const valor = this.valorDoMovimento();
    if (!meta || !valor || valor <= 0 || this.registrando()) {
      return;
    }
    const doMes = meta.meses[this.mesAtual - 1];
    const sinal = this.tipoDoMovimento() === 'APORTE' ? 1 : -1;
    const rotulo = this.tipoDoMovimento() === 'APORTE' ? 'Aporte' : 'Resgate';
    this.registrando.set(true);
    this.salvarMes(
      this.mesAtual,
      somar(doMes.aporte, sinal * valor),
      doMes.juros,
      `${rotulo} registrado`,
      `${brl(valor)} em ${this.nomeDoMesAtual}`,
      () => {
        this.registrando.set(false);
        this.valorDoMovimento.set(null);
      },
    );
  }

  protected editarMes(linha: LinhaDoMes): void {
    this.aporteDoMes.set(linha.aporte);
    this.jurosDoMes.set(linha.juros);
    this.mesEmEdicao.set(linha);
  }

  protected salvarMesEmEdicao(): void {
    const linha = this.mesEmEdicao();
    if (!linha || this.salvandoMes()) {
      return;
    }
    this.salvandoMes.set(true);
    this.salvarMes(
      linha.mes,
      this.aporteDoMes() ?? 0,
      this.jurosDoMes() ?? 0,
      'Mês salvo',
      linha.rotulo,
      () => {
        this.salvandoMes.set(false);
        this.mesEmEdicao.set(null);
      },
    );
  }

  protected retomar(): void {
    const meta = this.meta();
    if (!meta) {
      return;
    }
    this.metasApi.retomar(meta.id).subscribe({
      next: () => {
        this.avisos.sucesso('Meta retomada', meta.nome);
        this.recurso.reload();
      },
      error: (erro: unknown) => this.avisos.erro('Não foi possível retomar', erro),
    });
  }

  protected metaSalva(): void {
    this.pedido.set(null);
    this.recurso.reload();
  }

  private salvarMes(
    mes: number,
    aporte: number,
    juros: number,
    titulo: string,
    detalhe: string,
    concluir: () => void,
  ): void {
    this.metasApi.registrarMovimento(this.id(), this.ano(), mes, { aporte, juros }).subscribe({
      next: (meta) => {
        concluir();
        this.recurso.set(meta);
        this.avisos.sucesso(titulo, detalhe);
      },
      error: (erro: unknown) => {
        concluir();
        this.avisos.erro('Não foi possível salvar', erro);
      },
    });
  }

  private menosMovimento(): boolean {
    return !!this.documento.defaultView?.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
  }

  private cores() {
    this.tema.escuro();
    return {
      ok: corDoToken(this.documento, '--ok', '#5fd3a6'),
      texto: corDoToken(this.documento, '--p-text-muted-color', '#a3b2ab'),
      grade: corDoToken(this.documento, '--grade', '#45534d'),
    };
  }
}
