import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MailWarning } from 'lucide';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { finalize } from 'rxjs';
import { AutenticacaoApi } from '../../../../core/auth/autenticacao-api';
import { Sessao } from '../../../../core/auth/sessao';
import { mensagemDoErro } from '../../../../core/error-handling/erro-api';
import { Icone } from '../../../../shared/components/icone/icone';

type Reenvio = 'parado' | 'enviando' | 'enviado';

@Component({
  selector: 'app-aviso-de-confirmacao',
  imports: [Button, Icone, Message],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './aviso-de-confirmacao.html',
  styleUrl: './aviso-de-confirmacao.scss',
})
export class AvisoDeConfirmacao {
  private readonly api = inject(AutenticacaoApi);
  private readonly destroyRef = inject(DestroyRef);
  private readonly sessao = inject(Sessao);
  protected readonly icone = MailWarning;

  protected readonly email = computed(() => {
    const usuario = this.sessao.usuario();
    return usuario && !usuario.emailConfirmado ? usuario.email : null;
  });
  protected readonly reenvio = signal<Reenvio>('parado');
  protected readonly erro = signal<string | null>(null);

  protected reenviar(): void {
    if (this.reenvio() === 'enviando') {
      return;
    }
    this.reenvio.set('enviando');
    this.erro.set(null);
    this.api
      .reenviarConfirmacao()
      .pipe(
        finalize(() => this.reenvio.update((atual) => (atual === 'enviando' ? 'parado' : atual))),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => this.reenvio.set('enviado'),
        error: (erro: unknown) => this.erro.set(mensagemDoErro(erro)),
      });
  }
}
