package br.com.financeiro.api.minhaconta.mapper;

import br.com.financeiro.api.categoria.entity.Categoria;
import br.com.financeiro.api.conta.entity.Conta;
import br.com.financeiro.api.lancamentofinanceiro.entity.LancamentoFinanceiro;
import br.com.financeiro.api.meta.entity.Meta;
import br.com.financeiro.api.meta.entity.MovimentoMeta;
import br.com.financeiro.api.minhaconta.dto.CategoriaExportada;
import br.com.financeiro.api.minhaconta.dto.ContaExportada;
import br.com.financeiro.api.minhaconta.dto.LancamentoExportado;
import br.com.financeiro.api.minhaconta.dto.MetaExportada;
import br.com.financeiro.api.minhaconta.dto.MovimentoDeMetaExportado;
import br.com.financeiro.api.minhaconta.dto.PrevistoExportado;
import br.com.financeiro.api.minhaconta.dto.TransferenciaExportada;
import br.com.financeiro.api.orcamento.entity.OrcamentoMensal;
import br.com.financeiro.api.transferencia.entity.Transferencia;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface MeusDadosMapper {

  @Mapping(target = "contaPagamentoId", source = "contaPagamento.id")
  ContaExportada paraConta(Conta conta);

  List<ContaExportada> paraContas(List<Conta> contas);

  @Mapping(target = "categoriaPaiId", source = "categoriaPai.id")
  CategoriaExportada paraCategoria(Categoria categoria);

  List<CategoriaExportada> paraCategorias(List<Categoria> categorias);

  @Mapping(target = "contaId", source = "conta.id")
  @Mapping(target = "categoriaId", source = "categoria.id")
  LancamentoExportado paraLancamento(LancamentoFinanceiro lancamento);

  List<LancamentoExportado> paraLancamentos(List<LancamentoFinanceiro> lancamentos);

  @Mapping(target = "contaOrigemId", source = "contaOrigem.id")
  @Mapping(target = "contaDestinoId", source = "contaDestino.id")
  TransferenciaExportada paraTransferencia(Transferencia transferencia);

  List<TransferenciaExportada> paraTransferencias(List<Transferencia> transferencias);

  @Mapping(target = "categoriaId", source = "categoria.id")
  PrevistoExportado paraPrevisto(OrcamentoMensal previsto);

  List<PrevistoExportado> paraPrevistos(List<OrcamentoMensal> previstos);

  MetaExportada paraMeta(Meta meta);

  List<MetaExportada> paraMetas(List<Meta> metas);

  @Mapping(target = "metaId", source = "meta.id")
  MovimentoDeMetaExportado paraMovimento(MovimentoMeta movimento);

  List<MovimentoDeMetaExportado> paraMovimentos(List<MovimentoMeta> movimentos);
}
