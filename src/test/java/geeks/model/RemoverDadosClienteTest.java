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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static geeks.BancoTeste.app;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** F2 (LGPD): remover os dados pessoais do cliente sem quebrar histórico e faturamento. */
@Tag("db")
class RemoverDadosClienteTest {
    private static final String CPF = "11144477735";
    private GeeksModel model;
    private int atd;
    private int pc1;
    private int cli;

    @BeforeEach
    void preparar() throws SQLException {
        BancoTeste.resetar();
        try (Connection c = app()) {
            BancoTeste.funcionario(c, "chefe", "GERENTE", true);
            pc1 = BancoTeste.equipamento(c, "PC01", "PC");
            cli = BancoTeste.cliente(c, "Ana Souza", CPF);
            Sql.atualizar(c, "INSERT INTO responsavel (id_cliente, nome, cpf, telefone, parentesco) VALUES (?, 'Rita Souza', "
                    + "'52998224725', '11988887777', 'mãe')", cli);
        }
        atd = BancoTeste.logar("atd", "ATENDENTE").getIdFuncionario();
        model = new GeeksModel();
    }

    @AfterEach
    void sair() {
        Contexto.sair();
    }

    private void comoGerente() {
        new LoginModel().autenticar("chefe", "senha-teste-123".toCharArray());
    }

    private long contar(String sql, Object... p) throws SQLException {
        try (Connection c = app()) {
            return Sql.contar(c, sql, p);
        }
    }

    private BigDecimal faturamentoHoje() {
        return model.getFaturamentoHoje();
    }

    /** Sessão encerrada e paga (fica no histórico e no faturamento). */
    private int sessaoPaga() throws SQLException {
        LocalDateTime ini = LocalDateTime.now().minusMinutes(50).truncatedTo(ChronoUnit.SECONDS);
        int s;
        try (Connection c = app()) {
            s = BancoTeste.sessaoAtiva(c, "ABERTO", ini, null, pc1, atd, cli);
        }
        model.encerrarSessao("S" + s, "PIX", false);
        return s;
    }

    @Test
    void atendenteNaoRemove() {
        assertThrows(SecurityException.class, () -> model.removerDadosCliente(cli, "Ana Souza"));
        assertThrows(SecurityException.class, () -> model.previaRemocao(cli));
    }

    @Test
    void removeDadosMantemHistoricoEFaturamentoELiberaOCpf() throws SQLException {
        int s = sessaoPaga();
        Cliente ana = model.getClientes().stream().filter(x -> x.getIdCliente() == cli).findFirst().orElseThrow();
        model.registrarReserva(ana, model.getDispositivos().get(0), LocalDateTime.now().plusDays(1), 60, null, false);
        try (Connection c = app()) {
            BancoTeste.assinatura(c, cli, LocalDate.now(), LocalDate.now().plusDays(20), "ATIVA");
        }
        comoGerente();
        BigDecimal antes = faturamentoHoje();
        ClienteService.PreviaRemocao p = model.previaRemocao(cli);
        assertEquals(1, p.reservasAtivas());
        assertTrue(p.clubeAtivo());

        assertThrows(RegraNegocioException.class, () -> model.removerDadosCliente(cli, "Outra Pessoa"), "confirmação errada");
        model.removerDadosCliente(cli, "  ana   souza ");

        assertEquals(1, contar("SELECT COUNT(*) FROM cliente WHERE id_cliente = ? AND nome = ? AND cpf IS NULL "
                + "AND telefone IS NULL AND ativo = 0 AND anonimizado_em IS NOT NULL", cli, "Cliente removido #" + cli));
        assertEquals(1, contar("SELECT COUNT(*) FROM responsavel WHERE id_cliente = ? AND cpf IS NULL AND telefone IS NULL "
                + "AND nome = 'Responsável removido'", cli));
        assertEquals(0, contar("SELECT COUNT(*) FROM reserva WHERE id_cliente = ? AND status_reserva IN "
                + StatusReserva.ATIVAS_SQL, cli));
        assertEquals(0, contar("SELECT COUNT(*) FROM assinatura_clube WHERE id_cliente = ? AND situacao = 'ATIVA'", cli));
        assertEquals(antes, faturamentoHoje(), "o faturamento continua fechando");
        Sessao h = model.filtrarHistorico(PeriodoHistorico.SEMANA, "").stream()
                .filter(x -> x.getIdSessao() == s).findFirst().orElseThrow();
        assertEquals("Cliente removido #" + cli, h.getCliente().getNome(), "o histórico fica, sem identificar a pessoa");
        assertTrue(model.getClientes().stream().noneMatch(x -> x.getIdCliente() == cli), "sai da lista de clientes");

        // a pessoa pode voltar e se cadastrar de novo com o mesmo CPF (cliente novo, sem histórico)
        Cliente nova = model.cadastrarCliente("Ana Souza", "10/01/1990", "", CPF, "", "", "", "");
        assertNotNull(nova);
        assertTrue(nova.getIdCliente() != cli);

        assertThrows(RegraNegocioException.class, () -> model.removerDadosCliente(cli, "Cliente removido #" + cli),
                "já removido");
    }

    @Test
    void naoRemoveQuemEstaJogando() throws SQLException {
        try (Connection c = app()) {
            BancoTeste.sessaoAtiva(c, "ABERTO", LocalDateTime.now().minusMinutes(5), null, pc1, atd, cli);
        }
        comoGerente();
        assertThrows(RegraNegocioException.class, () -> model.removerDadosCliente(cli, "Ana Souza"));
        assertEquals(1, contar("SELECT COUNT(*) FROM cliente WHERE id_cliente = ? AND cpf = ?", cli, CPF), "nada mudou");
    }
}
