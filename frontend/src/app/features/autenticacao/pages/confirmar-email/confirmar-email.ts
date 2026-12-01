import { Location } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ChartLine, CircleAlert, CircleCheck, Moon, ShieldCheck, Sun } from 'lucide';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { AutenticacaoApi } from '../../../../core/auth/autenticacao-api';
import { Sessao } from '../../../../core/auth/sessao';
import { tokenDoFragmento } from '../../../../core/auth/token-do-fragmento';
import { Tema } from '../../../../core/config/tema';
import { mensagemDoErro } from '../../../../core/error-handling/erro-api';
import { Icone } from '../../../../shared/components/icone/icone';
import { PainelAcesso } from '../../components/painel-acesso/painel-acesso';

type EstadoDaConfirmacao = 'semLink' | 'confirmando' | 'confirmado' | 'recusado';

@Component({
  selector: 'app-confirmar-email',
  imports: [RouterLink, Button, Icone, Message, PainelAcesso],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './confirmar-email.html',
  styleUrl: '../acesso/acesso.scss',
})
export class ConfirmarEmail {
  private readonly sessao = inject(Sessao);
  protected readonly tema = inject(Tema);
  protected readonly icones = {
    ChartLine,
    CircleAlert,
    CircleCheck,
    Moon,
    ShieldCheck,
    Sun,
  };

  protected readonly estado = signal<EstadoDaConfirmacao>('semLink');
  protected readonly motivoDaRecusa = signal('');

  constructor() {
    const token = tokenDoFragmento(inject(ActivatedRoute).snapshot.fragment);
    if (!token) {
      return;
    }
    inject(Location).replaceState('/confirmar-email');
    this.estado.set('confirmando');
    inject(AutenticacaoApi)
      .confirmarEmail(token)
      .pipe(takeUntilDestroyed())
      .subscribe({
        next: () => {
          this.sessao.marcarEmailConfirmado();
          this.estado.set('confirmado');
        },
        error: (erro: unknown) => {
          this.motivoDaRecusa.set(mensagemDoErro(erro));
          this.estado.set('recusado');
        },
      });
  }
}
