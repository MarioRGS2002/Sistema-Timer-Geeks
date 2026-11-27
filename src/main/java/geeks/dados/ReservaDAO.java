package geeks.dados;

import geeks.model.StatusReserva;
import geeks.model.RegraNegocioException;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/** Reservas (sempre em tempo FECHADO). Cancelar = status 'CANCELADA'. */
public class ReservaDAO {

    public static final class Linha {
        public int idReserva;
        public int idCliente;
        public int idEquipamento;
        public LocalDateTime inicio;
        public LocalDateTime fim;
    }

    /**
     * Quantas reservas ativas do equipamento conflitam com [inicio, fim), considerando a janela
     * de folga J. Deve ser precedido de EquipamentoDAO.travar (SELECT ... FOR UPDATE).
     * {@code idIgnorar} = a própria reserva numa alteração (0 para nenhuma).
     */
    public long conflitos(Connection c, int idEquipamento, int idIgnorar, LocalDateTime inicio, LocalDateTime fim,
                          int janelaMinutos) throws SQLException {
        return Sql.contar(c, "SELECT COUNT(*) FROM reserva "
                        + "WHERE id_equipamento = ? AND id_reserva <> ? "
                        + "AND status_reserva IN " + StatusReserva.ATIVAS_SQL + " "
                        + "AND inicio_previsto < ? AND fim_previsto > ?",
                idEquipamento, idIgnorar, fim.plusMinutes(janelaMinutos), inicio.minusMinutes(janelaMinutos));
    }

    public int inserir(Connection c, LocalDateTime inicio, LocalDateTime fim, BigDecimal valorPrevisto,
                       BigDecimal percentualEntrada, BigDecimal valorEntrada, int idCliente, int idEquipamento) throws SQLException {
        return Sql.inserir(c, "INSERT INTO reserva (inicio_previsto, fim_previsto, status_reserva, valor_previsto, "
                        + "percentual_entrada_minima, valor_entrada_minima, id_cliente, id_equipamento) "
                        + "VALUES (?, ?, " + StatusReserva.PENDENTE_ENTRADA.sql() + ", ?, ?, ?, ?, ?)",
                inicio, fim, valorPrevisto, percentualEntrada, valorEntrada, idCliente, idEquipamento);
    }

    public Linha travar(Connection c, int idReserva) throws SQLException {
        List<Linha> l = listar(c, "SELECT r.id_reserva, r.id_cliente, r.id_equipamento, r.inicio_previsto, r.fim_previsto "
                + "FROM reserva AS r WHERE r.id_reserva = ? AND r.status_reserva IN " + StatusReserva.ATIVAS_SQL + " "
                + "FOR UPDATE", idReserva);
        if (l.isEmpty()) {
            throw new RegraNegocioException("Essa reserva não está mais ativa.");
        }
        return l.get(0);
    }

    public void alterarHorario(Connection c, int idReserva, LocalDateTime inicio, LocalDateTime fim) throws SQLException {
        Sql.atualizar(c, "UPDATE reserva SET inicio_previsto = ?, fim_previsto = ? WHERE id_reserva = ?",
                inicio, fim, idReserva);
    }

    public int cancelar(Connection c, int idReserva) throws SQLException {
        return Sql.atualizar(c, "UPDATE reserva SET status_reserva = " + StatusReserva.CANCELADA.sql() + " "
                + "WHERE id_reserva = ? AND status_reserva IN " + StatusReserva.ATIVAS_SQL, idReserva);
    }

    /** Cliente não veio (migration V6). Só reserva ainda ativa e sem sessão. */
    public int marcarNaoCompareceu(Connection c, int idReserva) throws SQLException {
        return Sql.atualizar(c, "UPDATE reserva SET status_reserva = " + StatusReserva.NAO_COMPARECEU.sql() + " WHERE id_reserva = ? "
                + "AND status_reserva IN " + StatusReserva.ATIVAS_SQL + " AND id_sessao IS NULL", idReserva);
    }

    /**
     * Reservas que acabaram sem o cliente chegar (ativas, sem sessão, fim_previsto antes de {@code ate})
     * viram NAO_COMPARECEU. A entrada paga, se houver, fica com a loja. @return quantas mudaram
     */
    public int marcarVencidas(Connection c, LocalDateTime ate) throws SQLException {
        return Sql.atualizar(c, "UPDATE reserva SET status_reserva = " + StatusReserva.NAO_COMPARECEU.sql()
                + " WHERE status_reserva IN " + StatusReserva.ATIVAS_SQL + " AND id_sessao IS NULL AND fim_previsto < ?", ate);
    }

    /** Reservas ativas com início em [inicio, fim). */
    public List<Linha> ativasNoPeriodo(Connection c, LocalDateTime inicio, LocalDateTime fim) throws SQLException {
        return listar(c, "SELECT r.id_reserva, r.id_cliente, r.id_equipamento, r.inicio_previsto, r.fim_previsto "
                + "FROM reserva AS r WHERE r.status_reserva IN " + StatusReserva.ATIVAS_SQL + " "
                + "AND r.inicio_previsto >= ? AND r.inicio_previsto < ? ORDER BY r.inicio_previsto", inicio, fim);
    }

    public Set<LocalDate> diasComReserva(Connection c, LocalDate primeiroDia, LocalDate diaSeguinteAoUltimo) throws SQLException {
        Set<LocalDate> dias = new TreeSet<>();
        for (Linha l : ativasNoPeriodo(c, primeiroDia.atStartOfDay(), diaSeguinteAoUltimo.atStartOfDay())) {
            dias.add(l.inicio.toLocalDate());
        }
        return dias;
    }

    /**
     * Próxima reserva ativa (ainda sem sessão) do equipamento que ainda não terminou: inclui a que
     * já começou e cujo cliente ainda não chegou (senão outra pessoa ocuparia o horário reservado).
     */
    public Optional<Linha> proximaAtiva(Connection c, int idEquipamento, LocalDateTime agora) throws SQLException {
        return listar(c, "SELECT r.id_reserva, r.id_cliente, r.id_equipamento, r.inicio_previsto, r.fim_previsto "
                + "FROM reserva AS r WHERE r.id_equipamento = ? "
                + "AND r.status_reserva IN " + StatusReserva.ATIVAS_SQL + " "
                + "AND r.id_sessao IS NULL AND r.fim_previsto > ? "
                + "ORDER BY r.inicio_previsto LIMIT 1", idEquipamento, agora).stream().findFirst();
    }

    /**
     * Reserva ativa do cliente neste equipamento "para agora": começa em até J minutos ou já
     * começou e ainda não terminou. É ela que vira a sessão quando o cliente chega.
     */
    public Optional<Linha> doClienteParaAgora(Connection c, int idEquipamento, int idCliente, LocalDateTime agora,
                                              int janelaMinutos) throws SQLException {
        return listar(c, "SELECT r.id_reserva, r.id_cliente, r.id_equipamento, r.inicio_previsto, r.fim_previsto "
                + "FROM reserva AS r WHERE r.id_equipamento = ? AND r.id_cliente = ? "
                + "AND r.status_reserva IN " + StatusReserva.ATIVAS_SQL + " AND r.id_sessao IS NULL "
                + "AND r.inicio_previsto < ? AND r.fim_previsto > ? "
                + "ORDER BY r.inicio_previsto LIMIT 1 FOR UPDATE",
                idEquipamento, idCliente, agora.plusMinutes(janelaMinutos), agora).stream().findFirst();
    }

    /** A reserva virou sessão: liga as duas e marca a reserva como CONCLUIDA. */
    public void vincularSessao(Connection c, int idReserva, int idSessao) throws SQLException {
        Sql.atualizar(c, "UPDATE reserva SET id_sessao = ?, status_reserva = " + StatusReserva.CONCLUIDA.sql() + " WHERE id_reserva = ?",
                idSessao, idReserva);
    }

    /** Entrada paga: a reserva passa de PENDENTE_ENTRADA para CONFIRMADA. */
    public void confirmarEntrada(Connection c, int idReserva) throws SQLException {
        Sql.atualizar(c, "UPDATE reserva SET status_reserva = " + StatusReserva.CONFIRMADA.sql() + " WHERE id_reserva = ?", idReserva);
    }

    /** Total já pago de entrada na reserva que virou esta sessão (0 se não veio de reserva). */
    public BigDecimal entradaPagaDaSessao(Connection c, int idSessao) throws SQLException {
        try (PreparedStatement ps = Sql.preparar(c, "SELECT COALESCE(SUM(p.valor_pago), 0) FROM reserva AS r "
                + "INNER JOIN pagamento AS p ON p.id_reserva = r.id_reserva WHERE r.id_sessao = ?", idSessao);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getBigDecimal(1).setScale(2, java.math.RoundingMode.HALF_UP);
        }
    }


    private List<Linha> listar(Connection c, String sql, Object... params) throws SQLException {
        List<Linha> lista = new ArrayList<>();
        try (PreparedStatement ps = Sql.preparar(c, sql, params); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Linha l = new Linha();
                l.idReserva = rs.getInt("id_reserva");
                l.idCliente = rs.getInt("id_cliente");
                l.idEquipamento = rs.getInt("id_equipamento");
                l.inicio = Sql.dataHora(rs, "inicio_previsto");
                l.fim = Sql.dataHora(rs, "fim_previsto");
                lista.add(l);
            }
        }
        return lista;
    }
}
