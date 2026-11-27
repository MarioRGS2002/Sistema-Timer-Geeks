package geeks.model;

import java.math.BigDecimal;

/** Linha 'Clube Geeks' da tabela plano_clube: id e mensalidade atual. */
public record PlanoClube(int idPlano, BigDecimal mensalidade) {
}
