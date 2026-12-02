package geeks.model;

import geeks.BancoTeste;
import geeks.dados.Sql;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import static geeks.BancoTeste.app;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Com banco: histórico de preços (V10) e cadastro sem CPF. */
@Tag("db")
class PrecosESemCpfBancoTest {
    private final LojaModel loja = new LojaModel();

    @BeforeEach
    void preparar() throws SQLException {
        BancoTeste.resetar();
        BancoTeste.logar("chefe", "GERENTE");
    }

    @AfterEach
    void sair() {
        Contexto.sair();
    }

    private long contar(String sql, Object... p) throws SQLException {
        try (Connection c = app()) {
            return Sql.contar(c, sql, p);
        }
    }

    @Test
    void historicoGuardaSoOQueMudou() throws SQLException {
        long inicial = contar("SELECT COUNT(*) FROM historico_preco");
        assertEquals(5, inicial, "V10 registra os preços de partida (4 tipos + Clube)");
        Map<String, BigDecimal> tipos = new LinkedHashMap<>();
        loja.tipos().forEach(t -> tipos.put(t, new BigDecimal("10.00")));
        tipos.put("PC", new BigDecimal("12.50"));
        loja.alterarPrecos(tipos, new BigDecimal("180.00"));
        assertEquals(inicial + 1, contar("SELECT COUNT(*) FROM historico_preco"), "só o PC mudou");
        assertEquals(1, contar("SELECT COUNT(*) FROM historico_preco WHERE item = 'PC' AND valor = 12.50 "
                + "AND id_funcionario IS NOT NULL"));
        loja.alterarPrecos(tipos, new BigDecimal("200.00"));
        assertEquals(inicial + 2, contar("SELECT COUNT(*) FROM historico_preco"), "agora só o Clube");

        LojaModel.HistoricoPrecos h = loja.historico(PeriodoPreco.MES, Relogio.hoje(), false);
        int hoje = Relogio.hoje().getDayOfMonth() - 1;
        int pc = h.grafico().series().stream().map(DadosGrafico.Serie::nome).toList().indexOf("PC");
        assertEquals(12.5, h.grafico().series().get(pc).valores().get(hoje));
        assertTrue(h.mudancas().stream().anyMatch(m -> m.item().equals("PC") && m.para().compareTo(new BigDecimal("12.50")) == 0));
        LojaModel.HistoricoPrecos clube = loja.historico(PeriodoPreco.ANO, Relogio.hoje(), true);
        assertEquals(1, clube.grafico().series().size());
        assertEquals(200.0, clube.grafico().series().get(0).valores().get(Relogio.hoje().getMonthValue() - 1));
    }

    @Test
    void cadastraClientesSemCpfEResponsavelSemCpf() throws SQLException {
        GeeksModel geeks = new GeeksModel();
        Cliente a = geeks.cadastrarCliente("Ana Sem", "10/06/1990", "", "", true, "", "", false, "", "");
        Cliente b = geeks.cadastrarCliente("Bia Sem", "10/06/1991", "", "", true, "", "", false, "", "");
        assertEquals("", a.getCpf(), "na tela fica vazio");
        assertEquals(2, contar("SELECT COUNT(*) FROM cliente WHERE cpf IS NULL AND id_cliente IN (?, ?)", a.getIdCliente(), b.getIdCliente()),
                "no banco fica NULL");
        assertEquals("", b.getCpf(), "vários clientes podem ficar sem CPF");
        java.time.LocalDate menor = java.time.LocalDate.now().minusYears(12);
        String nasc = String.format("%02d/%02d/%04d", menor.getDayOfMonth(), menor.getMonthValue(), menor.getYear());
        Cliente c = geeks.cadastrarCliente("Caio Menor", nasc, "", "11144477735", false, "Rita", "", true, "", "mãe");
        assertEquals(1, contar("SELECT COUNT(*) FROM responsavel WHERE id_cliente = ? AND cpf IS NULL AND nome = 'Rita'",
                c.getIdCliente()));
        // editar quem não tem CPF continua funcionando (o CPF não muda)
        Cliente editado = geeks.atualizarCliente(a.getIdCliente(), "Ana Sem Cpf", "10/06/1990", "(11) 98888-7777",
                "", "", false, "", "");
        assertEquals("Ana Sem Cpf", editado.getNome());
        assertEquals("", editado.getCpf());
        geeks.atualizarCliente(c.getIdCliente(), "Caio Menor", nasc, "", "Rita Souza", "", true, "", "mãe");
        assertEquals(1, contar("SELECT COUNT(*) FROM responsavel WHERE id_cliente = ? AND nome = 'Rita Souza'", c.getIdCliente()));
        assertNotNull(geeks.buscarCliente("Ana Sem"), "busca por nome acha quem não tem CPF");
    }
}
