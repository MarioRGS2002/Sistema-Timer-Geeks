package geeks.model;

import geeks.BancoTeste;
import geeks.dados.Sql;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static geeks.BancoTeste.app;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Revisão (fase 2): cancelar reserva inativa, cancelar Clube, reservas de equipamento em manutenção e cliente desativado. */
@Tag("db")
class RevisaoErrosPontuaisTest {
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
            cli = BancoTeste.cliente(c, "Ana Souza", "11144477735");
        }
        atd = BancoTeste.logar("atd", "ATENDENTE").getIdFuncionario();
        model = new GeeksModel();
    }

    @AfterEach
    void sair() {
        Contexto.sair();
    }

    private Cliente ana() {
        return model.getClientes().stream().filter(x -> x.getIdCliente() == cli).findFirst().orElseThrow();
    }

    private Dispositivo pc1() {
        return model.getDispositivos().stream().filter(d -> d.getIdEquipamento() == pc1).findFirst().orElseThrow();
    }

    @Test
    void cancelarReservaQueJaNaoEstaAtivaAvisa() {
        Reserva r = model.registrarReserva(ana(), pc1(), LocalDateTime.now().plusHours(3), 60, null, false);
        model.cancelarReserva(r);
        assertThrows(IllegalStateException.class, () -> model.cancelarReserva(r));
    }

    @Test
    void atendenteNaoCancelaOClube() throws SQLException {
        try (Connection c = app()) {
            BancoTeste.assinatura(c, cli, LocalDate.now(), LocalDate.now().plusDays(20), "ATIVA");
        }
        Cliente ana = ana();
        assertThrows(SecurityException.class, () -> model.assinarPlano(ana, Plano.NENHUM));
        new LoginModel().autenticar("chefe", "senha-teste-123".toCharArray());
        model.assinarPlano(ana, Plano.NENHUM);
        assertEquals(Plano.NENHUM, ana.getPlano());
    }

    @Test
    void reservaDeEquipamentoEmManutencaoContinuaNaAgenda() throws SQLException {
        LocalDateTime ini = LocalDateTime.now().plusHours(4).truncatedTo(ChronoUnit.MINUTES);
        Reserva r = model.registrarReserva(ana(), pc1(), ini, 60, null, false);
        try (Connection c = app()) {
            Sql.atualizar(c, "UPDATE equipamento SET status = 'INDISPONIVEL' WHERE id_equipamento = ?", pc1);
        }
        model.recarregarDispositivos();
        assertTrue(model.getDispositivos().stream().noneMatch(d -> d.getIdEquipamento() == pc1),
                "em manutenção não aparece para novas sessões");
        assertTrue(model.getReservasDoDia(ini.toLocalDate()).stream().anyMatch(x -> x.getIdReserva() == r.getIdReserva()),
                "mas a reserva dele continua visível (para remarcar ou cancelar)");
    }

    @Test
    void reservaQueAcabouSemOClienteVirViraNaoCompareceu() throws SQLException {
        LocalDateTime ontem = LocalDateTime.now().minusDays(1).truncatedTo(ChronoUnit.MINUTES);
        int vencida;
        int futura;
        try (Connection c = app()) {
            vencida = Sql.inserir(c, "INSERT INTO reserva (inicio_previsto, fim_previsto, valor_previsto, id_cliente, id_equipamento) "
                    + "VALUES (?, ?, 10.00, ?, ?)", ontem, ontem.plusHours(1), cli, pc1);
        }
        futura = model.registrarReserva(ana(), pc1(), LocalDateTime.now().plusHours(5), 60, null, false).getIdReserva();
        assertEquals(1, model.marcarReservasVencidas());
        try (Connection c = app()) {
            assertEquals(1, Sql.contar(c, "SELECT COUNT(*) FROM reserva WHERE id_reserva = ? AND status_reserva = 'NAO_COMPARECEU'", vencida));
            assertEquals(1, Sql.contar(c, "SELECT COUNT(*) FROM reserva WHERE id_reserva = ? AND status_reserva = 'PENDENTE_ENTRADA'", futura));
        }
        assertEquals(0, model.marcarReservasVencidas(), "não marca de novo");
    }

    @Test
    void historicoMostraONomeDeClienteDesativado() throws SQLException {
        LocalDateTime ini = LocalDateTime.now().minusMinutes(40).truncatedTo(ChronoUnit.SECONDS);
        int s;
        try (Connection c = app()) {
            s = BancoTeste.sessaoAtiva(c, "ABERTO", ini, null, pc1, atd, cli);
        }
        model.encerrarSessao("S" + s, "PIX", false);
        assertThrows(RegraNegocioException.class, () -> model.encerrarSessao("S" + s, "PIX", false),
                "sessão já encerrada é regra (não erro de banco)");
        try (Connection c = app()) {
            Sql.atualizar(c, "UPDATE cliente SET ativo = 0 WHERE id_cliente = ?", cli);
        }
        Sessao h = model.filtrarHistorico(PeriodoHistorico.values()[0], "").stream()
                .filter(x -> x.getIdSessao() == s).findFirst().orElseThrow();
        assertEquals("Ana Souza", h.getCliente().getNome());
    }
}
