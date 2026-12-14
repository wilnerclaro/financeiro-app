import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DocumentoLegal } from '../../components/documento-legal/documento-legal';
import { RESPONSAVEL } from '../../responsavel';

@Component({
  selector: 'app-privacidade',
  imports: [RouterLink, DocumentoLegal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './privacidade.html',
})
export class Privacidade {
  protected readonly responsavel = RESPONSAVEL;
}
