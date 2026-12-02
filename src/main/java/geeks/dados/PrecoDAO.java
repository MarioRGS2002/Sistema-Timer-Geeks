package geeks.dados;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Histórico dos preços (tabela historico_preco, migration V10). Só insere e lê: nada é alterado. */
public class PrecoDAO {
    public static final String HORA = "HORA";
    public static final String MENSALIDADE = "MENSALIDADE";

    /** Uma mudança de preço: o valor novo, quando e quem mudou (null = preço inicial, sem funcionário). */
    public record Registro(String item, String tipoPreco, BigDecimal valor, LocalDateTime dataHora, String funcionario) {
    }

    public void registrar(Connection c, String item, String tipoPreco, BigDecimal valor, LocalDateTime quando,
                          int idFuncionario) throws SQLException {
        Sql.inserir(c, "INSERT INTO historico_preco (item, tipo_preco, valor, data_hora, id_funcionario) VALUES (?, ?, ?, ?, ?)",
                item, tipoPreco, valor, quando, idFuncionario);
    }

    /** Todas as mudanças de um tipo de preço até {@code ate} (exclusive), da mais antiga para a mais nova. */
    public List<Registro> ate(Connection c, String tipoPreco, LocalDateTime ate) throws SQLException {
        List<Registro> l = new ArrayList<>();
        try (PreparedStatement ps = Sql.preparar(c, "SELECT h.item, h.tipo_preco, h.valor, h.data_hora, f.nome "
                + "FROM historico_preco AS h LEFT JOIN funcionario AS f ON f.id_funcionario = h.id_funcionario "
                + "WHERE h.tipo_preco = ? AND h.data_hora < ? ORDER BY h.data_hora, h.id_historico", tipoPreco, ate);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                l.add(new Registro(rs.getString(1), rs.getString(2), rs.getBigDecimal(3), Sql.dataHora(rs, "data_hora"),
                        rs.getString(5)));
            }
        }
        return l;
    }
}
