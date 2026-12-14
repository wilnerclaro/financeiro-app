import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';
import { DocumentoLegal } from '../../components/documento-legal/documento-legal';
import { RESPONSAVEL } from '../../responsavel';

@Component({
  selector: 'app-termos',
  imports: [RouterLink, DocumentoLegal],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './termos.html',
})
export class Termos {
  protected readonly responsavel = RESPONSAVEL;
}
