import { HttpErrorResponse } from '@angular/common/http';
import { Location } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ArrowRight, ChartLine, Check, Circle, CircleAlert, Moon, ShieldCheck, Sun } from 'lucide';
import { Button } from 'primeng/button';
import { Message } from 'primeng/message';
import { Password } from 'primeng/password';
import { finalize } from 'rxjs';
import { AutenticacaoApi } from '../../../../core/auth/autenticacao-api';
import { Tema } from '../../../../core/config/tema';
import { ApiErrorResponse, mensagemDoErro } from '../../../../core/error-handling/erro-api';
import { Icone } from '../../../../shared/components/icone/icone';
import { PainelAcesso } from '../../components/painel-acesso/painel-acesso';

type ErroDeRedefinicao = { tipo: 'link'; texto: string } | { tipo: 'mensagem'; texto: string };

const SENHA_COM_LETRA_E_NUMERO = /^(?=.*\p{L})(?=.*\d).*$/u;
const PREFIXO_DO_TOKEN = 'token=';

export function tokenDoFragmento(fragmento: string | null): string | null {
  if (!fragmento?.startsWith(PREFIXO_DO_TOKEN)) {
    return null;
  }
  return fragmento.slice(PREFIXO_DO_TOKEN.length) || null;
}

@Component({
  selector: 'app-redefinir-senha',
  imports: [ReactiveFormsModule, RouterLink, Button, Icone, Message, PainelAcesso, Password],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './redefinir-senha.html',
  styleUrl: '../acesso/acesso.scss',
})
export class RedefinirSenha {
  private readonly api = inject(AutenticacaoApi);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly tema = inject(Tema);
  protected readonly icones = {
    ArrowRight,
    ChartLine,
    Check,
    Circle,
    CircleAlert,
    Moon,
    ShieldCheck,
    Sun,
  };

  protected readonly token = tokenDoFragmento(inject(ActivatedRoute).snapshot.fragment);
  protected readonly enviando = signal(false);
  protected readonly erro = signal<ErroDeRedefinicao | null>(null);
  protected readonly erroDaSenha = signal<string | null>(null);

  protected readonly formulario = inject(NonNullableFormBuilder).group({
    senha: [
      '',
      [Validators.required, Validators.minLength(8), Validators.pattern(SENHA_COM_LETRA_E_NUMERO)],
    ],
  });

  private readonly senha = toSignal(this.formulario.controls.senha.valueChanges, {
    initialValue: '',
  });
  protected readonly regras = computed(() => [
    { texto: '8 caracteres ou mais', ok: this.senha().length >= 8 },
    { texto: 'Uma letra', ok: /\p{L}/u.test(this.senha()) },
    { texto: 'Um número', ok: /\d/.test(this.senha()) },
  ]);

  constructor() {
    if (this.token) {
      inject(Location).replaceState('/redefinir-senha');
    }
    this.formulario.valueChanges
      .pipe(takeUntilDestroyed())
      .subscribe(() => this.erroDaSenha.set(null));
  }

  protected enviar(): void {
    if (this.enviando() || !this.token) {
      return;
    }
    if (this.formulario.invalid) {
      this.formulario.markAllAsTouched();
      return;
    }
    this.enviando.set(true);
    this.erro.set(null);
    this.api
      .redefinirSenha(this.token, this.formulario.getRawValue().senha)
      .pipe(
        finalize(() => this.enviando.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe({
        next: () =>
          void this.router.navigate(['/login'], { queryParams: { senhaAlterada: 'sim' } }),
        error: (erro: unknown) => this.mostrarErro(erro),
      });
  }

  protected mensagemDaSenha(): string | null {
    const doServidor = this.erroDaSenha();
    if (doServidor) {
      return doServidor;
    }
    const controle = this.formulario.controls.senha;
    if (!controle.invalid || !controle.touched) {
      return null;
    }
    return controle.hasError('required')
      ? 'Crie uma senha.'
      : 'A senha precisa seguir as regras abaixo.';
  }

  private mostrarErro(erro: unknown): void {
    const corpo =
      erro instanceof HttpErrorResponse ? (erro.error as Partial<ApiErrorResponse>) : null;
    const daSenha = corpo?.fieldErrors?.find((campo) => campo.field === 'senha');
    if (daSenha) {
      this.erroDaSenha.set(daSenha.message);
      return;
    }
    const texto = mensagemDoErro(erro);
    const linkRecusado = erro instanceof HttpErrorResponse && erro.status === 400;
    this.erro.set({ tipo: linkRecusado ? 'link' : 'mensagem', texto });
  }
}
