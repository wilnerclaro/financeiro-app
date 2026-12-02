import { NgTemplateOutlet } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ChevronDown, Search } from 'lucide';
import { IconField } from 'primeng/iconfield';
import { InputIcon } from 'primeng/inputicon';
import { InputNumber } from 'primeng/inputnumber';
import { InputText } from 'primeng/inputtext';
import { SelectButton } from 'primeng/selectbutton';
import { ToggleSwitch } from 'primeng/toggleswitch';
import { TipoCategoria } from '../../api/api.models';
import { Icone } from '../icone/icone';
import { brl } from '../../util/formatacao';
import { LinhaDoPrevisto, totalDoPrevisto } from './linhas-do-previsto';
import { normalizarBusca } from '../../util/texto';

export interface BlocoDoPrevisto {
  titulo: string;
  tipo: TipoCategoria;
  linhas: LinhaDoPrevisto[];
}

export interface EdicaoDoPrevisto {
  id: string;
  valor: number | null;
}

interface GrupoDoPrevisto {
  raiz: LinhaDoPrevisto;
  filhos: LinhaDoPrevisto[];
}

function agrupar(linhas: LinhaDoPrevisto[]): GrupoDoPrevisto[] {
  const grupos: GrupoDoPrevisto[] = [];
  for (const linha of linhas) {
    if (linha.raiz || !grupos.length) {
      grupos.push({ raiz: linha, filhos: [] });
    } else {
      grupos[grupos.length - 1].filhos.push(linha);
    }
  }
  return grupos;
}

function filtrar(
  grupos: GrupoDoPrevisto[],
  mantem: (linha: LinhaDoPrevisto) => boolean,
  mantemGrupo: (linha: LinhaDoPrevisto) => boolean,
): GrupoDoPrevisto[] {
  return grupos
    .map((grupo) =>
      grupo.filhos.length && mantemGrupo(grupo.raiz)
        ? grupo
        : { ...grupo, filhos: grupo.filhos.filter(mantem) },
    )
    .filter(
      (grupo) => grupo.filhos.length > 0 || (!grupo.raiz.filhos.length && mantem(grupo.raiz)),
    );
}

@Component({
  selector: 'app-previsto-por-grupo',
  imports: [
    FormsModule,
    NgTemplateOutlet,
    IconField,
    InputIcon,
    InputNumber,
    InputText,
    SelectButton,
    ToggleSwitch,
    Icone,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '[class.sem-realizado]': '!comRealizado()' },
  templateUrl: './previsto-por-grupo.html',
  styleUrl: './previsto-por-grupo.scss',
})
export class PrevistoPorGrupo {
  private readonly elemento = inject<ElementRef<HTMLElement>>(ElementRef);

  readonly blocos = input.required<BlocoDoPrevisto[]>();
  readonly editados = input<ReadonlyMap<string, number>>(new Map());
  readonly desabilitado = input(false);
  readonly comRealizado = input(true);
  readonly editar = output<EdicaoDoPrevisto>();

  protected readonly icones = { ChevronDown, Search };
  protected readonly brl = brl;
  private readonly tipoEscolhido = signal<TipoCategoria | null>(null);
  protected readonly busca = signal('');
  protected readonly soComValor = signal(false);
  protected readonly abertos = signal<ReadonlySet<string>>(new Set());

  protected readonly tipo = computed(
    () => this.tipoEscolhido() ?? this.blocos()[0]?.tipo ?? 'RECEITA',
  );
  protected readonly opcoesDeTipo = computed(() =>
    this.blocos().map((b) => ({
      label: b.titulo,
      value: b.tipo,
      total: totalDoPrevisto(b.linhas, this.editados()),
    })),
  );
  private readonly termo = computed(() => normalizarBusca(this.busca()));
  protected readonly buscando = computed(() => !!this.termo());
  protected readonly filtrando = computed(() => this.buscando() || this.soComValor());
  protected readonly bloco = computed(() => this.blocos().find((b) => b.tipo === this.tipo()));
  private readonly todosOsGrupos = computed(() => agrupar(this.bloco()?.linhas ?? []));
  protected readonly grupos = computed(() => {
    const termo = this.termo();
    const encontra = (linha: LinhaDoPrevisto) => normalizarBusca(linha.nome).includes(termo);
    const comValor = (linha: LinhaDoPrevisto) =>
      this.valor(linha) > 0 || this.editados().has(linha.id);
    let grupos = this.todosOsGrupos();
    if (termo) {
      grupos = filtrar(grupos, encontra, encontra);
    }
    if (this.soComValor()) {
      grupos = filtrar(grupos, comValor, () => false);
    }
    return grupos;
  });
  protected readonly gruposComFilhos = computed(() => this.grupos().filter((g) => g.filhos.length));
  protected readonly todosAbertos = computed(
    () =>
      this.gruposComFilhos().length > 0 &&
      this.gruposComFilhos().every((g) => this.abertos().has(g.raiz.id)),
  );
  protected readonly preenchimento = computed(() => {
    const categorias = this.todosOsGrupos().flatMap((g) => (g.filhos.length ? g.filhos : [g.raiz]));
    return {
      comValor: categorias.filter((l) => this.valor(l) > 0).length,
      total: categorias.length,
    };
  });
  protected readonly resultadoNoOutroTipo = computed(() => {
    if (!this.buscando()) {
      return null;
    }
    const outro = this.blocos().find((b) => b.tipo !== this.tipo());
    const quantidade =
      outro?.linhas.filter((l) => normalizarBusca(l.nome).includes(this.termo())).length ?? 0;
    return outro && quantidade ? { titulo: outro.titulo, tipo: outro.tipo, quantidade } : null;
  });

  protected aberto(grupo: GrupoDoPrevisto): boolean {
    return this.filtrando() || this.abertos().has(grupo.raiz.id);
  }

  protected alternar(grupo: GrupoDoPrevisto): void {
    if (this.filtrando()) {
      return;
    }
    this.abertos.update((abertos) => {
      const proximos = new Set(abertos);
      if (!proximos.delete(grupo.raiz.id)) {
        proximos.add(grupo.raiz.id);
      }
      return proximos;
    });
  }

  protected alternarTodos(): void {
    const ids = this.gruposComFilhos().map((g) => g.raiz.id);
    const abrir = !this.todosAbertos();
    this.abertos.update((abertos) => {
      const proximos = new Set(abertos);
      ids.forEach((id) => (abrir ? proximos.add(id) : proximos.delete(id)));
      return proximos;
    });
  }

  protected trocarTipo(tipo: TipoCategoria): void {
    this.tipoEscolhido.set(tipo);
  }

  protected valor(linha: LinhaDoPrevisto): number {
    return this.editados().get(linha.id) ?? linha.previsto;
  }

  protected alterado(linha: LinhaDoPrevisto): boolean {
    const editado = this.editados().get(linha.id);
    return editado !== undefined && editado !== linha.previsto;
  }

  protected resumoDo(grupo: GrupoDoPrevisto): {
    total: number;
    quantidade: number;
    comValor: number;
  } {
    const completo = this.todosOsGrupos().find((g) => g.raiz.id === grupo.raiz.id) ?? grupo;
    return {
      total: totalDoPrevisto([completo.raiz, ...completo.filhos], this.editados()),
      quantidade: completo.filhos.length,
      comValor: completo.filhos.filter((l) => this.valor(l) > 0).length,
    };
  }

  protected selecionarValor(evento: Event): void {
    if (evento.target instanceof HTMLInputElement) evento.target.select();
  }

  protected irParaOProximo(evento: Event): void {
    const campos = Array.from(
      this.elemento.nativeElement.querySelectorAll<HTMLInputElement>('input.campo-previsto'),
    );
    const proximo = campos[campos.indexOf(evento.target as HTMLInputElement) + 1];
    if (proximo) {
      evento.preventDefault();
      proximo.focus();
      proximo.select();
    }
  }
}
