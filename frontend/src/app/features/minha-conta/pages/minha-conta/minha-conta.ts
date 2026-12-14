import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CircleAlert, Download, FileText, ShieldCheck, Trash2 } from 'lucide';
import { Button } from 'primeng/button';
import { Dialog } from 'primeng/dialog';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { finalize } from 'rxjs';
import { Sessao } from '../../../../core/auth/sessao';
import { mensagemDoErro } from '../../../../core/error-handling/erro-api';
import { MinhaContaApi } from '../../../../shared/api/minha-conta-api';
import { Icone } from '../../../../shared/components/icone/icone';
import { Avisos } from '../../../../shared/util/avisos';

@Component({
  selector: 'app-minha-conta',
  imports: [FormsModule, RouterLink, Button, Dialog, Icone, InputText, Message],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './minha-conta.html',
  styleUrl: './minha-conta.scss',
})
export class MinhaConta {
  private readonly api = inject(MinhaContaApi);
  private readonly sessao = inject(Sessao);
  private readonly avisos = inject(Avisos);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly icones = { CircleAlert, Download, FileText, ShieldCheck, Trash2 };

  protected readonly usuario = this.sessao.usuario;
  protected readonly baixando = signal(false);
  protected readonly dialogoAberto = signal(false);
  protected readonly emailDigitado = signal('');
  protected readonly excluindo = signal(false);
  protected readonly erroAoExcluir = signal<string | null>(null);
  protected readonly emailConfere = computed(
    () => this.emailDigitado().trim().toLowerCase() === (this.usuario()?.email ?? '').toLowerCase(),
  );

  protected baixarDados(): void {
    this.baixando.set(true);
    this.api
      .baixarDados()
      .pipe(
        finalize(() => this.baixando.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: (arquivo) => {
          salvarArquivo(arquivo, `meus-dados-financeiro-${hojeLocal()}.json`);
          this.avisos.sucesso('Arquivo pronto', 'Seus dados foram baixados.');
        },
        error: (erro: unknown) => this.avisos.erro('Não foi possível baixar seus dados', erro),
      });
  }

  protected abrirExclusao(): void {
    this.emailDigitado.set('');
    this.erroAoExcluir.set(null);
    this.dialogoAberto.set(true);
  }

  protected fecharExclusao(): void {
    if (!this.excluindo()) {
      this.dialogoAberto.set(false);
    }
  }

  protected excluir(): void {
    if (!this.emailConfere() || this.excluindo()) {
      return;
    }
    this.excluindo.set(true);
    this.erroAoExcluir.set(null);
    this.api
      .excluir(this.emailDigitado().trim())
      .pipe(
        finalize(() => this.excluindo.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => this.sessao.encerrarContaExcluida(),
        error: (erro: unknown) => this.erroAoExcluir.set(mensagemDoErro(erro)),
      });
  }
}

function salvarArquivo(arquivo: Blob, nome: string): void {
  const url = URL.createObjectURL(arquivo);
  const link = document.createElement('a');
  link.href = url;
  link.download = nome;
  link.click();
  URL.revokeObjectURL(url);
}

function hojeLocal(): string {
  const hoje = new Date();
  const mes = String(hoje.getMonth() + 1).padStart(2, '0');
  const dia = String(hoje.getDate()).padStart(2, '0');
  return `${hoje.getFullYear()}-${mes}-${dia}`;
}
