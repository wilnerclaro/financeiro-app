import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ArrowRight, ChartLine, CircleAlert, MailCheck, Moon, ShieldCheck, Sun } from 'lucide';
import { Button } from 'primeng/button';
import { InputText } from 'primeng/inputtext';
import { Message } from 'primeng/message';
import { finalize } from 'rxjs';
import { AutenticacaoApi } from '../../../../core/auth/autenticacao-api';
import { Tema } from '../../../../core/config/tema';
import { mensagemDoErro } from '../../../../core/error-handling/erro-api';
import { Icone } from '../../../../shared/components/icone/icone';
import { PainelAcesso } from '../../components/painel-acesso/painel-acesso';

@Component({
  selector: 'app-esqueci-senha',
  imports: [ReactiveFormsModule, RouterLink, Button, Icone, InputText, Message, PainelAcesso],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './esqueci-senha.html',
  styleUrl: '../acesso/acesso.scss',
})
export class EsqueciSenha {
  private readonly api = inject(AutenticacaoApi);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly tema = inject(Tema);
  protected readonly icones = {
    ArrowRight,
    ChartLine,
    CircleAlert,
    MailCheck,
    Moon,
    ShieldCheck,
    Sun,
  };

  protected readonly enviando = signal(false);
  protected readonly emailEnviado = signal<string | null>(null);
  protected readonly erro = signal<string | null>(null);

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
  });

  protected enviar(): void {
    if (this.enviando()) {
      return;
    }
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    const email = this.formulario.getRawValue().email.trim();
    this.enviando.set(true);
    this.erro.set(null);
    this.api
      .esqueciSenha(email)
      .pipe(
        finalize(() => this.enviando.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () => this.emailEnviado.set(email),
        error: (erro: unknown) => this.erro.set(mensagemDoErro(erro)),
      });
  }

  protected pedirDeNovo(): void {
    this.emailEnviado.set(null);
  }

  protected mensagemDoEmail(): string | null {
    const controle = this.formulario.controls.email;
    if (!controle.invalid || !controle.touched) {
      return null;
    }
    return controle.hasError('required') ? 'Informe seu e-mail.' : 'Informe um e-mail válido.';
  }
}
