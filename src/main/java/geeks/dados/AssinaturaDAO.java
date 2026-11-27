package geeks.dados;

import geeks.model.SituacaoAssinatura;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Optional;

/** Assinaturas do Clube Geeks. Nada é apagado: cancelar = situacao 'CANCELADA'. */
public class AssinaturaDAO {

    /** Assinatura ativa que vence (ou venceu) em {@code fim}. */
    public record Vencimento(int idCliente, LocalDate fim) {
    }

    /** Todos os clientes em dia no dia informado (uma consulta). */
    public java.util.Set<Integer> emDiaEm(Connection c, LocalDate dia) throws SQLException {
        java.util.Set<Integer> s = new java.util.HashSet<>();
        try (PreparedStatement ps = Sql.preparar(c, "SELECT id_cliente FROM assinatura_clube "
                + "WHERE situacao = " + SituacaoAssinatura.ATIVA.sql() + " AND data_fim >= ?", dia);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                s.add(rs.getInt(1));
            }
        }
        return s;
    }

    /** Cliente em dia: assinatura ATIVA com data_fim >= hoje. */
    public boolean emDia(Connection c, int idCliente, LocalDate hoje) throws SQLException {
        try (PreparedStatement ps = Sql.preparar(c, "SELECT 1 FROM assinatura_clube "
                + "WHERE id_cliente = ? AND situacao = " + SituacaoAssinatura.ATIVA.sql() + " AND data_fim >= ?", idCliente, hoje);
             ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }

    /** Assinatura ATIVA do cliente (em dia ou não), travada para atualização. */
    public Optional<Integer> ativaParaAtualizar(Connection c, int idCliente) throws SQLException {
        try (PreparedStatement ps = Sql.preparar(c, "SELECT id_assinatura FROM assinatura_clube "
                + "WHERE id_cliente = ? AND situacao = " + SituacaoAssinatura.ATIVA.sql() + " FOR UPDATE", idCliente);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(rs.getInt(1)) : Optional.empty();
        }
    }

    /** Nova assinatura de 1 mês: de hoje até hoje + 1 mês - 1 dia. */
    public int criar(Connection c, int idPlano, int idCliente, LocalDate hoje) throws SQLException {
        return Sql.inserir(c, "INSERT INTO assinatura_clube (data_inicio, data_fim, situacao, id_plano, id_cliente) "
                + "VALUES (?, ? + INTERVAL 1 MONTH - INTERVAL 1 DAY, " + SituacaoAssinatura.ATIVA.sql() + ", ?, ?)", hoje, hoje, idPlano, idCliente);
    }

    /** Renova 1 mês: a partir de data_fim + 1 dia se em dia, ou de hoje se vencida. */
    public int renovar(Connection c, int idAssinatura, LocalDate hoje) throws SQLException {
        return Sql.atualizar(c, "UPDATE assinatura_clube "
                + "SET data_fim = DATE_ADD(GREATEST(data_fim + INTERVAL 1 DAY, ?), INTERVAL 1 MONTH) - INTERVAL 1 DAY "
                + "WHERE id_assinatura = ? AND situacao = " + SituacaoAssinatura.ATIVA.sql(), hoje, idAssinatura);
    }

    public int cancelar(Connection c, int idCliente) throws SQLException {
        return Sql.atualizar(c, "UPDATE assinatura_clube SET situacao = " + SituacaoAssinatura.CANCELADA.sql() + " "
                + "WHERE id_cliente = ? AND situacao = " + SituacaoAssinatura.ATIVA.sql(), idCliente);
    }

    /**
     * Assinaturas ATIVAS cujo último dia está em [de, ate] (vencendo logo ou vencidas há pouco):
     * as que vencem primeiro primeiro.
     */
    public java.util.List<Vencimento> vencendo(Connection c, LocalDate de, LocalDate ate) throws SQLException {
        java.util.List<Vencimento> l = new java.util.ArrayList<>();
        try (java.sql.PreparedStatement ps = Sql.preparar(c, "SELECT a.id_cliente, a.data_fim FROM assinatura_clube AS a "
                + "INNER JOIN cliente AS c ON c.id_cliente = a.id_cliente "
                + "WHERE a.situacao = " + SituacaoAssinatura.ATIVA.sql() + " AND c.ativo = 1 AND a.data_fim >= ? AND a.data_fim <= ? "
                + "ORDER BY a.data_fim, c.nome", de, ate); java.sql.ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                l.add(new Vencimento(rs.getInt(1), Sql.data(rs, "data_fim")));
            }
        }
        return l;
    }

    /** Último dia da assinatura ATIVA do cliente (null se não tiver). */
    public LocalDate fimDaAtiva(Connection c, int idCliente) throws SQLException {
        try (java.sql.PreparedStatement ps = Sql.preparar(c, "SELECT MAX(a.data_fim) AS fim FROM assinatura_clube AS a "
                + "WHERE a.id_cliente = ? AND a.situacao = " + SituacaoAssinatura.ATIVA.sql(), idCliente); java.sql.ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Sql.data(rs, "fim") : null;
        }
    }

    /** Último dia da assinatura (usado pelos testes do Clube para conferir a renovação). */
    public LocalDate dataFim(Connection c, int idAssinatura) throws SQLException {
        try (PreparedStatement ps = Sql.preparar(c, "SELECT data_fim FROM assinatura_clube WHERE id_assinatura = ?",
                idAssinatura); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Sql.data(rs, "data_fim") : null;
        }
    }
}
