package geeks.model;

import geeks.BancoTeste;
import geeks.dados.Sql;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import static geeks.BancoTeste.app;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Excluir funcionário que saiu da loja (V9) e as regras de cliente travado entre computadores. */
@Tag("db")
class ExcluirFuncionarioTest {
    private final FuncionariosModel model = new FuncionariosModel();
    private final LoginModel login = new LoginModel();
    private int idChefe;

    @BeforeEach
    void preparar() throws SQLException {
        BancoTeste.resetar();
        idChefe = BancoTeste.logar("chefe", "GERENTE").getIdFuncionario();
    }

    @AfterEach
    void sair() {
        Contexto.sair();
    }

    private static char[] s(String senha) {
        return senha.toCharArray();
    }

    private long contar(String sql, Object... p) throws SQLException {
        try (Connection c = app()) {
            return Sql.contar(c, sql, p);
        }
    }

    @Test
    void excluiAtendenteMantendoOHistoricoELiberandoOLogin() throws SQLException {
        Funcionario maria = model.cadastrar("maria", "Maria Silva", Perfil.ATENDENTE, s("senha-maria"), s("senha-maria"));
        int pc;
        int cli;
        int sessao;
        try (Connection c = app()) {
            pc = BancoTeste.equipamento(c, "PC01", "PC");
            cli = BancoTeste.cliente(c, "Ana Souza", "11144477735");
            sessao = BancoTeste.sessaoAtiva(c, "ABERTO", LocalDateTime.now().minusMinutes(30).truncatedTo(ChronoUnit.SECONDS),
                    null, pc, maria.getId(), cli);
        }

        model.excluir(maria.getId());

        assertTrue(model.listar().stream().noneMatch(f -> f.getId() == maria.getId()), "some da lista");
        assertNull(login.autenticar("maria", s("senha-maria")), "não entra mais");
        voltarComoChefe();
        assertEquals(1, contar("SELECT COUNT(*) FROM sessao WHERE id_sessao = ? AND id_funcionario = ?", sessao, maria.getId()),
                "a sessão que ela abriu continua com ela");
        assertEquals(1, contar("SELECT COUNT(*) FROM funcionario WHERE id_funcionario = ? AND nome = 'Maria Silva' "
                + "AND removido_em IS NOT NULL AND ativo = 0", maria.getId()), "o nome fica no histórico");
        assertThrows(RegraNegocioException.class, () -> model.reativar(maria.getId()), "excluído não volta");

        // o login ficou livre: outra Maria pode usar
        Funcionario nova = model.cadastrar("maria", "Maria Souza", Perfil.ATENDENTE, s("senha-nova1"), s("senha-nova1"));
        assertNotNull(login.autenticar("maria", s("senha-nova1")));
        assertFalse(nova.getId() == maria.getId());
    }

    private void voltarComoChefe() {
        assertNotNull(login.autenticar("chefe", s("senha-teste-123")));
    }

    @Test
    void naoExcluiASiMesmoNemOUnicoGerente() throws SQLException {
        assertThrows(IllegalArgumentException.class, () -> model.excluir(idChefe));
        int outro = BancoTeste.logar("atd", "ATENDENTE").getIdFuncionario();
        voltarComoChefe();
        model.excluir(outro);
        assertEquals(1, model.listar().size());
        // dois gerentes: um pode excluir o outro, mas o último que sobra não
        Funcionario g2 = model.cadastrar("gerente2", "Gerente Dois", Perfil.GERENTE, s("senha-ger2"), s("senha-ger2"));
        model.excluir(g2.getId());
        assertEquals(1, contar("SELECT COUNT(*) FROM funcionario WHERE cargo = 'GERENTE' AND ativo = 1"));
    }

    @Test
    void atendenteNaoExcluiENaoUsaLoginReservado() {
        Funcionario maria = model.cadastrar("maria", "Maria", Perfil.ATENDENTE, s("senha-maria"), s("senha-maria"));
        assertThrows(IllegalArgumentException.class,
                () -> model.cadastrar("removido-99", "X", Perfil.ATENDENTE, s("senha-xxxx"), s("senha-xxxx")));
        assertNotNull(login.autenticar("maria", s("senha-maria")));
        assertThrows(SecurityException.class, () -> model.excluir(idChefe));
    }

    @Test
    void funcionarioExcluidoEmOutroComputadorPerdeOAcesso() {
        Funcionario maria = model.cadastrar("maria", "Maria", Perfil.ATENDENTE, s("senha-maria"), s("senha-maria"));
        assertNotNull(login.autenticar("maria", s("senha-maria")));
        assertTrue(FuncionariosModel.logadoAindaPodeEntrar());
        voltarComoChefe();
        model.excluir(maria.getId());
        assertNotNull(login.autenticar("chefe", s("senha-teste-123")));
        assertTrue(FuncionariosModel.logadoAindaPodeEntrar(), "o gerente continua");
        // simula a Maria ainda logada no outro computador
        Contexto.entrar(new Usuario(maria.getId(), "maria", "Maria", Perfil.ATENDENTE));
        assertFalse(FuncionariosModel.logadoAindaPodeEntrar(), "a tela dela volta para o login");
    }

    @Test
    void naoAbreSessaoParaClienteRemovidoEmOutroComputador() throws SQLException {
        int cli;
        try (Connection c = app()) {
            BancoTeste.equipamento(c, "PC01", "PC");
            cli = BancoTeste.cliente(c, "Ana Souza", "11144477735");
        }
        GeeksModel geeks = new GeeksModel();
        Cliente ana = geeks.getClientes().stream().filter(x -> x.getIdCliente() == cli).findFirst().orElseThrow();
        geeks.removerDadosCliente(cli, "Ana Souza"); // outro computador (a tela ainda mostra a Ana)
        assertThrows(RegraNegocioException.class, () -> geeks.iniciarSessao(ana, geeks.getDispositivos().get(0)));
        assertThrows(RegraNegocioException.class,
                () -> geeks.registrarReserva(ana, geeks.getDispositivos().get(0), LocalDateTime.now().plusDays(1)));
    }
}
