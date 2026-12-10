import { ChangeDetectionStrategy, Component, computed, effect, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import {
  ChartLine,
  ChartPie,
  CircleUser,
  House,
  IconNode,
  List,
  LogOut,
  Moon,
  Plus,
  Sun,
  Tags,
  Target,
  Upload,
  Wallet,
} from 'lucide';
import { Button } from 'primeng/button';
import { Tooltip } from 'primeng/tooltip';
import { filter } from 'rxjs';
import { Sessao } from '../core/auth/sessao';
import { Tema } from '../core/config/tema';
import { AvisoDeConfirmacao } from '../features/autenticacao/components/aviso-de-confirmacao/aviso-de-confirmacao';
import { ImportarExtrato } from '../features/importar/components/importar-extrato/importar-extrato';
import { ImportacaoDeExtrato } from '../features/importar/state/importacao-de-extrato';
import { SinoDeAlertas } from '../features/orcamento/components/sino-de-alertas/sino-de-alertas';
import { AlertasDoOrcamento } from '../features/orcamento/state/alertas-do-orcamento';
import { Icone } from '../shared/components/icone/icone';

interface ItemDoMenu {
  rota: string;
  rotulo: string;
  icone: IconNode;
}

const MENU: ItemDoMenu[] = [
  { rota: '/', rotulo: 'Início', icone: House },
  { rota: '/lancamentos', rotulo: 'Lançamentos', icone: List },
  { rota: '/orcamento', rotulo: 'Orçamento', icone: ChartPie },
  { rota: '/metas', rotulo: 'Metas', icone: Target },
  { rota: '/categorias', rotulo: 'Categorias', icone: Tags },
  { rota: '/contas', rotulo: 'Contas', icone: Wallet },
];

@Component({
  selector: 'app-casca',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    AvisoDeConfirmacao,
    Button,
    Tooltip,
    Icone,
    ImportarExtrato,
    SinoDeAlertas,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './casca.html',
  styleUrl: './casca.scss',
  host: { '(document:keydown)': 'atalho($event)' },
})
export class Casca {
  private readonly sessao = inject(Sessao);
  private readonly router = inject(Router);
  protected readonly tema = inject(Tema);
  protected readonly importacao = inject(ImportacaoDeExtrato);
  protected readonly icones = { ChartLine, CircleUser, LogOut, Moon, Plus, Sun, Target, Upload };
  protected readonly menu = MENU;
  protected readonly menuDoCelular: ItemDoMenu[] = [
    MENU[0],
    MENU[1],
    { rota: '/lancar', rotulo: 'Lançar', icone: Plus },
    MENU[2],
    MENU[5],
  ];
  protected readonly nomeDoUsuario = computed(() => this.sessao.usuario()?.nome ?? '');

  constructor() {
    const alertas = inject(AlertasDoOrcamento);
    this.router.events
      .pipe(
        filter((evento) => evento instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe(() => alertas.recarregar());
    effect(() => {
      if (this.importacao.concluidas()) {
        alertas.recarregar();
      }
    });
  }

  protected sair(): void {
    this.sessao.sair();
  }

  protected atalho(evento: KeyboardEvent): void {
    const tecla = evento.key.toLowerCase();
    if ((tecla !== 'n' && tecla !== 'i') || evento.ctrlKey || evento.metaKey || evento.altKey) {
      return;
    }
    const alvo = evento.target;
    if (
      alvo instanceof Element &&
      alvo.closest('input, textarea, select, [contenteditable="true"], [role="dialog"]')
    ) {
      return;
    }
    evento.preventDefault();
    if (tecla === 'i') {
      this.importacao.abrir();
    } else {
      void this.router.navigateByUrl('/lancar');
    }
  }
}
