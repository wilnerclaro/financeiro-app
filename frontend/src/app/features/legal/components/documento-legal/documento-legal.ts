import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ArrowLeft, ChartLine, Moon, Sun } from 'lucide';
import { Button } from 'primeng/button';
import { Tema } from '../../../../core/config/tema';
import { Icone } from '../../../../shared/components/icone/icone';
import { DOCUMENTOS_ATUALIZADOS_EM, RESPONSAVEL } from '../../responsavel';

@Component({
  selector: 'app-documento-legal',
  imports: [RouterLink, Button, Icone],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './documento-legal.html',
  styleUrl: './documento-legal.scss',
})
export class DocumentoLegal {
  protected readonly tema = inject(Tema);
  protected readonly icones = { ArrowLeft, ChartLine, Moon, Sun };
  protected readonly atualizadoEm = DOCUMENTOS_ATUALIZADOS_EM;
  protected readonly responsavel = RESPONSAVEL;

  readonly titulo = input.required<string>();
  readonly resumo = input.required<string>();
}
